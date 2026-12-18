package com.ukhanov.realhelpdesk.domain.ai.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ukhanov.realhelpdesk.domain.ai.model.TicketAiAnalysisModel;

@Repository
public interface TicketAiAnalysisRepository extends JpaRepository<TicketAiAnalysisModel, Long> {

    List<TicketAiAnalysisModel> findByTicketIdAndIsDeletedFalseOrderByCreatedAtDesc(Long ticketId);

    List<TicketAiAnalysisModel> findByPortalIdAndIsDeletedFalse(Long portalId);

    Page<TicketAiAnalysisModel> findByPortalIdAndIsDeletedFalse(Long portalId, Pageable pageable);

    Page<TicketAiAnalysisModel> findByPortalIdAndTicketIdAndIsDeletedFalse(Long portalId, Long ticketId,
            Pageable pageable);
}
