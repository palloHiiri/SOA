package com.fuzis.railbooking.clients.repository;

import com.fuzis.railbooking.clients.entity.BenefitType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BenefitTypeRepository extends JpaRepository<BenefitType, Integer> {
    List<BenefitType> findAllByActiveTrueOrderByIdAsc();
}
