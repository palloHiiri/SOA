package com.fuzis.railbooking.fleet.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "carriages")
@Getter
@Setter
public class Carriage {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "train_id", nullable = false)
  private Long trainId;

  @Column(name = "number", nullable = false)
  private Integer number;

  @Column(name = "seat_count", nullable = false)
  private Integer seatCount;

  @Column(name = "ticket_type_id", nullable = false)
  private Integer ticketTypeId;
}
