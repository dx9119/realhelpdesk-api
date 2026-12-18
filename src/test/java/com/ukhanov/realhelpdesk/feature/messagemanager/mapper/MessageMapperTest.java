package com.ukhanov.realhelpdesk.feature.messagemanager.mapper;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ukhanov.realhelpdesk.core.security.user.model.UserModel;
import com.ukhanov.realhelpdesk.domain.ai.model.AiAssistantModel;
import com.ukhanov.realhelpdesk.domain.message.model.MessageModel;
import com.ukhanov.realhelpdesk.domain.message.model.MessageSenderType;
import com.ukhanov.realhelpdesk.domain.ticket.model.TicketModel;
import com.ukhanov.realhelpdesk.feature.messagemanager.dto.MessageResponse;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Маппер сообщений заявки (MessageMapper)")
class MessageMapperTest {

    private final MessageMapper mapper = new MessageMapperImpl();

    @Test
    @DisplayName("toResponse: пользовательское сообщение — автор из UserModel, без признака ИИ")
    void toResponse_userMessage_mapsAuthorFields() {

        // given
        UserModel author = new UserModel();
        author.setId(5L);
        author.setFirstName("Иван");
        author.setLastName("Петров");
        MessageModel message = message(MessageSenderType.USER);
        message.setAuthor(author);

        // when
        MessageResponse response = mapper.toResponse(message);

        // then
        assertThat(response.authorId()).isEqualTo(5L);
        assertThat(response.authorFullName()).isEqualTo("Петров Иван");
        assertThat(response.senderType()).isEqualTo(MessageSenderType.USER);
        assertThat(response.aiGenerated()).isFalse();
        assertThat(response.aiAssistantName()).isNull();
    }

    @Test
    @DisplayName("toResponse: сообщение ИИ — имя агента в authorFullName и aiAssistantName, authorId пуст")
    void toResponse_aiMessage_mapsAssistantName() {

        // given
        AiAssistantModel assistant = new AiAssistantModel();
        assistant.setDisplayName("Помощник портала");
        MessageModel message = message(MessageSenderType.AI);
        message.setAiAssistant(assistant);

        // when
        MessageResponse response = mapper.toResponse(message);

        // then
        assertThat(response.authorId()).isNull();
        assertThat(response.authorFullName()).isEqualTo("Помощник портала");
        assertThat(response.senderType()).isEqualTo(MessageSenderType.AI);
        assertThat(response.aiGenerated()).isTrue();
        assertThat(response.aiAssistantName()).isEqualTo("Помощник портала");
    }

    @Test
    @DisplayName("toResponse: сообщение ИИ без настроек агента — резервное имя «ИИ-ассистент»")
    void toResponse_aiMessageWithoutAssistant_usesDefaultName() {

        // given
        MessageModel message = message(MessageSenderType.AI);

        // when
        MessageResponse response = mapper.toResponse(message);

        // then
        assertThat(response.authorFullName()).isEqualTo("ИИ-ассистент");
        assertThat(response.aiAssistantName()).isNull();
    }

    @Test
    @DisplayName("toResponse: пользовательское сообщение без автора — «Неизвестный автор»")
    void toResponse_userMessageWithoutAuthor_usesFallbackName() {

        // given
        MessageModel message = message(MessageSenderType.USER);

        // when
        MessageResponse response = mapper.toResponse(message);

        // then
        assertThat(response.authorFullName()).isEqualTo("Неизвестный автор");
    }

    private MessageModel message(MessageSenderType senderType) {
        TicketModel ticket = new TicketModel();
        ticket.setId(10L);
        MessageModel message = new MessageModel();
        message.setId(1L);
        message.setTicket(ticket);
        message.setSenderType(senderType);
        message.setMessageText("Текст");
        message.setCreatedAt(Instant.parse("2026-12-19T00:00:00Z"));
        return message;
    }
}
