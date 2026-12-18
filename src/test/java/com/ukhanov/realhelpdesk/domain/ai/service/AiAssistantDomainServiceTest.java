package com.ukhanov.realhelpdesk.domain.ai.service;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ukhanov.realhelpdesk.core.ai.config.AiProperties;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.ai.repository.AiAssistantRepository;
import com.ukhanov.realhelpdesk.feature.aimanager.exception.AiAssistantException;
import com.ukhanov.realhelpdesk.feature.aimanager.support.AiTestFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Доменный сервис ИИ-ассистента (AiAssistantDomainService)")
class AiAssistantDomainServiceTest {

    private static final Long PORTAL_ID = AiTestFixtures.PORTAL_ID;

    @Mock
    private AiAssistantRepository assistantRepository;

    private AiAssistantDomainService service;

    @BeforeEach
    void setUp() {
        service = new AiAssistantDomainService(assistantRepository, new AiProperties());
    }

    @Test
    @DisplayName("createDefaultForPortal: строки нет → создаёт выключенного с дефолтами")
    void createDefaultForPortal_absent_createsDisabledWithDefaults() {

        // given
        when(assistantRepository.findByPortalIdAndIsDeletedFalse(PORTAL_ID)).thenReturn(Optional.empty());
        when(assistantRepository.save(any(AiAssistantModel.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        AiAssistantModel created = service.createDefaultForPortal(PORTAL_ID);

        // then
        ArgumentCaptor<AiAssistantModel> captor = ArgumentCaptor.forClass(AiAssistantModel.class);
        verify(assistantRepository).save(captor.capture());
        assertThat(created.isEnabled()).isFalse();
        assertThat(created.isApiKeySet()).isFalse();
        assertThat(created.getPortalId()).isEqualTo(PORTAL_ID);
        assertThat(created.getTemperature()).isEqualTo(0.2);
        assertThat(created.getMaxTokens()).isEqualTo(1_000);
        assertThat(created.getDailyRequests()).isEqualTo(100);
    }

    @Test
    @DisplayName("createDefaultForPortal: строка уже есть → возвращает существующую без сохранения")
    void createDefaultForPortal_existing_returnsExisting() {

        // given
        AiAssistantModel existing = AiTestFixtures.validAssistant();
        when(assistantRepository.findByPortalIdAndIsDeletedFalse(PORTAL_ID)).thenReturn(Optional.of(existing));

        // when
        AiAssistantModel result = service.createDefaultForPortal(PORTAL_ID);

        // then
        assertThat(result).isSameAs(existing);
        verify(assistantRepository, never()).save(any(AiAssistantModel.class));
    }

    @Test
    @DisplayName("getByPortalId: строки нет → 404")
    void getByPortalId_absent_throwsNotFound() {

        // given
        when(assistantRepository.findByPortalIdAndIsDeletedFalse(PORTAL_ID)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> service.getByPortalId(PORTAL_ID)).isInstanceOf(AiAssistantException.class)
                .hasMessageContaining("не найден");
    }

    @Test
    @DisplayName("save: сохраняет переданную сущность")
    void save_validAssistant_delegatesToRepository() {

        // given
        AiAssistantModel assistant = AiTestFixtures.validAssistant();
        when(assistantRepository.save(assistant)).thenReturn(assistant);

        // when
        AiAssistantModel saved = service.save(assistant);

        // then
        assertThat(saved).isSameAs(assistant);
        verify(assistantRepository).save(assistant);
    }
}
