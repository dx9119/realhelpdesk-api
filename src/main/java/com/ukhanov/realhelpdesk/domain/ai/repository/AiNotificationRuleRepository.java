package com.ukhanov.realhelpdesk.domain.ai.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ukhanov.realhelpdesk.domain.ai.model.AiNotificationRuleModel;

@Repository
public interface AiNotificationRuleRepository extends JpaRepository<AiNotificationRuleModel, Long> {

    List<AiNotificationRuleModel> findByPortalIdAndIsDeletedFalseOrderByIdAsc(Long portalId);

    List<AiNotificationRuleModel> findByPortalIdAndIsDeletedFalse(Long portalId);
}
