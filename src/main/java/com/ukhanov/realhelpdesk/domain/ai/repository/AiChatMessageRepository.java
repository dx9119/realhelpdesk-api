package com.ukhanov.realhelpdesk.domain.ai.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ukhanov.realhelpdesk.domain.ai.model.AiChatMessageModel;

@Repository
public interface AiChatMessageRepository extends JpaRepository<AiChatMessageModel, Long> {

    List<AiChatMessageModel> findByPortalIdAndTicketIdIsNullAndIsDeletedFalseOrderByCreatedAtAsc(Long portalId);

    List<AiChatMessageModel> findByTicketIdAndIsDeletedFalseOrderByCreatedAtAsc(Long ticketId);

    List<AiChatMessageModel> findByPortalIdAndIsDeletedFalse(Long portalId);
}
