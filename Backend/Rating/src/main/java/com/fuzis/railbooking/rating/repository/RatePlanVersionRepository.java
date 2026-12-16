package com.fuzis.railbooking.rating.repository;

import com.fuzis.railbooking.rating.entity.RatePlanVersion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RatePlanVersionRepository extends JpaRepository<RatePlanVersion, Integer> {
    List<RatePlanVersion> findAllByRatePlanIdOrderByVersionNumberDesc(Integer ratePlanId);

    boolean existsByRatePlanId(Integer ratePlanId);
}
