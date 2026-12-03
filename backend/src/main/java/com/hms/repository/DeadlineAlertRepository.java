package com.hms.repository;

import com.hms.entity.DeadlineAlert;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeadlineAlertRepository extends JpaRepository<DeadlineAlert, Long> {
    boolean existsByKindAndRefIdAndStage(String kind, Long refId, String stage);
}
