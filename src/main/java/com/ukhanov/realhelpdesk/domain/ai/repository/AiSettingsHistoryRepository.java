package com.ukhanov.realhelpdesk.domain.ai.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ukhanov.realhelpdesk.domain.ai.model.AiSettingsHistoryModel;

@Repository
public interface AiSettingsHistoryRepository extends JpaRepository<AiSettingsHistoryModel, Long> {

    Page<AiSettingsHistoryModel> findByPortalId(Long portalId, Pageable pageable);
}
