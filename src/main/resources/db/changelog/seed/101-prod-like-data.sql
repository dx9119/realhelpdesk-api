-- Производственно-подобный демо-набор (context="seed"): несколько владельцев и
-- порталов, доверенные пользователи, заявки в разных состояниях, переписка,
-- уведомления, база знаний, история порталов и данные ИИ-ассистента.
--
-- Применяется при DB_MIGRATIONS_CONTEXTS=schema,seed (в dev-профиле — по умолчанию).
-- Все вставки идемпотентны: ON CONFLICT / NOT EXISTS, повторный прогон безопасен.
-- Учётные записи user@example.com и operator@example.com совпадают с realm Keycloak,
-- остальные адреса — демо-пользователи: для входа заведите их в realm или включите
-- keycloak.auto-create-users. Паролей нет — вход только через Keycloak.

-- ---------------------------------------------------------------------------
-- Пользователи
-- ---------------------------------------------------------------------------

INSERT INTO users (first_name, last_name, middle_name, additional_info, email, is_email_verified,
                   user_role, user_status, user_platform_source, created_at,
                   portal_cunt_limit, portal_shared_users_count_limit, version)
VALUES
    ('Иван', 'Пользователь', NULL, 'Технический директор, владелец порталов поддержки', 'user@example.com',
     true, 'ROLE_USER', 'ACTIVE', 'KEYCLOAK', now() - interval '180 days', 10, 20, 0),
    ('Ольга', 'Оператор', NULL, 'Служба поддержки платформы', 'operator@example.com',
     true, 'ROLE_OPERATOR', 'ACTIVE', 'KEYCLOAK', now() - interval '180 days', 10, 50, 0),
    ('Анна', 'Смирнова', 'Сергеевна', 'Руководитель отдела продаж', 'anna.smirnova@example.com',
     true, 'ROLE_USER', 'ACTIVE', 'KEYCLOAK', now() - interval '150 days', 10, 20, 0),
    ('Дмитрий', 'Волков', 'Андреевич', 'Ведущий backend-разработчик', 'dmitry.volkov@example.com',
     true, 'ROLE_USER', 'ACTIVE', 'KEYCLOAK', now() - interval '140 days', 10, 20, 0),
    ('Елена', 'Кузнецова', 'Игоревна', 'Администратор базы знаний', 'elena.kuznetsova@example.com',
     true, 'ROLE_USER', 'ACTIVE', 'KEYCLOAK', now() - interval '120 days', 10, 20, 0),
    ('Игорь', 'Петров', 'Николаевич', 'Менеджер по работе с партнёрами', 'igor.petrov@example.com',
     true, 'ROLE_USER', 'ACTIVE', 'KEYCLOAK', now() - interval '100 days', 10, 20, 0),
    ('Мария', 'Соколова', 'Дмитриевна', 'Специалист поддержки партнёров', 'maria.sokolova@example.com',
     true, 'ROLE_USER', 'ACTIVE', 'KEYCLOAK', now() - interval '80 days', 10, 10, 0),
    ('Сергей', 'Орлов', 'Павлович', 'Разработчик интеграций', 'sergey.orlov@example.com',
     true, 'ROLE_USER', 'ACTIVE', 'KEYCLOAK', now() - interval '70 days', 10, 10, 0),
    ('Павел', 'Заблокированный', NULL, 'Учётная запись заблокирована за нарушение правил', 'blocked@example.com',
     true, 'ROLE_USER', 'BLOCKED', 'KEYCLOAK', now() - interval '60 days', 10, 10, 0)
ON CONFLICT (email) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Порталы
-- ---------------------------------------------------------------------------

INSERT INTO portals (name, description, owner_id, is_deleted, time_delete, is_public, version, created_at)
SELECT v.name, v.description, u.id, v.is_deleted, v.time_delete, v.is_public, 0, v.created_at
FROM (VALUES
    ('Поддержка клиентов', 'Публичный портал обращений клиентов: заявки, база знаний, ИИ-ассистент.', 'user@example.com',
     false, CAST(NULL AS TIMESTAMP WITH TIME ZONE), true, now() - interval '90 days'),
    ('Продажи и CRM', 'Внутренний портал отдела продаж: сделки, отчёты, интеграция с CRM.', 'anna.smirnova@example.com',
     false, CAST(NULL AS TIMESTAMP WITH TIME ZONE), false, now() - interval '75 days'),
    ('Разработка API', 'Портал команд интеграции: OAuth2, webhooks, лимиты и документация.', 'dmitry.volkov@example.com',
     false, CAST(NULL AS TIMESTAMP WITH TIME ZONE), true, now() - interval '60 days'),
    ('Внутренняя база знаний', 'Справочник внутренних регламентов и инструкций.', 'elena.kuznetsova@example.com',
     false, CAST(NULL AS TIMESTAMP WITH TIME ZONE), false, now() - interval '45 days'),
    ('Архив 2024', 'Архивный портал, скрытый после завершения проекта.', 'user@example.com',
     true, now() - interval '10 days', false, now() - interval '400 days'),
    ('Партнёрская интеграция', 'Совместный портал с партнёрами: обмен каталогом и статусами заказов.', 'igor.petrov@example.com',
     false, CAST(NULL AS TIMESTAMP WITH TIME ZONE), false, now() - interval '30 days')
) AS v(name, description, owner_email, is_deleted, time_delete, is_public, created_at)
JOIN users u ON u.email = v.owner_email
ON CONFLICT (owner_id, name) DO NOTHING;

