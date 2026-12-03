package com.hms.service.hospital;

import com.hms.dto.BedResponse;
import com.hms.entity.Bed;
import com.hms.exception.ResourceNotFoundException;
import com.hms.repository.BedRepository;
import com.hms.security.SecurityContextHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class BedService {

    private final BedRepository bedRepository;
    private final SecurityContextHelper securityHelper;

    private final BedReservationService bedReservationService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private TheatreWards theatreWards;

    public BedService(BedRepository bedRepository, SecurityContextHelper securityHelper,
                      BedReservationService bedReservationService) {
        this.bedRepository = bedRepository;
        this.securityHelper = securityHelper;
        this.bedReservationService = bedReservationService;
    }

    @Transactional
    public BedResponse updateStatus(Long bedId, String status) {
        return updateStatus(bedId, status, false);
    }

    @Transactional
    public BedResponse updateStatus(Long bedId, String status, boolean systemInitiated) {
        Long hospitalId = securityHelper.getCurrentHospitalId();
        Bed b = bedRepository.findById(bedId).orElseThrow(() -> new ResourceNotFoundException("Bed not found"));
        if (b.getHospitalId() == null || !b.getHospitalId().equals(hospitalId)) throw new com.hms.exception.ResourceNotFoundException("Bed not found");

        b.setStatus(status.toLowerCase());
        Bed saved = bedRepository.save(b);
        BedResponse r = new BedResponse();
        r.setBedId(saved.getBedId());
        r.setBedCode(saved.getBedCode());
        r.setStatus(saved.getStatus());
        return r;
    }

    public List<BedResponse> getAvailableBeds(Long wardId) {
        Long hospitalId = securityHelper.getCurrentHospitalId();
        List<Bed> list;
        if (wardId != null) {
            list = bedRepository.findByWardIdAndHospitalId(wardId, hospitalId);
        } else {
            // Every free inpatient bed: a ward converted into an operation theatre is not one.
            java.util.Set<Long> theatres = theatreWards == null ? java.util.Set.of() : theatreWards.ids(hospitalId);
            list = bedRepository.findByHospitalId(hospitalId).stream()
                    .filter(b -> !theatres.contains(b.getWardId())).toList();
        }
        List<Bed> free = list.stream()
                .filter(b -> b.getStatus() != null && b.getStatus().equalsIgnoreCase("available")).toList();
        java.util.Map<Long, com.hms.entity.BedReservation> holds =
                bedReservationService.holdsOn(hospitalId, free.stream().map(Bed::getBedId).toList());
        return free.stream()
                .map(b -> {
                    BedResponse br = new BedResponse();
                    br.setBedId(b.getBedId());
                    br.setBedCode(b.getBedCode());
                    br.setStatus(b.getStatus());
                    BedReservationService.applyHold(br, holds.get(b.getBedId()));
                    return br;
                }).collect(Collectors.toList());
    }

    private boolean isValidStatus(String s) {
        if (s == null) return false;
        String lower = s.toLowerCase();
        return "available".equals(lower) || "occupied".equals(lower) || "maintenance".equals(lower) || "cleaning".equals(lower);
    }
}
