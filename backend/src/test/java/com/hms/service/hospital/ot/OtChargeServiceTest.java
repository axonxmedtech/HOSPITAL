package com.hms.service.hospital.ot;

import com.hms.entity.Billing;
import com.hms.entity.BillingItem;
import com.hms.entity.Hospital;
import com.hms.entity.OtRoom;
import com.hms.entity.Surgery;
import com.hms.repository.BillingItemRepository;
import com.hms.repository.BillingRepository;
import com.hms.repository.HospitalRepository;
import com.hms.repository.OtRoomRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import com.hms.service.hospital.BillingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Audit 1.6: a completed surgery's theatre time and fees reach the IPD bill, exactly once. */
class OtChargeServiceTest {

    private static final long HOSPITAL = 3L;

    private final BillingRepository bills = mock(BillingRepository.class);
    private final BillingItemRepository items = mock(BillingItemRepository.class);
    private final BillingService billingService = mock(BillingService.class);
    private final OtRoomRepository rooms = mock(OtRoomRepository.class);
    private final HospitalRepository hospitals = mock(HospitalRepository.class);
    private final List<BillingItem> saved = new ArrayList<>();
    private OtChargeService service;

    @BeforeEach
    void setUp() {
        service = new OtChargeService(bills, items, billingService, rooms, hospitals,
                mock(AuditLogService.class), mock(SecurityContextHelper.class));
        Hospital h = new Hospital();
        h.setId(HOSPITAL);
        h.setModules(List.of("IPD", "BILLING", "OT"));
        when(hospitals.findById(HOSPITAL)).thenReturn(Optional.of(h));
        Billing bill = new Billing();
        bill.setId(50L);
        bill.setHospitalId(HOSPITAL);
        bill.setBillingType("IPD");
        bill.setPaymentStatus("PENDING");
        bill.setCustomId("BIL9");
        when(bills.findByIpdAdmissionId(7L)).thenReturn(List.of(bill));
        OtRoom room = new OtRoom();
        room.setId(4L);
        room.setHospitalId(HOSPITAL);
        room.setName("OT-1");
        room.setChargePerHour(new BigDecimal("2000"));
        when(rooms.findByIdAndHospitalId(4L, HOSPITAL)).thenReturn(Optional.of(room));
        when(items.findByBillingId(50L)).thenAnswer(inv -> saved);
        when(items.save(any(BillingItem.class))).thenAnswer(inv -> {
            saved.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
    }

    private static Surgery surgery(int minutes) {
        Surgery s = new Surgery();
        s.setId(12L);
        s.setIpdAdmissionId(7L);
        s.setOtRoomId(4L);
        s.setSurgeonName("Dr Rao");
        s.setAnaesthetistName("Dr Iyer");
        s.setSurgeonFee(new BigDecimal("15000"));
        s.setAnaesthetistFee(new BigDecimal("5000"));
        LocalDateTime start = LocalDateTime.of(2026, 12, 2, 10, 0);
        s.setStartedAt(start);
        s.setCompletedAt(start.plusMinutes(minutes));
        return s;
    }

    @Test
    void theatreTimeIsRoundedUpToTheNextHalfHour() {
        assertThat(OtChargeService.billedHours(surgery(70))).isEqualByComparingTo("1.5");
        assertThat(OtChargeService.billedHours(surgery(90))).isEqualByComparingTo("1.5");
        assertThat(OtChargeService.billedHours(surgery(5))).isEqualByComparingTo("0.5");
    }

    @Test
    void billsTheTheatreTheSurgeonAndTheAnaesthetist() {
        List<OtChargeService.ChargeLine> added = service.billCompletedSurgery(surgery(70), HOSPITAL);

        assertThat(added).extracting(OtChargeService.ChargeLine::description).containsExactly(
                "OT charges - OT-1 (1.5 h) · surgery #12",
                "Surgeon fee - Dr Rao · surgery #12",
                "Anaesthetist fee - Dr Iyer · surgery #12");
        assertThat(added).extracting(OtChargeService.ChargeLine::amount)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("3000"), new BigDecimal("15000"), new BigDecimal("5000"));
        verify(billingService).recalculateTotal(50L);
    }

    @Test
    void completingAgainNeverBillsTwice() {
        service.billCompletedSurgery(surgery(70), HOSPITAL);
        List<OtChargeService.ChargeLine> second = service.billCompletedSurgery(surgery(70), HOSPITAL);
        assertThat(second).isEmpty();
        assertThat(saved).hasSize(3);
    }

    @Test
    void chargesNothingWhenNoRateOrFeeIsSet_orWithoutBilling() {
        Surgery bare = surgery(60);
        bare.setSurgeonFee(null);
        bare.setAnaesthetistFee(BigDecimal.ZERO);
        rooms.findByIdAndHospitalId(4L, HOSPITAL).orElseThrow().setChargePerHour(null);
        assertThat(service.billCompletedSurgery(bare, HOSPITAL)).isEmpty();
        verify(billingService, never()).recalculateTotal(any());

        Surgery noAdmission = surgery(60);
        noAdmission.setIpdAdmissionId(null);
        assertThat(service.billCompletedSurgery(noAdmission, HOSPITAL)).isEmpty();
    }
}
