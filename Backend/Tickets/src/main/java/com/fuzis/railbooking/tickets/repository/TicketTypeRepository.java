package com.fuzis.railbooking.tickets.repository;

import com.fuzis.railbooking.tickets.entity.TicketType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketTypeRepository extends JpaRepository<TicketType, Integer> {
    List<TicketType> findAllByOrderByTicketTypeId();
}
