package com.fuzis.railbooking.rating.repository;

import com.fuzis.railbooking.rating.entity.Currency;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CurrencyRepository extends JpaRepository<Currency, Integer> {
    Optional<Currency> findByIsDefaultTrue();
}
