package com.ukhanov.realhelpdesk.domain.ai.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ukhanov.realhelpdesk.domain.ai.model.AiDraftStatus;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyDraftModel;

@Repository
public interface AiReplyDraftRepository extends JpaRepository<AiReplyDraftModel, Long> {

    Page<AiReplyDraftModel> findByPortalIdAndStatusAndIsDeletedFalse(Long portalId, AiDraftStatus status,
            Pageable pageable);

    Page<AiReplyDraftModel> findByPortalIdAndIsDeletedFalse(Long portalId, Pageable pageable);

    Page<AiReplyDraftModel> findByPortalIdAndTicketIdAndIsDeletedFalse(Long portalId, Long ticketId,
            Pageable pageable);

    List<AiReplyDraftModel> findByTicketIdAndIsDeletedFalseOrderByCreatedAtDesc(Long ticketId);

    List<AiReplyDraftModel> findByTicketIdAndStatusInAndIsDeletedFalse(Long ticketId,
            Collection<AiDraftStatus> statuses);

    Optional<AiReplyDraftModel> findByIdAndIsDeletedFalse(Long id);

    List<AiReplyDraftModel> findByPortalIdAndIsDeletedFalse(Long portalId);
}
