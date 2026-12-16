package com.fuzis.railbooking.schedule.repository;

import com.fuzis.railbooking.schedule.entity.Trip;

public interface TripRepository
  extends org.springframework.data.jpa.repository.JpaRepository<Trip, Long>
{
  @org.springframework.data.jpa.repository.Query(
    "select t from Trip t, Route r where t.status='PUBLISHED' and t.routeId=r.id and r.originId=:originId and r.destinationId=:destinationId and t.departure >= :start and t.departure < :end order by t.departure"
  )
  java.util.List<Trip> search(
    @org.springframework.data.repository.query.Param("originId") Long originId,
    @org.springframework.data.repository.query.Param(
      "destinationId"
    ) Long destinationId,
    @org.springframework.data.repository.query.Param(
      "start"
    ) java.time.OffsetDateTime start,
    @org.springframework.data.repository.query.Param(
      "end"
    ) java.time.OffsetDateTime end
  );

  boolean existsByTrainIdAndDepartureLessThanAndArrivalGreaterThan(
    Long trainId,
    java.time.OffsetDateTime arrival,
    java.time.OffsetDateTime departure
  );
  boolean existsByTrainIdAndIdNotAndDepartureLessThanAndArrivalGreaterThan(
    Long trainId,
    Long id,
    java.time.OffsetDateTime arrival,
    java.time.OffsetDateTime departure
  );
}
