package com.hms.service.hospital.ot;

import com.hms.entity.Billing;
import com.hms.entity.BillingItem;
import com.hms.entity.OtRoom;
import com.hms.entity.Surgery;
import com.hms.repository.BillingItemRepository;
import com.hms.repository.BillingRepository;
import com.hms.repository.HospitalRepository;
import com.hms.repository.OtRoomRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import com.hms.service.hospital.BillingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Puts a completed surgery's charges on the patient's IPD bill (audit 1.6): the theatre's hourly
 * rate for the time the surgery ran, and the surgeon's and anaesthetist's fees typed at
 * scheduling. A charge that is not set adds nothing.
 *
 * <p>Every line names the surgery ("… · surgery #12"), so completing twice, or a retry, never
 * bills twice. Nothing is rewritten: a mistake is corrected on the bill like any other line.
 */
@Service
public class OtChargeService {

    private static final Logger log = LoggerFactory.getLogger(OtChargeService.class);

    private final BillingRepository billingRepository;
    private final BillingItemRepository billingItemRepository;
    private final BillingService billingService;
    private final OtRoomRepository otRoomRepository;
    private final HospitalRepository hospitalRepository;
    private final AuditLogService auditLogService;
    private final SecurityContextHelper securityHelper;

    public OtChargeService(BillingRepository billingRepository, BillingItemRepository billingItemRepository,
                           BillingService billingService, OtRoomRepository otRoomRepository,
                           HospitalRepository hospitalRepository, AuditLogService auditLogService,
                           SecurityContextHelper securityHelper) {
        this.billingRepository = billingRepository;
        this.billingItemRepository = billingItemRepository;
        this.billingService = billingService;
        this.otRoomRepository = otRoomRepository;
        this.hospitalRepository = hospitalRepository;
        this.auditLogService = auditLogService;
        this.securityHelper = securityHelper;
    }

    /** One line to add: what it says and how much. */
    record ChargeLine(String description, BigDecimal amount) {}

    /**
     * Bills a completed surgery. Runs inside the completion transaction, so a failure here rolls
     * the completion back rather than leaving a finished surgery that was never charged.
     *
     * @return the lines added (empty when nothing is charged or everything was already billed)
     */
    public List<ChargeLine> billCompletedSurgery(Surgery surgery, Long hospitalId) {
        if (surgery == null || surgery.getIpdAdmissionId() == null) return List.of();
        Billing bill = openIpdBill(surgery.getIpdAdmissionId(), hospitalId);
        if (bill == null) return List.of();

        String tag = " · surgery #" + surgery.getId();
        List<String> existing = billingItemRepository.findByBillingId(bill.getId()).stream()
                .map(BillingItem::getDescription).filter(d -> d != null).toList();
        List<ChargeLine> added = new ArrayList<>();
        for (ChargeLine line : linesFor(surgery, hospitalId, tag)) {
            if (existing.stream().anyMatch(d -> d.equals(line.description()))) continue;
            BillingItem item = new BillingItem();
            item.setBillingId(bill.getId());
            item.setHospitalId(bill.getHospitalId());
            item.setDescription(line.description());
            item.setAmount(line.amount());
            billingItemRepository.save(item);
            added.add(line);
        }
        if (!added.isEmpty()) {
            billingService.recalculateTotal(bill.getId());
            audit(surgery, bill, added, hospitalId);
        }
        return added;
    }

    /** The charges a surgery carries, before checking what the bill already has. */
    List<ChargeLine> linesFor(Surgery surgery, Long hospitalId, String tag) {
        List<ChargeLine> lines = new ArrayList<>();
        OtRoom room = surgery.getOtRoomId() == null ? null
                : otRoomRepository.findByIdAndHospitalId(surgery.getOtRoomId(), hospitalId).orElse(null);
        if (room != null && room.getChargePerHour() != null && room.getChargePerHour().signum() > 0) {
            BigDecimal hours = billedHours(surgery);
            if (hours.signum() > 0) {
                lines.add(new ChargeLine("OT charges - " + room.getName() + " (" + hoursLabel(hours) + " h)" + tag,
                        room.getChargePerHour().multiply(hours).setScale(2, RoundingMode.HALF_UP)));
            }
        }
        if (positive(surgery.getSurgeonFee())) {
            String who = surgery.getSurgeonName() == null || surgery.getSurgeonName().isBlank()
                    ? "" : " - " + surgery.getSurgeonName();
            lines.add(new ChargeLine("Surgeon fee" + who + tag, surgery.getSurgeonFee()));
        }
        if (positive(surgery.getAnaesthetistFee())) {
            String who = surgery.getAnaesthetistName() == null || surgery.getAnaesthetistName().isBlank()
                    ? "" : " - " + surgery.getAnaesthetistName();
            lines.add(new ChargeLine("Anaesthetist fee" + who + tag, surgery.getAnaesthetistFee()));
        }
        return lines;
    }

    /** Time in theatre, rounded up to the next half hour; at least half an hour once it ran. */
    static BigDecimal billedHours(Surgery surgery) {
        if (surgery.getStartedAt() == null || surgery.getCompletedAt() == null) return BigDecimal.ZERO;
        java.time.ZoneId zone = java.time.ZoneId.systemDefault(); // the zone the times were recorded in
        long minutes = Math.max(1, Duration.between(surgery.getStartedAt().atZone(zone),
                surgery.getCompletedAt().atZone(zone)).toMinutes());
        long halfHours = (minutes + 29) / 30;
        return BigDecimal.valueOf(halfHours).divide(BigDecimal.valueOf(2), 1, RoundingMode.UNNECESSARY);
    }

    private static String hoursLabel(BigDecimal hours) {
        return hours.stripTrailingZeros().toPlainString();
    }

    private static boolean positive(BigDecimal v) {
        return v != null && v.signum() > 0;
    }

    private Billing openIpdBill(Long ipdAdmissionId, Long hospitalId) {
        boolean billing = hospitalRepository.findById(hospitalId)
                .map(h -> h.getModules() != null && h.getModules().contains("BILLING")).orElse(false);
        if (!billing) return null;
        return billingRepository.findByIpdAdmissionId(ipdAdmissionId).stream()
                .filter(b -> hospitalId.equals(b.getHospitalId()))
                .filter(b -> "IPD".equalsIgnoreCase(b.getBillingType()))
                .filter(b -> !"CANCELLED".equalsIgnoreCase(b.getPaymentStatus())
                        && !"CLOSED".equalsIgnoreCase(b.getPaymentStatus()))
                .findFirst().orElse(null);
    }

    private void audit(Surgery surgery, Billing bill, List<ChargeLine> added, Long hospitalId) {
        try {
            String detail = "Surgery #" + surgery.getId() + " charges added to bill " + bill.getCustomId() + ": "
                    + added.stream().map(l -> l.description() + " " + l.amount())
                            .reduce((a, b) -> a + "; " + b).orElse("");
            auditLogService.logAction("OT_CHARGES_BILLED", detail, securityHelper.getCurrentUserEmail(), hospitalId,
                    "Surgery", String.valueOf(surgery.getId()), null);
        } catch (Exception e) {
            log.warn("Audit of OT charges failed for surgery {}: {}", surgery.getId(), e.getMessage());
        }
    }
}
