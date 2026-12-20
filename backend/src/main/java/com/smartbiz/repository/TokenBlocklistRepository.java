package com.smartbiz.repository;

import com.smartbiz.entity.TokenBlocklist;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TokenBlocklistRepository extends JpaRepository<TokenBlocklist, Long> {
    boolean existsByTokenHash(String tokenHash);
}
