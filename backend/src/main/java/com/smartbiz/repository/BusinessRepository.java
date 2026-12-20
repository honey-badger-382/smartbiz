package com.smartbiz.repository;

import com.smartbiz.entity.Business;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BusinessRepository extends JpaRepository<Business, Long> {

    List<Business> findAllByOwnerIdOrderByCreatedAtDesc(Long ownerId);

    Optional<Business> findByIdAndOwnerId(Long id, Long ownerId);
}
