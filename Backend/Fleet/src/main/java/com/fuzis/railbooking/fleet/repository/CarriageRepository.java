package com.fuzis.railbooking.fleet.repository;

import com.fuzis.railbooking.fleet.entity.Carriage;

public interface CarriageRepository
  extends org.springframework.data.jpa.repository.JpaRepository<Carriage, Long>
{
  java.util.List<Carriage> findByTrainIdOrderByNumber(Long trainId);
}
