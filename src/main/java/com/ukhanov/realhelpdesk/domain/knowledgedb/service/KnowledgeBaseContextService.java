package com.ukhanov.realhelpdesk.domain.knowledgedb.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import com.ukhanov.realhelpdesk.domain.knowledgedb.model.KnowledgeBaseArticleModel;
import com.ukhanov.realhelpdesk.domain.knowledgedb.model.KnowledgeBaseContextEntry;
import com.ukhanov.realhelpdesk.domain.knowledgedb.repository.KnowledgeBaseArticleRepository;
import com.ukhanov.realhelpdesk.domain.knowledgedb.repository.KnowledgeBaseArticleSpecification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Подбор статей базы знаний как контекста ИИ-ассистента. Использует существующий поиск без pgvector: фильтрует
 * удалённые статьи, учитывает область знаний (только портал или портал + глобальные) и лимиты статей/символов.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class KnowledgeBaseContextService {

    private static final int SEARCH_TEXT_LIMIT = 50;

    private final KnowledgeBaseArticleRepository articleRepository;

    public List<KnowledgeBaseContextEntry> findContext(Long portalId, String queryText, boolean includeGlobal,
            int maxArticles, int maxChars) {
        Objects.requireNonNull(portalId, "portalId не должен быть null");
        if (maxArticles <= 0 || maxChars <= 0) {
            return List.of();
        }
        Specification<KnowledgeBaseArticleModel> spec = KnowledgeBaseArticleSpecification.active()
                .and(scope(portalId, includeGlobal));
        String searchText = normalizeQuery(queryText);
        if (!searchText.isBlank()) {
            spec = spec.and(KnowledgeBaseArticleSpecification.search(searchText));
        }
        PageRequest request = PageRequest.of(0, maxArticles, Sort.by(Sort.Direction.DESC, "createdAt"));
        List<KnowledgeBaseArticleModel> found = articleRepository.findAll(spec, request).getContent();
        List<KnowledgeBaseContextEntry> result = limitByChars(found, maxChars);
        logger.debug("Контекст БЗ портала {}: запрошено {}, отобрано {}", portalId, found.size(), result.size());
        return result;
    }

    private Specification<KnowledgeBaseArticleModel> scope(Long portalId, boolean includeGlobal) {
        if (includeGlobal) {
            return KnowledgeBaseArticleSpecification.inScope(Set.of(portalId));
        }
        return KnowledgeBaseArticleSpecification.withPortalId(portalId);
    }

    private String normalizeQuery(String queryText) {
        if (queryText == null) {
            return "";
        }
        String trimmed = queryText.strip();
        if (trimmed.length() <= SEARCH_TEXT_LIMIT) {
            return trimmed;
        }
        return trimmed.substring(0, SEARCH_TEXT_LIMIT).strip();
    }

    private List<KnowledgeBaseContextEntry> limitByChars(List<KnowledgeBaseArticleModel> articles, int maxChars) {
        List<KnowledgeBaseContextEntry> result = new ArrayList<>();
        int used = 0;
        for (KnowledgeBaseArticleModel article : articles) {
            String question = article.getQuestion() == null ? "" : article.getQuestion();
            String answer = article.getAnswer() == null ? "" : article.getAnswer();
            int remaining = maxChars - used;
            if (remaining <= 0) {
                break;
            }
            int length = question.length() + answer.length();
            if (length <= remaining) {
                result.add(new KnowledgeBaseContextEntry(article.getId(), question, answer));
                used += length;
            } else if (remaining > question.length()) {
                String cutAnswer = answer.substring(0, remaining - question.length());
                result.add(new KnowledgeBaseContextEntry(article.getId(), question, cutAnswer));
                break;
            } else {
                break;
            }
        }
        return result;
    }
}
