package com.hms.service.hospital;

import com.hms.entity.OtRoom;
import com.hms.repository.OtRoomRepository;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Wards that are operation theatres, not inpatient wards.
 *
 * <p>A ward becomes a theatre when the admin converts it on the Operation Theatre screen, which
 * creates an {@code ot_rooms} row pointing back at it ({@code source_ward_id}). Its "bed" is the
 * table, so it must not be counted as an inpatient bed, offered for admission or flagged as a ward
 * without a nurse in-charge. A name containing "OT" is only a suggestion ("FOOT WARD") and never
 * decides this on its own.
 */
@Component
public class TheatreWards {

    private final OtRoomRepository otRoomRepository;

    public TheatreWards(OtRoomRepository otRoomRepository) {
        this.otRoomRepository = otRoomRepository;
    }

    /** Ward ids of the facility's active theatres that were converted from a ward. */
    public Set<Long> ids(Long hospitalId) {
        if (hospitalId == null) return Set.of();
        return otRoomRepository.findByHospitalIdAndIsActiveTrueOrderByNameAsc(hospitalId).stream()
                .map(OtRoom::getSourceWardId)
                .filter(Objects::nonNull)
                .collect(Collectors.toUnmodifiableSet());
    }
}
