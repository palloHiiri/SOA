package com.fuzis.railbooking.booking.repository;

import com.fuzis.railbooking.booking.entity.ChangeReason;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChangeReasonRepository extends JpaRepository<ChangeReason, Integer> {
    Optional<ChangeReason> findByCode(String code);
    List<ChangeReason> findAllByOrderById();
}
