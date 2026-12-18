package com.ukhanov.realhelpdesk.domain.ai.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;

@Repository
public interface AiAssistantRepository extends JpaRepository<AiAssistantModel, Long> {

    Optional<AiAssistantModel> findByPortalIdAndIsDeletedFalse(Long portalId);

    Optional<AiAssistantModel> findByPortalId(Long portalId);
}
