package com.fuzis.railbooking.schedule.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "trips")
@Getter
@Setter
public class Trip {

  @Column(nullable = false)
  private String status = "DRAFT";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "route_id", nullable = false)
  private Long routeId;

  @Column(name = "train_id", nullable = false)
  private Long trainId;

  @Column(name = "departure", nullable = false)
  private OffsetDateTime departure;

  @Column(name = "arrival", nullable = false)
  private OffsetDateTime arrival;
}
