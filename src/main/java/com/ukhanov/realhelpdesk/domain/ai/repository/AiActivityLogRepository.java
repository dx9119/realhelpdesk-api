package com.ukhanov.realhelpdesk.domain.ai.repository;

import java.time.Instant;
import java.util.Collection;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityLogModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityOperation;

@Repository
public interface AiActivityLogRepository extends JpaRepository<AiActivityLogModel, Long> {

    Page<AiActivityLogModel> findByPortalId(Long portalId, Pageable pageable);

    @Query("""
                SELECT COUNT(a) FROM AiActivityLogModel a
                WHERE a.portalId = :portalId
                  AND a.createdAt >= :from
                  AND a.operation IN :operations
            """)
    long countByPortalIdAndOperationsSince(@Param("portalId") Long portalId, @Param("from") Instant from,
            @Param("operations") Collection<AiActivityOperation> operations);

    @Query("""
                SELECT COUNT(a) FROM AiActivityLogModel a
                WHERE a.portalId = :portalId
                  AND a.createdAt >= :from
                  AND a.operation = :operation
            """)
    long countByPortalIdAndOperationSince(@Param("portalId") Long portalId, @Param("from") Instant from,
            @Param("operation") AiActivityOperation operation);

    @Query("""
                SELECT COALESCE(SUM(a.totalTokens), 0) FROM AiActivityLogModel a
                WHERE a.portalId = :portalId
                  AND a.createdAt >= :from
            """)
    long sumTokensSince(@Param("portalId") Long portalId, @Param("from") Instant from);
}
