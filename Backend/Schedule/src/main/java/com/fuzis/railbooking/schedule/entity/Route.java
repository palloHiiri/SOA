package com.fuzis.railbooking.schedule.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "routes")
@Getter
@Setter
public class Route {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "name", nullable = false)
  private String name;

  @Column(name = "origin_id", nullable = false)
  private Long originId;

  @Column(name = "destination_id", nullable = false)
  private Long destinationId;
}
