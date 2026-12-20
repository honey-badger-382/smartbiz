package com.smartbiz.repository;

import com.smartbiz.entity.Sale;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SaleRepository extends JpaRepository<Sale, Long> {

    @EntityGraph(attributePaths = "items")
    List<Sale> findAllByBusinessIdOrderBySoldAtDescIdDesc(Long businessId);

    @EntityGraph(attributePaths = "items")
    Optional<Sale> findWithItemsByIdAndBusinessId(Long id, Long businessId);

    @Query(
            value = """
                    SELECT CAST(s.sold_at AS DATE) AS sale_date, COALESCE(SUM(si.quantity), 0) AS total_qty
                    FROM sale_items si
                    INNER JOIN sales s ON s.id = si.sale_id
                    WHERE s.business_id = :businessId
                      AND si.product_id = :productId
                    GROUP BY CAST(s.sold_at AS DATE)
                    ORDER BY sale_date ASC
                    """,
            nativeQuery = true
    )
    List<Object[]> findDailyProductSales(
            @Param("businessId") Long businessId,
            @Param("productId") Long productId
    );
}
