package com.fuzis.railbooking.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "booking_states")
public class BookingState {
    @Id
    @Column(name = "booking_status_id")
    private Integer id;
    private String code;
    private String name;

    protected BookingState() {}
    public Integer getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
}
