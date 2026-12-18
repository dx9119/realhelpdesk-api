package com.ukhanov.realhelpdesk.domain.knowledgedb.service;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import com.ukhanov.realhelpdesk.domain.knowledgedb.model.KnowledgeBaseArticleModel;
import com.ukhanov.realhelpdesk.domain.knowledgedb.model.KnowledgeBaseContextEntry;
import com.ukhanov.realhelpdesk.domain.knowledgedb.repository.KnowledgeBaseArticleRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Подбор статей базы знаний для ИИ-контекста (KnowledgeBaseContextService)")
class KnowledgeBaseContextServiceTest {

    private static final Long PORTAL_ID = 9L;

    @Mock
    private KnowledgeBaseArticleRepository articleRepository;

    @Test
    @DisplayName("findContext: нулевой лимит статей → пустой список без запроса")
    void findContext_zeroLimit_returnsEmptyWithoutQuery() {

        // given
        KnowledgeBaseContextService service = new KnowledgeBaseContextService(articleRepository);

        // when
        List<KnowledgeBaseContextEntry> result = service.findContext(PORTAL_ID, "оплата", true, 0, 1000);

        // then
        assertThat(result).isEmpty();
        verify(articleRepository, never()).findAll(ArgumentMatchers.<Specification<KnowledgeBaseArticleModel>>any(),
                any(Pageable.class));
    }

    @Test
    @DisplayName("findContext: найденные статьи маппятся в записи контекста с учётом maxArticles")
    void findContext_articlesFound_mapsEntriesAndAppliesLimit() {

        // given
        KnowledgeBaseContextService service = new KnowledgeBaseContextService(articleRepository);
        when(articleRepository.findAll(ArgumentMatchers.<Specification<KnowledgeBaseArticleModel>>any(),
                any(PageRequest.class)))
                .thenReturn(new PageImpl<>(
                        List.of(article(1L, "Как вернуть товар?", "Оформите возврат в личном кабинете."))));

        // when
        List<KnowledgeBaseContextEntry> result = service.findContext(PORTAL_ID, "возврат", true, 3, 1000);

        // then
        assertThat(result).containsExactly(new KnowledgeBaseContextEntry(1L, "Как вернуть товар?",
                "Оформите возврат в личном кабинете."));
        ArgumentCaptor<Pageable> pageCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(articleRepository).findAll(ArgumentMatchers.<Specification<KnowledgeBaseArticleModel>>any(),
                pageCaptor.capture());
        assertThat(pageCaptor.getValue().getPageSize()).isEqualTo(3);
    }

    @Test
    @DisplayName("findContext: длинный ответ обрезается по maxChars")
    void findContext_answerTooLong_truncatesByMaxChars() {

        // given
        KnowledgeBaseContextService service = new KnowledgeBaseContextService(articleRepository);
        when(articleRepository.findAll(ArgumentMatchers.<Specification<KnowledgeBaseArticleModel>>any(),
                any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(article(1L, "Вопрос", "0123456789"))));

        // when
        List<KnowledgeBaseContextEntry> result = service.findContext(PORTAL_ID, "вопрос", false, 5, 12);

        // then
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().answer()).isEqualTo("012345");
    }

    @Test
    @DisplayName("findContext: maxChars меньше вопроса → статья пропускается")
    void findContext_maxCharsSmallerThanQuestion_returnsEmpty() {

        // given
        KnowledgeBaseContextService service = new KnowledgeBaseContextService(articleRepository);
        when(articleRepository.findAll(ArgumentMatchers.<Specification<KnowledgeBaseArticleModel>>any(),
                any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(article(1L, "Длинный вопрос", "Ответ"))));

        // when
        List<KnowledgeBaseContextEntry> result = service.findContext(PORTAL_ID, "вопрос", false, 5, 5);

        // then
        assertThat(result).isEmpty();
    }

    private KnowledgeBaseArticleModel article(Long id, String question, String answer) {
        KnowledgeBaseArticleModel model = new KnowledgeBaseArticleModel();
        model.setId(id);
        model.setQuestion(question);
        model.setAnswer(answer);
        return model;
    }
}
