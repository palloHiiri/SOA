package com.fuzis.railbooking.rating.repository;

import com.fuzis.railbooking.rating.entity.CarriageRatePlan;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CarriageRatePlanRepository extends JpaRepository<CarriageRatePlan, Long> {
    @EntityGraph(attributePaths = "ratePlan")
    List<CarriageRatePlan> findAllByCarriageIdIn(Collection<Long> carriageIds);

    @EntityGraph(attributePaths = "ratePlan")
    Optional<CarriageRatePlan> findByCarriageId(Long carriageId);

    boolean existsByRatePlan_RatePlanId(Integer ratePlanId);
}
