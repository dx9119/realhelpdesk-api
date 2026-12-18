package com.ukhanov.realhelpdesk.feature.aimanager.mapper;

import java.util.List;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;

import com.ukhanov.realhelpdesk.domain.ai.model.AiActivityLogModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiNotificationRuleModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiReplyDraftModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiSettingsHistoryModel;
import com.ukhanov.realhelpdesk.domain.ai.model.TicketAiAnalysisModel;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiActivityLogResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiAnalysisResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiAssistantResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationRuleResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiReplyDraftResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiSettingsHistoryResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.PatchAiAssistantRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.UpdateAiAssistantRequest;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface AiAssistantMapper {

    AiAssistantResponse toResponse(AiAssistantModel model);

    // PUT: полная замена полей настроек; apiKey в сущности не хранится и маппером игнорируется
    void applyUpdate(UpdateAiAssistantRequest request, @MappingTarget AiAssistantModel model);

    // PATCH: null в запросе означает «поле не менять»
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void patch(PatchAiAssistantRequest request, @MappingTarget AiAssistantModel model);

    AiSettingsHistoryResponse toHistoryResponse(AiSettingsHistoryModel model);

    AiActivityLogResponse toActivityResponse(AiActivityLogModel model);

    AiNotificationRuleResponse toRuleResponse(AiNotificationRuleModel model);

    AiAnalysisResponse toAnalysisResponse(TicketAiAnalysisModel model);

    AiReplyDraftResponse toDraftResponse(AiReplyDraftModel model);

    List<AiNotificationRuleResponse> toRuleResponses(List<AiNotificationRuleModel> models);
}
