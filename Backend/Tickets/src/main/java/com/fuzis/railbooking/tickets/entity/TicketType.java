package com.fuzis.railbooking.tickets.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ticket_types")
public class TicketType {
    @Id
    @Column(name = "ticket_type_id")
    private Integer ticketTypeId;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    protected TicketType() { }

    public Integer getTicketTypeId() { return ticketTypeId; }
    public String getCode() { return code; }
    public String getName() { return name; }
}