-- Доверенные пользователи порталов
INSERT INTO portal_access (portal_id, allowed_user_id)
SELECT p.id, u.id
FROM (VALUES
    ('user@example.com', 'Поддержка клиентов', 'anna.smirnova@example.com'),
    ('user@example.com', 'Поддержка клиентов', 'dmitry.volkov@example.com'),
    ('user@example.com', 'Поддержка клиентов', 'operator@example.com'),
    ('anna.smirnova@example.com', 'Продажи и CRM', 'dmitry.volkov@example.com'),
    ('anna.smirnova@example.com', 'Продажи и CRM', 'elena.kuznetsova@example.com'),
    ('dmitry.volkov@example.com', 'Разработка API', 'elena.kuznetsova@example.com'),
    ('dmitry.volkov@example.com', 'Разработка API', 'operator@example.com'),
    ('dmitry.volkov@example.com', 'Разработка API', 'user@example.com'),
    ('elena.kuznetsova@example.com', 'Внутренняя база знаний', 'maria.sokolova@example.com'),
    ('igor.petrov@example.com', 'Партнёрская интеграция', 'maria.sokolova@example.com'),
    ('igor.petrov@example.com', 'Партнёрская интеграция', 'sergey.orlov@example.com')
) AS v(owner_email, portal_name, allowed_email)
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
JOIN users u ON u.email = v.allowed_email
ON CONFLICT (portal_id, allowed_user_id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Заявки
-- ---------------------------------------------------------------------------

INSERT INTO ticket_model (title, body, assigned_user_id, author_id, portal_id, ticket_priority, ticket_status,
                          ticket_live_status, who_delete, time_delete, version, access_status, created_at)
SELECT v.title, v.body, a.id, au.id, p.id, v.priority, v.status, 'ACTIVE', NULL, NULL, 0, v.access_status,
       now() - make_interval(days => v.age_days)
FROM (VALUES
    ('Не приходят письма о новых заявках',
     'Письма о новых заявках не приходят получателям. Воспроизводится на публичном портале поддержки.',
     'anna.smirnova@example.com', 'user@example.com', 'user@example.com', 'Поддержка клиентов',
     'HIGH', 'IN_PROGRESS', 1, 20),
    ('Ошибка 500 при загрузке вложения',
     'При загрузке файла больше 2 МБ сервер отвечает 500. Проверить лимит размера вложения и таймаут MinIO.',
     'dmitry.volkov@example.com', 'anna.smirnova@example.com', 'user@example.com', 'Поддержка клиентов',
     'CRITICAL', 'OPEN', 0, 5),
    ('Как изменить язык интерфейса?',
     'Не нахожу настройку языка. Подскажите, где переключить интерфейс на английский.',
     CAST(NULL AS VARCHAR), 'maria.sokolova@example.com', 'user@example.com', 'Поддержка клиентов',
     'LOW', 'CLOSED', 0, 40),
    ('Дублируются уведомления о новых сообщениях',
     'После обновления каждое новое сообщение приходит двумя одинаковыми уведомлениями.',
     'dmitry.volkov@example.com', 'dmitry.volkov@example.com', 'user@example.com', 'Поддержка клиентов',
     'HIGH', 'OPEN', 1, 2),
    ('Не создаётся сделка в CRM',
     'При сохранении сделки CRM возвращает ошибку валидации по полю «Клиент».',
     'elena.kuznetsova@example.com', 'anna.smirnova@example.com', 'anna.smirnova@example.com', 'Продажи и CRM',
     'HIGH', 'IN_PROGRESS', 1, 15),
    ('Отчёт по продажам за квартал',
     'Нужен выгружаемый отчёт по сделкам за квартал с разбивкой по менеджерам.',
     CAST(NULL AS VARCHAR), 'elena.kuznetsova@example.com', 'anna.smirnova@example.com', 'Продажи и CRM',
     'MEDIUM', 'OPEN', 1, 3),
    ('Ошибка авторизации по OAuth2',
     'Клиент получает 401 при обмене authorization code на токен. Логи показывают неверный redirect_uri.',
     'operator@example.com', 'dmitry.volkov@example.com', 'dmitry.volkov@example.com', 'Разработка API',
     'CRITICAL', 'IN_PROGRESS', 1, 12),
    ('Документация по webhook',
     'Добавить в документацию пример подписи запроса и список повторных доставок.',
     CAST(NULL AS VARCHAR), 'elena.kuznetsova@example.com', 'dmitry.volkov@example.com', 'Разработка API',
     'LOW', 'CLOSED', 0, 25),
    ('Таймауты при пакетной загрузке',
     'Пакетная загрузка 500 записей завершается таймаутом на 30-й секунде.',
     CAST(NULL AS VARCHAR), 'dmitry.volkov@example.com', 'dmitry.volkov@example.com', 'Разработка API',
     'MEDIUM', 'OPEN', 1, 1),
    ('Как оформить отпуск',
     'Где найти форму заявления на отпуск и кому её согласовывать?',
     CAST(NULL AS VARCHAR), 'elena.kuznetsova@example.com', 'elena.kuznetsova@example.com', 'Внутренняя база знаний',
     'NONE', 'CLOSED', 0, 50),
    ('Синхронизация каталога с партнёром',
     'Каталог партнёра не обновляется после ночного обмена. Проверить статус последнего обмена.',
     'maria.sokolova@example.com', 'igor.petrov@example.com', 'igor.petrov@example.com', 'Партнёрская интеграция',
     'HIGH', 'OPEN', 1, 7)
) AS v(title, body, assigned_email, author_email, owner_email, portal_name, priority, status, access_status, age_days)
JOIN users au ON au.email = v.author_email
LEFT JOIN users a ON a.email = v.assigned_email
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
WHERE NOT EXISTS (SELECT 1 FROM ticket_model t WHERE t.portal_id = p.id AND t.title = v.title);

-- Удалённая заявка в архивном портале
INSERT INTO ticket_model (title, body, assigned_user_id, author_id, portal_id, ticket_priority, ticket_status,
                          ticket_live_status, who_delete, time_delete, version, access_status, created_at)
SELECT 'Старая заявка из архива', 'Заявка закрыта вместе с архивным порталом.', NULL, u.id, p.id,
       'LOW', 'CLOSED', 'DELETE', u.id, now() - interval '10 days', 0, 1, now() - interval '390 days'
FROM users u
JOIN portals p ON p.owner_id = u.id AND p.name = 'Архив 2024'
WHERE u.email = 'user@example.com'
  AND NOT EXISTS (SELECT 1 FROM ticket_model t WHERE t.portal_id = p.id AND t.title = 'Старая заявка из архива');

-- ---------------------------------------------------------------------------
-- Переписка в заявках (включая ИИ-ответ без автора-пользователя)
-- ---------------------------------------------------------------------------

INSERT INTO message_model (version, ticket_id, author_id, message_text, created_at, sender_type, ai_assistant_id)
SELECT 0, t.id, au.id, v.message_text, now() - make_interval(days => v.age_days),
       v.sender_type, CASE WHEN v.sender_type = 'AI' THEN a.id ELSE NULL END
FROM (VALUES
    ('user@example.com', 'Поддержка клиентов', 'Не приходят письма о новых заявках', 'user@example.com', 'USER',
     'Добрый день! Письма о новых заявках не приходят получателям. Проверьте, пожалуйста, настройки SMTP.', 20),
    ('user@example.com', 'Поддержка клиентов', 'Не приходят письма о новых заявках', 'anna.smirnova@example.com', 'USER',
     'Спасибо, посмотрели журнал отправки — ошибка авторизации на почтовом сервере. Готовим исправление.', 19),
    ('user@example.com', 'Поддержка клиентов', 'Не приходят письма о новых заявках', CAST(NULL AS VARCHAR), 'AI',
     'Похоже, письма не доходят из-за ошибки авторизации SMTP. Проверьте логин и пароль в настройках почты.', 19),
    ('user@example.com', 'Поддержка клиентов', 'Не приходят письма о новых заявках', 'anna.smirnova@example.com', 'USER',
     'Исправление выкатили, письма снова доставляются. Заявку можно закрывать после подтверждения.', 18),
    ('user@example.com', 'Поддержка клиентов', 'Ошибка 500 при загрузке вложения', 'dmitry.volkov@example.com', 'USER',
     'При загрузке файла на 2.5 МБ сервер отвечает 500. В логах — таймаут записи в MinIO.', 5),
    ('user@example.com', 'Поддержка клиентов', 'Ошибка 500 при загрузке вложения', 'anna.smirnova@example.com', 'USER',
     'Воспроизвели на тестовом портале. Увеличиваем таймаут и проверяем лимит размера.', 4),
    ('user@example.com', 'Поддержка клиентов', 'Дублируются уведомления о новых сообщениях', 'dmitry.volkov@example.com', 'USER',
     'После обновления каждое сообщение приходит двумя уведомлениями. Похоже, дублируется подписка SSE.', 2),
    ('anna.smirnova@example.com', 'Продажи и CRM', 'Не создаётся сделка в CRM', 'anna.smirnova@example.com', 'USER',
     'Сделка не сохраняется, поле «Клиент» подсвечивается красным. Контрагент точно существует.', 15),
    ('anna.smirnova@example.com', 'Продажи и CRM', 'Не создаётся сделка в CRM', 'elena.kuznetsova@example.com', 'USER',
     'Проверила справочник клиентов: запись есть, но с пустым ИНН. Похоже, валидация справочника.', 14),
    ('dmitry.volkov@example.com', 'Разработка API', 'Ошибка авторизации по OAuth2', 'dmitry.volkov@example.com', 'USER',
     'Клиент получает 401 на обмене authorization code. redirect_uri совпадает с настройками приложения.', 12),
    ('dmitry.volkov@example.com', 'Разработка API', 'Ошибка авторизации по OAuth2', 'operator@example.com', 'USER',
     'В журнале Keycloak видно, что клиент отправляет http вместо https. Поправьте redirect_uri в настройках клиента.', 11),
    ('igor.petrov@example.com', 'Партнёрская интеграция', 'Синхронизация каталога с партнёром', 'igor.petrov@example.com', 'USER',
     'Ночной обмен завершился без ошибок, но новые позиции не появились в каталоге.', 7),
    ('igor.petrov@example.com', 'Партнёрская интеграция', 'Синхронизация каталога с партнёром', 'maria.sokolova@example.com', 'USER',
     'Проверяю выгрузку партнёра — в файле пустой раздел с новыми позициями. Запрошу повторную выгрузку.', 6)
) AS v(owner_email, portal_name, ticket_title, author_email, sender_type, message_text, age_days)
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
JOIN ticket_model t ON t.portal_id = p.id AND t.title = v.ticket_title
LEFT JOIN users au ON au.email = v.author_email
LEFT JOIN ai_assistants a ON a.portal_id = p.id
WHERE NOT EXISTS (SELECT 1 FROM message_model m WHERE m.ticket_id = t.id AND m.message_text = v.message_text);

-- ---------------------------------------------------------------------------
-- ИИ-ассистенты порталов
-- ---------------------------------------------------------------------------

INSERT INTO ai_assistants (portal_id, enabled, display_name, base_url, model, temperature, max_tokens, timeout_seconds,
                           api_key_set, system_prompt, analysis_prompt, reply_prompt, notification_prompt, chat_prompt,
                           reply_mode, knowledge_scope, ticket_scope, tickets_from, enabled_at,
                           analyze_attachments, mask_pii, allow_status_change, allow_priority_change, allow_chat,
                           auto_analyze_on_create, auto_analyze_on_message,
                           max_articles, max_knowledge_chars, max_input_chars, max_attachment_chars, max_attachment_bytes,
                           daily_requests, daily_tokens, monthly_tokens, chat_daily_requests, batch_daily_requests,
                           max_batch_size, max_variants, created_at, updated_at, version, is_deleted)
SELECT p.id, v.enabled, v.display_name, v.base_url, v.model, v.temperature, v.max_tokens, v.timeout_seconds,
       v.api_key_set, v.system_prompt, v.analysis_prompt, v.reply_prompt, v.notification_prompt, v.chat_prompt,
       v.reply_mode, v.knowledge_scope, v.ticket_scope,
       CASE WHEN v.tickets_from_days IS NULL THEN NULL
            ELSE now() - make_interval(days => v.tickets_from_days) END,
       CASE WHEN v.enabled THEN now() - make_interval(days => v.enabled_days) ELSE NULL END,
       v.analyze_attachments, v.mask_pii, v.allow_status_change, v.allow_priority_change, v.allow_chat,
       v.auto_analyze_on_create, v.auto_analyze_on_message,
       v.max_articles, v.max_knowledge_chars, v.max_input_chars, v.max_attachment_chars, v.max_attachment_bytes,
       v.daily_requests, v.daily_tokens, v.monthly_tokens, v.chat_daily_requests, v.batch_daily_requests,
       v.max_batch_size, v.max_variants, now() - make_interval(days => v.created_days),
       CASE WHEN v.updated_days IS NULL THEN NULL ELSE now() - make_interval(days => v.updated_days) END,
       0, false
FROM (VALUES
    ('user@example.com', 'Поддержка клиентов', true, 'Ассистент поддержки', 'https://api.openai.com/v1', 'gpt-4o-mini',
     0.2, 1000, 60, true,
     'Ты — ассистент портала поддержки. Отвечай кратко, ссылайся на базу знаний, не выдумывай факты.',
     'Оцени заявку: суть проблемы, приоритет, следующие шаги. Ответь структурированным текстом.',
     'Составь вежливый ответ клиенту по контексту заявки и базы знаний. Не обещай сроков без основания.',
     'Определи, нужно ли уведомить команду по правилу. Ответь TRIGGERED или NOT_TRIGGERED и коротко объясни.',
     'Отвечай на вопросы о портале и заявках, опираясь только на переданный контекст.',
     'DRAFT_ONLY', 'PORTAL_AND_GLOBAL', 'ALL', CAST(NULL AS INTEGER), 80,
     true, true, false, false, true, true, true,
     5, 8000, 12000, 4000, 5242880,
     200, 200000, 4000000, 100, 20, 50, 1, 85, 10),
    ('dmitry.volkov@example.com', 'Разработка API', true, 'API-ассистент', 'https://api.openai.com/v1', 'gpt-4o',
     0.3, 1500, 90, true,
     'Ты — ассистент команды API. Учитывай версии и ограничения интеграций, не раскрывай внутренние детали.',
     'Разбери обращение по API: категория, вероятная причина, что проверить в первую очередь.',
     'Подготовь ответ с техническими деталями и примерами запросов. Без выдуманных эндпоинтов.',
     'Проверь, есть ли в заявке признаки инцидента безопасности или массового сбоя.',
     'Помогай с интеграциями, OAuth2 и webhooks, ссылаясь на документацию портала.',
     'AUTO_SEND', 'PORTAL_ONLY', 'FROM_DATE', 30, 50,
     false, true, false, true, true, false, true,
     8, 10000, 16000, 2000, 1048576,
     300, 500000, 10000000, 150, 30, 25, 2, 55, 5),
    ('igor.petrov@example.com', 'Партнёрская интеграция', false, 'Партнёрский ассистент', CAST(NULL AS VARCHAR), 'gpt-4o-mini',
     0.1, 800, 60, false,
     CAST(NULL AS TEXT), CAST(NULL AS TEXT), CAST(NULL AS TEXT), CAST(NULL AS TEXT), CAST(NULL AS TEXT),
     'DRAFT_ONLY', 'PORTAL_ONLY', 'NEW_ONLY', CAST(NULL AS INTEGER), CAST(NULL AS INTEGER),
     false, true, false, false, true, false, false,
     5, 8000, 12000, 4000, 5242880,
     100, 100000, 2000000, 50, 10, 20, 1, 28, CAST(NULL AS INTEGER))
) AS v(owner_email, portal_name, enabled, display_name, base_url, model, temperature, max_tokens, timeout_seconds,
       api_key_set, system_prompt, analysis_prompt, reply_prompt, notification_prompt, chat_prompt,
       reply_mode, knowledge_scope, ticket_scope, tickets_from_days, enabled_days,
       analyze_attachments, mask_pii, allow_status_change, allow_priority_change, allow_chat,
       auto_analyze_on_create, auto_analyze_on_message,
       max_articles, max_knowledge_chars, max_input_chars, max_attachment_chars, max_attachment_bytes,
       daily_requests, daily_tokens, monthly_tokens, chat_daily_requests, batch_daily_requests,
       max_batch_size, max_variants, created_days, updated_days)
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
ON CONFLICT (portal_id) DO NOTHING;

-- История изменений настроек ИИ-ассистента
INSERT INTO ai_settings_history (assistant_id, portal_id, actor_id, field_name, old_value, new_value, changed_at)
SELECT a.id, a.portal_id, actor.id, v.field_name, v.old_value, v.new_value,
       now() - make_interval(days => v.age_days)
FROM (VALUES
    ('user@example.com', 'Поддержка клиентов', 'user@example.com', 'temperature', '0.7', '0.2', 80),
    ('user@example.com', 'Поддержка клиентов', 'user@example.com', 'maxTokens', '800', '1000', 79),
    ('user@example.com', 'Поддержка клиентов', 'user@example.com', 'autoAnalyzeOnCreate', 'false', 'true', 75),
    ('user@example.com', 'Поддержка клиентов', 'user@example.com', 'replyMode', 'AUTO_SEND', 'DRAFT_ONLY', 30),
    ('dmitry.volkov@example.com', 'Разработка API', 'dmitry.volkov@example.com', 'replyMode', 'DRAFT_ONLY', 'AUTO_SEND', 50),
    ('dmitry.volkov@example.com', 'Разработка API', 'operator@example.com', 'allowPriorityChange', 'false', 'true', 40),
    ('igor.petrov@example.com', 'Партнёрская интеграция', 'igor.petrov@example.com', 'apiKey', '***',
     CAST(NULL AS TEXT), 27)
) AS v(owner_email, portal_name, actor_email, field_name, old_value, new_value, age_days)
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
JOIN ai_assistants a ON a.portal_id = p.id
JOIN users actor ON actor.email = v.actor_email
WHERE NOT EXISTS (
    SELECT 1 FROM ai_settings_history h
    WHERE h.portal_id = a.portal_id AND h.field_name = v.field_name AND h.new_value IS NOT DISTINCT FROM v.new_value
);

-- Журнал взаимодействий с моделью
INSERT INTO ai_activity_log (assistant_id, portal_id, actor_id, operation, status, ticket_id, model, prompt, response,
                             call_params, prompt_tokens, completion_tokens, total_tokens, duration_ms, error_message,
                             created_at)
SELECT a.id, a.portal_id, actor.id, v.operation, v.status, t.id, v.model, v.prompt, v.response, v.call_params,
       v.prompt_tokens, v.completion_tokens, v.total_tokens, v.duration_ms, v.error_message,
       now() - make_interval(days => v.age_days)
FROM (VALUES
    ('user@example.com', 'Поддержка клиентов', 'user@example.com', 'KEY_UPDATED', 'SUCCESS', CAST(NULL AS VARCHAR),
     'gpt-4o-mini', CAST(NULL AS TEXT), CAST(NULL AS TEXT), CAST(NULL AS TEXT), CAST(NULL AS INTEGER),
     CAST(NULL AS INTEGER), CAST(NULL AS INTEGER), CAST(NULL AS BIGINT), CAST(NULL AS TEXT), 80),
    ('user@example.com', 'Поддержка клиентов', 'user@example.com', 'ANALYSIS', 'SUCCESS',
     'Не приходят письма о новых заявках', 'gpt-4o-mini', 'Проанализируй заявку...',
     'Причина: ошибка авторизации SMTP. Приоритет: высокий.', 'temperature=0.2, maxTokens=1000',
     420, 180, 600, 1850, CAST(NULL AS TEXT), 19),
    ('user@example.com', 'Поддержка клиентов', 'user@example.com', 'REPLY_GENERATED', 'SUCCESS',
     'Не приходят письма о новых заявках', 'gpt-4o-mini', 'Составь ответ клиенту...',
     'Добрый день! Проверили журнал отправки — ошибка авторизации на почтовом сервере...', 'temperature=0.2, maxTokens=1000',
     510, 220, 730, 2100, CAST(NULL AS TEXT), 19),
    ('user@example.com', 'Поддержка клиентов', 'dmitry.volkov@example.com', 'ERROR', 'FAILED',
     'Ошибка 500 при загрузке вложения', 'gpt-4o-mini', 'Проанализируй заявку...', CAST(NULL AS TEXT),
     'temperature=0.2, maxTokens=1000', 380, CAST(NULL AS INTEGER), CAST(NULL AS INTEGER), 60000,
     'Таймаут провайдера: 60 с', 2),
    ('user@example.com', 'Поддержка клиентов', 'anna.smirnova@example.com', 'LIMIT_REACHED', 'CANCELLED',
     CAST(NULL AS VARCHAR), 'gpt-4o-mini', CAST(NULL AS TEXT), CAST(NULL AS TEXT), CAST(NULL AS TEXT),
     CAST(NULL AS INTEGER), CAST(NULL AS INTEGER), CAST(NULL AS INTEGER), CAST(NULL AS BIGINT),
     'Дневной лимит запросов исчерпан', 1),
    ('user@example.com', 'Поддержка клиентов', 'user@example.com', 'CHAT', 'SUCCESS', CAST(NULL AS VARCHAR),
     'gpt-4o-mini', 'Как настроить автоанализ новых заявок?',
     'Включите autoAnalyzeOnCreate в настройках ассистента и сохраните изменения.', 'temperature=0.2, maxTokens=1000',
     180, 95, 275, 920, CAST(NULL AS TEXT), 4),
    ('dmitry.volkov@example.com', 'Разработка API', 'dmitry.volkov@example.com', 'ASSISTANT_ENABLED', 'SUCCESS',
     CAST(NULL AS VARCHAR), 'gpt-4o', CAST(NULL AS TEXT), CAST(NULL AS TEXT), CAST(NULL AS TEXT),
     CAST(NULL AS INTEGER), CAST(NULL AS INTEGER), CAST(NULL AS INTEGER), CAST(NULL AS BIGINT), CAST(NULL AS TEXT), 50),
    ('dmitry.volkov@example.com', 'Разработка API', 'operator@example.com', 'ANALYSIS', 'SUCCESS',
     'Ошибка авторизации по OAuth2', 'gpt-4o', 'Проанализируй заявку...',
     'Клиент использует http вместо https в redirect_uri. Приоритет: критический.', 'temperature=0.3, maxTokens=1500',
     460, 240, 700, 2300, CAST(NULL AS TEXT), 11),
    ('dmitry.volkov@example.com', 'Разработка API', 'operator@example.com', 'NOTIFICATION', 'SUCCESS',
     'Ошибка авторизации по OAuth2', 'gpt-4o', 'Проверь правило оповещения...',
     'TRIGGERED: признаки массового сбоя авторизации.', 'temperature=0.3, maxTokens=1500',
     310, 60, 370, 1100, CAST(NULL AS TEXT), 11)
) AS v(owner_email, portal_name, actor_email, operation, status, ticket_title, model, prompt, response, call_params,
       prompt_tokens, completion_tokens, total_tokens, duration_ms, error_message, age_days)
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
JOIN ai_assistants a ON a.portal_id = p.id
JOIN users actor ON actor.email = v.actor_email
LEFT JOIN ticket_model t ON t.portal_id = p.id AND t.title = v.ticket_title
WHERE NOT EXISTS (
    SELECT 1 FROM ai_activity_log l
    WHERE l.portal_id = a.portal_id AND l.operation = v.operation AND l.status = v.status
);

-- Результаты анализа заявок
INSERT INTO ticket_ai_analyses (assistant_id, portal_id, ticket_id, activity_log_id, prompt, analysis_text,
                                created_by, created_at, is_deleted, time_delete)
SELECT a.id, a.portal_id, t.id, NULL, v.prompt, v.analysis_text, u.id,
       now() - make_interval(days => v.age_days), false, NULL
FROM (VALUES
    ('user@example.com', 'Поддержка клиентов', 'Не приходят письма о новых заявках', 'user@example.com',
     'Оцени заявку: суть проблемы, приоритет, следующие шаги.',
     'Проблема: ошибка авторизации на SMTP. Приоритет: высокий. Шаги: проверить креды почты, журнал отправки, повторить тестовое письмо.', 19),
    ('user@example.com', 'Поддержка клиентов', 'Ошибка 500 при загрузке вложения', 'dmitry.volkov@example.com',
     'Оцени заявку: суть проблемы, приоритет, следующие шаги.',
     'Проблема: таймаут записи вложения в MinIO при размере более 2 МБ. Приоритет: критический. Шаги: увеличить таймаут, проверить лимиты.', 2),
    ('dmitry.volkov@example.com', 'Разработка API', 'Ошибка авторизации по OAuth2', 'operator@example.com',
     'Разбери обращение по API: категория, вероятная причина, что проверить в первую очередь.',
     'Категория: авторизация OAuth2. Причина: redirect_uri со схемой http. Проверить настройки клиента в Keycloak.', 11)
) AS v(owner_email, portal_name, ticket_title, created_by_email, prompt, analysis_text, age_days)
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
JOIN ai_assistants a ON a.portal_id = p.id
JOIN ticket_model t ON t.portal_id = p.id AND t.title = v.ticket_title
JOIN users u ON u.email = v.created_by_email
WHERE NOT EXISTS (
    SELECT 1 FROM ticket_ai_analyses ta WHERE ta.ticket_id = t.id AND ta.analysis_text = v.analysis_text
);

-- Черновики ответов ИИ
INSERT INTO ai_reply_drafts (assistant_id, portal_id, ticket_id, analysis_id, original_text, edited_text, status,
                             created_by, edited_by, sent_message_id, created_at, updated_at, version, is_deleted,
                             time_delete)
SELECT a.id, a.portal_id, t.id, NULL, v.original_text, v.edited_text, v.status, creator.id, editor.id, NULL,
       now() - make_interval(days => v.age_days),
       CASE WHEN v.updated_days IS NULL THEN NULL ELSE now() - make_interval(days => v.updated_days) END,
       0, false, NULL
FROM (VALUES
    ('user@example.com', 'Поддержка клиентов', 'Не приходят письма о новых заявках', 'user@example.com',
     'Добрый день! Проверили журнал отправки: ошибка авторизации на почтовом сервере. Исправление уже готовится.',
     CAST(NULL AS TEXT), 'DRAFT', CAST(NULL AS VARCHAR), 19, CAST(NULL AS INTEGER)),
    ('user@example.com', 'Поддержка клиентов', 'Не приходят письма о новых заявках', 'user@example.com',
     'Добрый день! Проверили журнал отправки: ошибка авторизации на почтовом сервере. Исправление выкатили, письма снова доставляются.',
     'Добрый день! Исправление выкатили, письма снова доставляются. Подтвердите, пожалуйста, что уведомления приходят.',
     'SENT', 'anna.smirnova@example.com', 18, 18),
    ('user@example.com', 'Поддержка клиентов', 'Ошибка 500 при загрузке вложения', 'dmitry.volkov@example.com',
     'Добрый день! Ошибка связана с таймаутом записи файла в хранилище. Мы увеличили таймаут.',
     'Добрый день! Ошибка связана с таймаутом записи файла в хранилище. Мы увеличили таймаут и проверим после выкладки.',
     'EDITED', 'dmitry.volkov@example.com', 4, 3),
    ('dmitry.volkov@example.com', 'Разработка API', 'Ошибка авторизации по OAuth2', 'operator@example.com',
     'Проверьте, пожалуйста, redirect_uri клиента: используется схема http вместо https.',
     CAST(NULL AS TEXT), 'REJECTED', 'operator@example.com', 10, 10)
) AS v(owner_email, portal_name, ticket_title, created_by_email, original_text, edited_text, status,
       edited_by_email, age_days, updated_days)
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
JOIN ai_assistants a ON a.portal_id = p.id
JOIN ticket_model t ON t.portal_id = p.id AND t.title = v.ticket_title
JOIN users creator ON creator.email = v.created_by_email
LEFT JOIN users editor ON editor.email = v.edited_by_email
WHERE NOT EXISTS (
    SELECT 1 FROM ai_reply_drafts d WHERE d.ticket_id = t.id AND d.original_text = v.original_text
);

-- История чата: портальный чат и чат заявок
INSERT INTO ai_chat_messages (assistant_id, portal_id, ticket_id, role, author_user_id, content, activity_log_id,
                              created_at, is_deleted, time_delete)
SELECT a.id, a.portal_id, t.id, v.role, au.id, v.content, NULL,
       now() - make_interval(days => v.age_days), false, NULL
FROM (VALUES
    ('user@example.com', 'Поддержка клиентов', CAST(NULL AS VARCHAR), 'USER', 'user@example.com',
     'Как настроить автоанализ новых заявок?', 4),
    ('user@example.com', 'Поддержка клиентов', CAST(NULL AS VARCHAR), 'ASSISTANT', CAST(NULL AS VARCHAR),
     'Включите autoAnalyzeOnCreate в настройках ассистента и сохраните изменения.', 4),
    ('user@example.com', 'Поддержка клиентов', 'Не приходят письма о новых заявках', 'USER', 'user@example.com',
     'Почему письма не доходят получателям?', 19),
    ('user@example.com', 'Поддержка клиентов', 'Не приходят письма о новых заявках', 'ASSISTANT', CAST(NULL AS VARCHAR),
     'Вероятная причина — ошибка авторизации SMTP. Проверьте журнал отправки и настройки почты.', 19),
    ('dmitry.volkov@example.com', 'Разработка API', CAST(NULL AS VARCHAR), 'USER', 'dmitry.volkov@example.com',
     'Какие ограничения у webhook?', 5),
    ('dmitry.volkov@example.com', 'Разработка API', CAST(NULL AS VARCHAR), 'ASSISTANT', CAST(NULL AS VARCHAR),
     'Подписка переживает до трёх повторных доставок с экспоненциальной задержкой.', 5)
) AS v(owner_email, portal_name, ticket_title, role, author_email, content, age_days)
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
JOIN ai_assistants a ON a.portal_id = p.id
LEFT JOIN ticket_model t ON t.portal_id = p.id AND t.title = v.ticket_title
LEFT JOIN users au ON au.email = v.author_email
WHERE NOT EXISTS (SELECT 1 FROM ai_chat_messages m WHERE m.portal_id = a.portal_id AND m.content = v.content);

-- Правила ИИ-оповещений
INSERT INTO ai_notification_rules (assistant_id, portal_id, name, condition_prompt, enabled, created_at, updated_at,
                                   is_deleted, time_delete)
SELECT a.id, a.portal_id, v.name, v.condition_prompt, v.enabled, now() - make_interval(days => v.age_days),
       CASE WHEN v.updated_days IS NULL THEN NULL ELSE now() - make_interval(days => v.updated_days) END,
       false, NULL
FROM (VALUES
    ('user@example.com', 'Поддержка клиентов', 'Критическая заявка без ответа',
     'Уведомить команду, если заявка имеет приоритет CRITICAL и по ней нет ответа более двух часов.', true, 60, 20),
    ('user@example.com', 'Поддержка клиентов', 'Упоминание возврата средств',
     'Уведомить руководителя, если в заявке упоминается возврат денег или компенсация.', false, 45, 15),
    ('dmitry.volkov@example.com', 'Разработка API', 'Инцидент авторизации',
     'Уведомить команду, если в заявке есть признаки массового сбоя авторизации OAuth2.', true, 40, 10)
) AS v(owner_email, portal_name, name, condition_prompt, enabled, age_days, updated_days)
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
JOIN ai_assistants a ON a.portal_id = p.id
WHERE NOT EXISTS (SELECT 1 FROM ai_notification_rules r WHERE r.portal_id = a.portal_id AND r.name = v.name);

-- Персональные настройки ИИ-оповещений
INSERT INTO user_ai_notification_preferences (user_id, portal_id, event, in_app_enabled, email_enabled, is_deleted,
                                              time_delete)
SELECT u.id, p.id, v.event, v.in_app_enabled, v.email_enabled, false, NULL
FROM (VALUES
    ('user@example.com', 'user@example.com', 'Поддержка клиентов', 'AI_ANALYSIS_READY', true, true),
    ('user@example.com', 'user@example.com', 'Поддержка клиентов', 'AI_REPLY_SUGGESTED', true, true),
    ('user@example.com', 'user@example.com', 'Поддержка клиентов', 'AI_ERROR', true, false),
    ('anna.smirnova@example.com', 'user@example.com', 'Поддержка клиентов', 'AI_ANALYSIS_READY', true, false),
    ('dmitry.volkov@example.com', 'dmitry.volkov@example.com', 'Разработка API', 'AI_LIMIT_REACHED', true, true)
) AS v(user_email, owner_email, portal_name, event, in_app_enabled, email_enabled)
JOIN users u ON u.email = v.user_email
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
ON CONFLICT (user_id, portal_id, event) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Уведомления и настройки оповещений
-- ---------------------------------------------------------------------------

INSERT INTO notifications (is_read, recipient_id, event, ticket_id, portal_id, title, group_id, created_at)
SELECT v.is_read, u.id, v.event, t.id, p.id, v.title, NULL, now() - make_interval(days => v.age_days)
FROM (VALUES
    ('user@example.com', 'NEW_TICKET', 'user@example.com', 'Поддержка клиентов', 'Не приходят письма о новых заявках',
     'Новая заявка: Не приходят письма о новых заявках', true, 20),
    ('anna.smirnova@example.com', 'NEW_MESSAGE', 'user@example.com', 'Поддержка клиентов',
     'Не приходят письма о новых заявках', 'Новое сообщение в заявке: Не приходят письма о новых заявках', false, 19),
    ('user@example.com', 'AI_ANALYSIS_READY', 'user@example.com', 'Поддержка клиентов',
     'Не приходят письма о новых заявках', 'ИИ-анализ заявки готов', false, 19),
    ('user@example.com', 'AI_REPLY_SUGGESTED', 'user@example.com', 'Поддержка клиентов',
     'Не приходят письма о новых заявках', 'ИИ подготовил черновик ответа', true, 19),
    ('dmitry.volkov@example.com', 'PORTAL_TRANSFER_REQUESTED', 'anna.smirnova@example.com', 'Продажи и CRM',
     CAST(NULL AS VARCHAR), 'Запрос на передачу портала «Продажи и CRM»', false, 5),
    ('anna.smirnova@example.com', 'AI_LIMIT_REACHED', 'user@example.com', 'Поддержка клиентов',
     CAST(NULL AS VARCHAR), 'Исчерпан дневной лимит запросов ИИ-ассистента', false, 1),
    ('elena.kuznetsova@example.com', 'NEW_TICKET', 'anna.smirnova@example.com', 'Продажи и CRM',
     'Отчёт по продажам за квартал', 'Новая заявка: Отчёт по продажам за квартал', false, 3)
) AS v(recipient_email, event, owner_email, portal_name, ticket_title, title, is_read, age_days)
JOIN users u ON u.email = v.recipient_email
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
LEFT JOIN ticket_model t ON t.portal_id = p.id AND t.title = v.ticket_title
WHERE NOT EXISTS (
    SELECT 1 FROM notifications n
    WHERE n.recipient_id = u.id AND n.event = v.event AND n.title = v.title
);

INSERT INTO user_notification_preferences (user_id, repeat_enabled, repeat_interval_minutes)
SELECT u.id, v.repeat_enabled, v.repeat_interval_minutes
FROM (VALUES
    ('user@example.com', true, 60),
    ('anna.smirnova@example.com', false, 30),
    ('operator@example.com', true, 120),
    ('dmitry.volkov@example.com', true, 45)
) AS v(user_email, repeat_enabled, repeat_interval_minutes)
JOIN users u ON u.email = v.user_email
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO user_notification_preferences_events (preferences_id, event)
SELECT pref.id, v.event
FROM (VALUES
    ('user@example.com', 'NEW_TICKET'),
    ('user@example.com', 'NEW_MESSAGE'),
    ('user@example.com', 'AI_ANALYSIS_READY'),
    ('user@example.com', 'AI_REPLY_SUGGESTED'),
    ('anna.smirnova@example.com', 'NEW_TICKET'),
    ('anna.smirnova@example.com', 'NEW_MESSAGE'),
    ('anna.smirnova@example.com', 'CHANGE_TICKET'),
    ('operator@example.com', 'NEW_TICKET'),
    ('operator@example.com', 'NEW_SYSTEM_MESSAGE'),
    ('dmitry.volkov@example.com', 'NEW_TICKET'),
    ('dmitry.volkov@example.com', 'AI_ERROR')
) AS v(user_email, event)
JOIN users u ON u.email = v.user_email
JOIN user_notification_preferences pref ON pref.user_id = u.id
ON CONFLICT (preferences_id, event) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Журнал email и стоп-лист
-- ---------------------------------------------------------------------------

INSERT INTO email_log (id, version, notification_event, recipient, sender, title, sent_at)
SELECT nextval('email_log_seq'), 0, v.notification_event, v.recipient, 'noreply@example.com', v.title,
       (now() - make_interval(days => v.age_days))::timestamp
FROM (VALUES
    ('NEW_TICKET', 'anna.smirnova@example.com', 'Новая заявка: Не приходят письма о новых заявках', 20),
    ('NEW_MESSAGE', 'user@example.com', 'Новое сообщение в заявке: Не приходят письма о новых заявках', 19),
    ('AI_ANALYSIS_READY', 'user@example.com', 'ИИ-анализ заявки готов', 19),
    ('NEW_TICKET', 'elena.kuznetsova@example.com', 'Новая заявка: Отчёт по продажам за квартал', 3)
) AS v(notification_event, recipient, title, age_days)
WHERE NOT EXISTS (SELECT 1 FROM email_log e WHERE e.recipient = v.recipient AND e.title = v.title);

INSERT INTO unsubscribed_emails (email, mute_event, in_stop_list_at)
VALUES
    ('maria.sokolova@example.com', 'NEW_MESSAGE', now() - interval '14 days'),
    ('sergey.orlov@example.com', 'NEW_TICKET_OR_MESSAGE', now() - interval '7 days')
ON CONFLICT (email) DO NOTHING;

-- ---------------------------------------------------------------------------
-- История порталов и передача владения
-- ---------------------------------------------------------------------------

INSERT INTO portal_transfer_requests (portal_id, initiator_id, proposed_owner_id, reason_initiator, reason_proposed,
                                      keep_old_owner, status, created_at, expires_at, decided_at)
SELECT p.id, ini.id, prop.id, v.reason_initiator, v.reason_proposed, v.keep_old_owner, v.status,
       now() - make_interval(days => v.created_days),
       now() + make_interval(days => v.expires_offset),
       CASE WHEN v.decided_days IS NULL THEN NULL ELSE now() - make_interval(days => v.decided_days) END
FROM (VALUES
    ('anna.smirnova@example.com', 'Продажи и CRM', 'anna.smirnova@example.com', 'dmitry.volkov@example.com',
     'Передаю портал коллеге из-за смены зоны ответственности.', CAST(NULL AS VARCHAR), true, 'PENDING', 5, 2,
     CAST(NULL AS INTEGER)),
    ('elena.kuznetsova@example.com', 'Внутренняя база знаний', 'elena.kuznetsova@example.com',
     'maria.sokolova@example.com', 'Нужен доступ к управлению регламентами во время отпуска.', 'Согласовано с руководителем.',
     true, 'ACCEPTED', 35, -28, 30)
) AS v(owner_email, portal_name, initiator_email, proposed_email, reason_initiator, reason_proposed, keep_old_owner,
       status, created_days, expires_offset, decided_days)
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
JOIN users ini ON ini.email = v.initiator_email
JOIN users prop ON prop.email = v.proposed_email
WHERE NOT EXISTS (
    SELECT 1 FROM portal_transfer_requests r WHERE r.portal_id = p.id AND r.status = v.status
);

INSERT INTO portal_history (portal_id, event, actor_id, target_user_id, reason, field_name, old_value, new_value,
                            created_at)
SELECT p.id, v.event, actor.id, target.id, v.reason, v.field_name, v.old_value, v.new_value,
       now() - make_interval(days => v.age_days)
FROM (VALUES
    ('user@example.com', 'Поддержка клиентов', 'VISIBILITY_CHANGED', 'user@example.com', CAST(NULL AS VARCHAR),
     CAST(NULL AS VARCHAR), 'isPublic', 'false', 'true', 88),
    ('user@example.com', 'Поддержка клиентов', 'USERS_CHANGED', 'user@example.com', 'anna.smirnova@example.com',
     CAST(NULL AS VARCHAR), 'allowedUserIds', CAST(NULL AS VARCHAR), 'anna.smirnova@example.com', 70),
    ('anna.smirnova@example.com', 'Продажи и CRM', 'TRANSFER_REQUESTED', 'anna.smirnova@example.com',
     'dmitry.volkov@example.com', 'Передаю портал коллеге из-за смены зоны ответственности.', CAST(NULL AS VARCHAR),
     CAST(NULL AS VARCHAR), CAST(NULL AS VARCHAR), 5),
    ('dmitry.volkov@example.com', 'Разработка API', 'NAME_CHANGED', 'dmitry.volkov@example.com', CAST(NULL AS VARCHAR),
     CAST(NULL AS VARCHAR), 'name', 'API', 'Разработка API', 55),
    ('dmitry.volkov@example.com', 'Разработка API', 'DESCRIPTION_CHANGED', 'dmitry.volkov@example.com',
     CAST(NULL AS VARCHAR), CAST(NULL AS VARCHAR), 'description', CAST(NULL AS VARCHAR),
     'Портал команд интеграции: OAuth2, webhooks, лимиты и документация.', 54),
    ('elena.kuznetsova@example.com', 'Внутренняя база знаний', 'TRANSFER_REQUESTED', 'elena.kuznetsova@example.com',
     'maria.sokolova@example.com', 'Нужен доступ к управлению регламентами во время отпуска.', CAST(NULL AS VARCHAR),
     CAST(NULL AS VARCHAR), CAST(NULL AS VARCHAR), 35),
    ('elena.kuznetsova@example.com', 'Внутренняя база знаний', 'TRANSFER_ACCEPTED', 'maria.sokolova@example.com',
     'elena.kuznetsova@example.com', 'Согласовано с руководителем.', CAST(NULL AS VARCHAR), CAST(NULL AS VARCHAR),
     CAST(NULL AS VARCHAR), 30),
    ('user@example.com', 'Архив 2024', 'PORTAL_DELETED', 'user@example.com', CAST(NULL AS VARCHAR),
     CAST(NULL AS VARCHAR), CAST(NULL AS VARCHAR), CAST(NULL AS VARCHAR), CAST(NULL AS VARCHAR), 10)
) AS v(owner_email, portal_name, event, actor_email, target_email, reason, field_name, old_value, new_value, age_days)
JOIN users o ON o.email = v.owner_email
JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
LEFT JOIN users actor ON actor.email = v.actor_email
LEFT JOIN users target ON target.email = v.target_email
WHERE NOT EXISTS (
    SELECT 1 FROM portal_history h
    WHERE h.portal_id = p.id AND h.event = v.event
);

-- ---------------------------------------------------------------------------
-- База знаний: категории и статьи
-- ---------------------------------------------------------------------------

INSERT INTO knowledgebase_categories (name, description, created_at, is_deleted, time_delete, version)
SELECT v.name, v.description, now() - make_interval(days => v.age_days), v.is_deleted,
       CASE WHEN v.deleted_days IS NULL THEN NULL ELSE now() - make_interval(days => v.deleted_days) END, 0
FROM (VALUES
    ('Оплата и биллинг', 'Тарифы, счета, возвраты и способы оплаты.', 200, false, CAST(NULL AS INTEGER)),
    ('Доставка и логистика', 'Сроки, трекинг и правила доставки заказов.', 190, false, CAST(NULL AS INTEGER)),
    ('Технические вопросы', 'Настройки аккаунта, почта, доступы и типовые ошибки.', 180, false, CAST(NULL AS INTEGER)),
    ('Интеграции и API', 'OAuth2, webhooks, лимиты и примеры запросов.', 170, false, CAST(NULL AS INTEGER)),
    ('Устаревшие материалы', 'Категория скрыта после ревизии справочника.', 160, true, 5)
) AS v(name, description, age_days, is_deleted, deleted_days)
WHERE NOT EXISTS (
    SELECT 1 FROM knowledgebase_categories c WHERE lower(c.name) = lower(v.name)
);

INSERT INTO knowledgebase_articles (question, answer, category_id, portal_id, created_at, is_deleted, time_delete,
                                    version)
SELECT v.question, v.answer, c.id, p.id, now() - make_interval(days => v.age_days), v.is_deleted,
       CASE WHEN v.deleted_days IS NULL THEN NULL ELSE now() - make_interval(days => v.deleted_days) END, 0
FROM (VALUES
    ('Как изменить пароль?', 'Пароль меняется в личном кабинете Keycloak: раздел «Учётная запись» → «Безопасность».',
     'Технические вопросы', CAST(NULL AS VARCHAR), CAST(NULL AS VARCHAR), 150, false, CAST(NULL AS INTEGER)),
    ('Как отключить email-уведомления?', 'В настройках профиля снимите флаг «Email» у нужных событий или добавьте адрес в стоп-лист рассылок.',
     'Технические вопросы', CAST(NULL AS VARCHAR), CAST(NULL AS VARCHAR), 140, false, CAST(NULL AS INTEGER)),
    ('Почему не приходят письма о новых заявках?', 'Проверьте журнал отправки и настройки SMTP: чаще всего причина — неверный логин или пароль почтового сервера.',
     'Технические вопросы', 'user@example.com', 'Поддержка клиентов', 60, false, CAST(NULL AS INTEGER)),
    ('Как пригласить доверенного пользователя?', 'Владелец портала добавляет пользователя в список доверенных на странице настроек портала.',
     'Технические вопросы', 'user@example.com', 'Поддержка клиентов', 50, false, CAST(NULL AS INTEGER)),
    ('Как создать сделку в CRM?', 'Сделка создаётся на карточке клиента кнопкой «Новая сделка». Поле «Клиент» обязательно и должно содержать ИНН.',
     'Интеграции и API', 'anna.smirnova@example.com', 'Продажи и CRM', 30, false, CAST(NULL AS INTEGER)),
    ('Как получить OAuth2-токен?', 'Отправьте authorization code на эндпоинт /oauth2/token с корректным redirect_uri и client_secret.',
     'Интеграции и API', 'dmitry.volkov@example.com', 'Разработка API', 40, false, CAST(NULL AS INTEGER)),
    ('Какие лимиты на webhook?', 'Подписка переживает до трёх повторных доставок с экспоненциальной задержкой, тело запроса подписывается HMAC-SHA256.',
     'Интеграции и API', 'dmitry.volkov@example.com', 'Разработка API', 35, false, CAST(NULL AS INTEGER)),
    ('Устаревшая инструкция по оплате', 'Эта статья скрыта после перехода на новый биллинг.', 'Оплата и биллинг',
     'user@example.com', 'Поддержка клиентов', 120, true, 12)
) AS v(question, answer, category_name, owner_email, portal_name, age_days, is_deleted, deleted_days)
JOIN knowledgebase_categories c ON lower(c.name) = lower(v.category_name) AND c.is_deleted = false
LEFT JOIN users o ON o.email = v.owner_email
LEFT JOIN portals p ON p.owner_id = o.id AND p.name = v.portal_name
WHERE NOT EXISTS (SELECT 1 FROM knowledgebase_articles a WHERE a.question = v.question);
