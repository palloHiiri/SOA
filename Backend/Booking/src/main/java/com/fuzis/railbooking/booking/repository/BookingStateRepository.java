package com.fuzis.railbooking.booking.repository;

import com.fuzis.railbooking.booking.entity.BookingState;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingStateRepository extends JpaRepository<BookingState, Integer> {
    Optional<BookingState> findByCode(String code);
    List<BookingState> findAllByOrderById();
}
