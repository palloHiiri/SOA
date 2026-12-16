package com.fuzis.railbooking.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "change_reasons")
public class ChangeReason {
    @Id
    @Column(name = "change_reason_id")
    private Integer id;
    private String code;
    private String name;

    protected ChangeReason() {}
    public Integer getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
}
