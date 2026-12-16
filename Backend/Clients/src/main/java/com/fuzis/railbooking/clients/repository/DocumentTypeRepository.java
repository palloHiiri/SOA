package com.fuzis.railbooking.clients.repository;

import com.fuzis.railbooking.clients.entity.DocumentType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentTypeRepository extends JpaRepository<DocumentType, Integer> {
    List<DocumentType> findAllByOrderByIdAsc();
}
