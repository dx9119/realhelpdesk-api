package com.ukhanov.realhelpdesk.feature.aimanager.service;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ukhanov.realhelpdesk.core.ai.config.AiProperties;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiNotificationRuleModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiNotificationRuleRepository;
import com.ukhanov.realhelpdesk.domain.ai.service.AiAssistantDomainService;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationRuleRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationRuleResponse;
import com.ukhanov.realhelpdesk.feature.aimanager.dto.AiNotificationRulesRequest;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.mapper.AiAssistantMapperImpl;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Правила ИИ-оповещений (AiNotificationRuleService)")
class AiNotificationRuleServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;

    @Mock
    private AiAssistantDomainService assistantDomainService;
    @Mock
    private AiNotificationRuleRepository ruleRepository;

    private AiProperties aiProperties;
    private AiNotificationRuleService service;

    @BeforeEach
    void setUp() {
        aiProperties = new AiProperties();
        service = new AiNotificationRuleService(assistantDomainService, ruleRepository, aiProperties,
                new AiAssistantMapperImpl());
    }

    @Test
    @DisplayName("getRules: возвращает активные правила в DTO")
    void getRules_existing_mapsToResponse() {

        // given
        AiNotificationRuleModel rule = rule(1L, "Эскалация", "Если клиент ругается", true);
        when(ruleRepository.findByPortalIdAndIsDeletedFalseOrderByIdAsc(PORTAL_ID)).thenReturn(List.of(rule));

        // when
        List<AiNotificationRuleResponse> result = service.getRules(PORTAL_ID);

        // then
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().name()).isEqualTo("Эскалация");
        assertThat(result.getFirst().conditionPrompt()).isEqualTo("Если клиент ругается");
        assertThat(result.getFirst().enabled()).isTrue();
    }

    @Test
    @DisplayName("replaceRules: старые правила мягко удаляются, новые создаются")
    void replaceRules_existingRules_softDeletesOldAndCreatesNew() throws Exception {

        // given
        AiAssistantModel assistant = AiTestFixtures.validAssistant();
        when(assistantDomainService.getOrCreateByPortalId(PORTAL_ID)).thenReturn(assistant);
        AiNotificationRuleModel existing = rule(1L, "Старое", "Старое условие", true);
        when(ruleRepository.findByPortalIdAndIsDeletedFalseOrderByIdAsc(PORTAL_ID)).thenReturn(List.of(existing));
        when(ruleRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
        AiNotificationRulesRequest request = new AiNotificationRulesRequest(List.of(
                new AiNotificationRuleRequest("Новое 1", "Условие 1", true),
                new AiNotificationRuleRequest("Новое 2", "Условие 2", false)));

        // when
        List<AiNotificationRuleResponse> result = service.replaceRules(PORTAL_ID, request);

        // then
        assertThat(existing.isDeleted()).isTrue();
        assertThat(existing.getTimeDelete()).isNotNull();

        ArgumentCaptor<List<AiNotificationRuleModel>> captor = listCaptor();
        verify(ruleRepository, times(2)).saveAll(captor.capture());
        List<AiNotificationRuleModel> created = captor.getAllValues().get(1);
        assertThat(created).hasSize(2);
        assertThat(created.getFirst().getAssistantId()).isEqualTo(AiTestFixtures.ASSISTANT_ID);
        assertThat(created.getFirst().getPortalId()).isEqualTo(PORTAL_ID);
        assertThat(created.getFirst().getName()).isEqualTo("Новое 1");
        assertThat(created.getFirst().isEnabled()).isTrue();
        assertThat(created.get(1).isEnabled()).isFalse();
        assertThat(result).hasSize(2);
        assertThat(result.getFirst().name()).isEqualTo("Новое 1");
    }

    @Test
    @DisplayName("replaceRules: промт условия длиннее лимита → 400 и правила не меняются")
    void replaceRules_promptTooLong_throwsBadRequest() {

        // given
        aiProperties.getPrompt().setMaxLength(5);
        when(assistantDomainService.getOrCreateByPortalId(PORTAL_ID))
                .thenReturn(AiTestFixtures.validAssistant());
        AiNotificationRulesRequest request = new AiNotificationRulesRequest(
                List.of(new AiNotificationRuleRequest("Правило", "123456", true)));

        // when / then
        assertThatThrownBy(() -> service.replaceRules(PORTAL_ID, request)).isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("Длина промта условия");
        verify(ruleRepository, never()).saveAll(anyList());
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<List<AiNotificationRuleModel>> listCaptor() {
        return ArgumentCaptor.forClass(List.class);
    }

    private AiNotificationRuleModel rule(Long id, String name, String prompt, boolean enabled) {
        AiNotificationRuleModel rule = new AiNotificationRuleModel();
        rule.setId(id);
        rule.setAssistantId(AiTestFixtures.ASSISTANT_ID);
        rule.setPortalId(PORTAL_ID);
        rule.setName(name);
        rule.setConditionPrompt(prompt);
        rule.setEnabled(enabled);
        rule.setUpdatedAt(Instant.parse("2026-12-19T00:00:00Z"));
        return rule;
    }
}
