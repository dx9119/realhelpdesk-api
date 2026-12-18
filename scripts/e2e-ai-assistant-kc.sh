#!/usr/bin/env bash
# E2E: ИИ-ассистент портала через Keycloak (Bearer) и реальный OpenAI-совместимый провайдер.
#
# Проверяет сквозной сценарий на живом стеке:
#   - без токена эндпоинты ассистента отвечают 401;
#   - настройка ассистента (baseUrl, model, apiKey), ключ уходит в Vault и в ответе не возвращается;
#   - включение ассистента;
#   - одиночный анализ заявки: непустой ответ модели, история анализов, журнал активности;
#   - генерация черновика ответа, редактирование и отправка: сообщение в заявке с senderType=AI;
#   - чат портала и чат заявки с историей;
#   - журнал изменений настроек.
#
# Провайдер — локальный OpenAI-совместимый сервер (llama.cpp и т.п.):
#   AI_AGENT_URL (по умолчанию http://127.0.0.1:8090/v1),
#   AI_AGENT_MODEL (qwen4),
#   ключ — AI_AGENT_API_KEY или файл AI_AGENT_KEY_FILE (/run/media/r2d2/ai/config/api-key).
#
# Требования: приложение на хосте (make run-local), SPRING_PROFILES_ACTIVE=dev,host,
# доступный ИИ-агент, docker для psql.
# Перед прогоном удаляет артефакты прошлых прогонов (портал с префиксом e2e-ai) —
# прогон идемпотентен. Пароли — из Vault (scripts/e2e-credentials.sh).

set -u

BASE=${BASE:-http://localhost:8080/api/v1}
KEYCLOAK=${KEYCLOAK:-http://localhost:8180}
REALM=${REALM:-realhelpdesk}
CLIENT=${CLIENT:-realhelpdesk-api}
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

AI_AGENT_URL=${AI_AGENT_URL:-http://127.0.0.1:8090/v1}
AI_AGENT_MODEL=${AI_AGENT_MODEL:-qwen4}
AI_AGENT_KEY_FILE=${AI_AGENT_KEY_FILE:-/run/media/r2d2/ai/config/api-key}
if [ -z "${AI_AGENT_API_KEY:-}" ] && [ -f "$AI_AGENT_KEY_FILE" ]; then
  AI_AGENT_API_KEY=$(tr -d '\r\n' < "$AI_AGENT_KEY_FILE")
fi
AI_AGENT_API_KEY=${AI_AGENT_API_KEY:-}

# Префикс артефактов: по нему чистим БД перед прогоном.
AI_PREFIX="e2e-ai"

COUNT_FAIL=0
COUNT_PASS=0

step() { echo; echo "── $1"; }
check() { # check <фактический код> <ожидаемый код> <описание>
  if [ "$1" = "$2" ]; then
    COUNT_PASS=$((COUNT_PASS + 1))
    echo "  OK   $3 -> $2"
  else
    COUNT_FAIL=$((COUNT_FAIL + 1))
    echo "  FAIL $3 (факт: $1, ожидалось: $2)"
  fi
}
check_contains() { # check_contains <подстрока> <строка> <описание>
  if printf '%s' "$2" | grep -qF "$1"; then
    COUNT_PASS=$((COUNT_PASS + 1))
    echo "  OK   $3 содержит '$1'"
  else
    COUNT_FAIL=$((COUNT_FAIL + 1))
    echo "  FAIL $3 (нет '$1' в: $(printf '%s' "$2" | head -c 300))"
  fi
}
check_not_contains() { # check_not_contains <подстрока> <строка> <описание>
  if printf '%s' "$2" | grep -qF "$1"; then
    COUNT_FAIL=$((COUNT_FAIL + 1))
    echo "  FAIL $3: найдено запрещённое '$1'"
  else
    COUNT_PASS=$((COUNT_PASS + 1))
    echo "  OK   $3 не содержит '$1'"
  fi
}
check_positive() { # check_positive <число> <описание>
  if [ "${1:-0}" -gt 0 ] 2>/dev/null; then
    COUNT_PASS=$((COUNT_PASS + 1))
    echo "  OK   $2 ($1)"
  else
    COUNT_FAIL=$((COUNT_FAIL + 1))
    echo "  FAIL $2 (факт: ${1:-пусто})"
  fi
}

# ── Утилиты БД ────────────────────────────────────────────────

PSQL_ENV=()
[ -f infrastructure/.env.runtime ] && PSQL_ENV=(--env-file infrastructure/.env.runtime)

psql_query() { # psql_query <sql>
  local cid
  cid=$(docker compose "${PSQL_ENV[@]}" -f infrastructure/docker-compose.yaml --profile infra ps -q postgres 2>/dev/null)
  if [ -z "$cid" ]; then
    echo "  FAIL контейнер postgres не запущен — выполните: make dev-run" >&2
    exit 1
  fi
  docker exec "$cid" psql -U user -d desk -tA -c "$1"
}

# ── Keycloak / HTTP helpers ───────────────────────────────────

kc_token() { # kc_token <email> <password> — печатает access_token
  local c
  c=$(curl -s -o "$TMP/kc-token.json" -w '%{http_code}' -X POST \
    "$KEYCLOAK/realms/$REALM/protocol/openid-connect/token" \
    -H 'Content-Type: application/x-www-form-urlencoded' \
    --data-urlencode "grant_type=password" --data-urlencode "client_id=$CLIENT" \
    --data-urlencode "username=$1" --data-urlencode "password=$2" \
    --data-urlencode "scope=openid")
  [ "$c" = "200" ] || { echo ""; return 1; }
  python3 -c "import json; print(json.load(open('$TMP/kc-token.json')).get('access_token',''))"
}

api() { # api <method> <path> <token> [body] — печатает "статус|тело"
  local method="$1" path="$2" token="$3" body="${4:-}"
  local args=(-sk -w '\n%{http_code}' -X "$method" -H "Content-Type: application/json")
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$body" ] && args+=(-d "$body")
  local resp status body_out
  resp=$(curl "${args[@]}" "$BASE$path")
  status=$(printf '%s' "$resp" | tail -1)
  body_out=$(printf '%s' "$resp" | sed '$d')
  printf '%s|%s' "$status" "$body_out"
}

status_of() { printf '%s' "$1" | cut -d'|' -f1; }
body_of() { printf '%s' "$1" | cut -d'|' -f2-; }

json_field() { # json_field <json> <field>
  printf '%s' "$1" | python3 -c "import json,sys; d=json.load(sys.stdin); v=d.get(sys.argv[1]); print('' if v is None else v)" "$2" 2>/dev/null || echo ""
}

json_len() { # json_len <json> <field> — длина строкового поля
  printf '%s' "$1" | python3 -c "import json,sys; d=json.load(sys.stdin); print(len(str(d.get(sys.argv[1]) or '')))" "$2" 2>/dev/null || echo "0"
}

json_has() { # json_has <json> <python-выражение над d> — печатает yes/no
  printf '%s' "$1" | python3 -c "
import json, sys
d = json.load(sys.stdin)
print('yes' if ($2) else 'no')
" 2>/dev/null || echo "no"
}

require_value() { # require_value <значение> <описание>
  if [ -z "$1" ]; then
    echo "  FAIL не удалось получить: $2"
    exit 1
  fi
}

# ── Готовность стека и провайдера ─────────────────────────────

step "Готовность Keycloak, realm $REALM и ИИ-провайдера"
if [ "$(curl -s -o /dev/null -w '%{http_code}' "$KEYCLOAK/realms/$REALM/.well-known/openid-configuration")" != "200" ]; then
  echo "  FAIL Keycloak недоступен на $KEYCLOAK — поднимите стек: make dev-run"
  exit 1
fi
echo "  OK   discovery realm'а доступен"

agent_args=(-s -o /dev/null -w '%{http_code}' -m 10)
[ -n "$AI_AGENT_API_KEY" ] && agent_args+=(-H "Authorization: Bearer $AI_AGENT_API_KEY")
AGENT_CODE=$(curl "${agent_args[@]}" "$AI_AGENT_URL/models")
if [ "$AGENT_CODE" != "200" ]; then
  echo "  FAIL ИИ-провайдер недоступен на $AI_AGENT_URL/models (HTTP $AGENT_CODE) — запустите локальный агент"
  echo "       или задайте AI_AGENT_URL/AI_AGENT_MODEL/AI_AGENT_API_KEY"
  exit 1
fi
echo "  OK   провайдер $AI_AGENT_URL отвечает (модель $AI_AGENT_MODEL)"

# Креды тестовых пользователей — из Vault (см. scripts/e2e-credentials.sh).
# shellcheck source=e2e-credentials.sh
source "$(dirname "$0")/e2e-credentials.sh"

USER_TOKEN=$(kc_token "$USER_EMAIL" "$USER_PASS")
require_value "$USER_TOKEN" "токен $USER_EMAIL"
echo "  OK   токен $USER_EMAIL получен"

OPER_TOKEN=$(kc_token "$OPER_EMAIL" "$OPER_PASS")
require_value "$OPER_TOKEN" "токен $OPER_EMAIL"
echo "  OK   токен $OPER_EMAIL получен"

# ── Очистка артефактов прошлых прогонов ───────────────────────

step "Очистка артефактов прошлых прогонов"
# Лимит порталов по умолчанию — 2; стенд может быть занят другими сценариями,
# поэтому для e2e-пользователей снимаем ограничение.
psql_query "update users set portal_cunt_limit = 100
where email in ('$USER_EMAIL', '$OPER_EMAIL') and coalesce(portal_cunt_limit, 0) < 100;" >/dev/null 2>&1
if psql_query "
delete from ticket_ai_analyses where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from ai_reply_drafts where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from ai_chat_messages where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from ai_notification_rules where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from user_ai_notification_preferences where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from ai_settings_history where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from ai_activity_log where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from attachment_model where message_id in (
  select m.id from message_model m join ticket_model t on t.id = m.ticket_id
  join portals p on p.id = t.portal_id where p.name like '$AI_PREFIX%');
delete from message_model where ticket_id in (
  select t.id from ticket_model t join portals p on p.id = t.portal_id where p.name like '$AI_PREFIX%');
-- message_model.ai_assistant_id ссылается на ai_assistants, поэтому ассистенты удаляются после сообщений
delete from ai_assistants where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from ticket_model where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from notifications where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from portal_history where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from portal_transfer_requests where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from portal_access where portal_id in (select id from portals where name like '$AI_PREFIX%');
delete from portals where name like '$AI_PREFIX%';
" >/dev/null 2>&1; then
  echo "  OK   артефакты прошлых прогонов удалены"
else
  echo "  FAIL очистка БД не удалась — postgres поднят? (make dev-run)"
  exit 1
fi

# ── Портал, заявка и сообщение ────────────────────────────────

step "Портал и заявка для сценария"
RESP=$(api POST "/portals" "$USER_TOKEN" "{\"name\":\"$AI_PREFIX-portal\",\"description\":\"E2E ИИ-ассистента\"}")
check "$(status_of "$RESP")" "201" "POST /portals"
PORTAL_ID=$(json_field "$(body_of "$RESP")" "id")
require_value "$PORTAL_ID" "portalId"
echo "  portalId=$PORTAL_ID"

RESP=$(api POST "/portals/$PORTAL_ID/tickets" "$USER_TOKEN" \
  "{\"title\":\"$AI_PREFIX: не приходят письма о новых заявках\",\"body\":\"Письма о новых заявках не доставляются получателям. SMTP отвечает ошибкой авторизации.\"}")
check "$(status_of "$RESP")" "201" "POST заявки"
TICKET_ID=$(json_field "$(body_of "$RESP")" "id")
require_value "$TICKET_ID" "ticketId"
echo "  ticketId=$TICKET_ID"

RESP=$(api POST "/portals/$PORTAL_ID/tickets/$TICKET_ID/messages" "$USER_TOKEN" \
  '{"messageText":"Здравствуйте! Письма о новых заявках перестали приходить после обновления почтового сервера."}')
check "$(status_of "$RESP")" "201" "POST сообщения в заявке"

# ── Доступ без токена ─────────────────────────────────────────

step "Доступ без токена"
check "$(status_of "$(api GET "/portals/$PORTAL_ID/ai-assistant" "" "")")" "401" "GET настроек ассистента без токена"
check "$(status_of "$(api POST "/portals/$PORTAL_ID/ai-assistant/chat" "" '{"message":"привет"}')")" "401" "POST чата без токена"

# ── Настройка и включение ассистента ──────────────────────────

step "Настройка ассистента"
# maxTokens с запасом: reasoning-модели тратят часть лимита на рассуждения до ответа.
SETTINGS=$(cat <<JSON
{
  "displayName": "E2E ассистент",
  "baseUrl": "$AI_AGENT_URL",
  "model": "$AI_AGENT_MODEL",
  "temperature": 0.1,
  "maxTokens": 1024,
  "timeoutSeconds": 300,
  "apiKey": "$AI_AGENT_API_KEY",
  "systemPrompt": "Ты — ИИ-ассистент службы поддержки. Отвечай кратко и по-русски.",
  "analysisPrompt": "Кратко проанализируй заявку службы поддержки: суть проблемы, вероятная причина и следующий шаг. Не более 80 слов.",
  "replyPrompt": "Напиши вежливый ответ клиенту по заявке. Не более 60 слов, без выдуманных фактов.",
  "notificationPrompt": "Проверь условие уведомления для заявки. Ответь TRIGGERED или NOT_TRIGGERED и кратко объясни.",
  "chatPrompt": "Ответь на вопрос пользователя кратко, по-русски, опираясь на контекст портала.",
  "replyMode": "DRAFT_ONLY",
  "knowledgeScope": "PORTAL_ONLY",
  "ticketScope": "ALL",
  "analyzeAttachments": false,
  "maskPii": true,
  "allowStatusChange": false,
  "allowPriorityChange": false,
  "allowChat": true,
  "autoAnalyzeOnCreate": false,
  "autoAnalyzeOnMessage": false,
  "maxArticles": 3,
  "maxKnowledgeChars": 4000,
  "maxInputChars": 6000,
  "maxAttachmentChars": 1000,
  "maxAttachmentBytes": 1048576,
  "dailyRequests": 100,
  "dailyTokens": 200000,
  "monthlyTokens": 2000000,
  "chatDailyRequests": 50,
  "batchDailyRequests": 10,
  "maxBatchSize": 10,
  "maxVariants": 1
}
JSON
)
RESP=$(api PUT "/portals/$PORTAL_ID/ai-assistant" "$USER_TOKEN" "$SETTINGS")
check "$(status_of "$RESP")" "200" "PUT настроек ассистента"
SETTINGS_BODY=$(body_of "$RESP")
check_contains '"apiKeySet":true' "$SETTINGS_BODY" "apiKeySet после сохранения ключа"
if [ -n "$AI_AGENT_API_KEY" ]; then
  check_not_contains "$AI_AGENT_API_KEY" "$SETTINGS_BODY" "ответ настроек не раскрывает API-ключ"
fi

RESP=$(api GET "/portals/$PORTAL_ID/ai-assistant" "$USER_TOKEN" "")
check "$(status_of "$RESP")" "200" "GET настроек ассистента"
check_contains "$AI_AGENT_MODEL" "$(body_of "$RESP")" "модель в настройках"
check_not_contains '"apiKey":' "$(body_of "$RESP")" "в настройках нет поля apiKey"

step "Включение ассистента"
RESP=$(api POST "/portals/$PORTAL_ID/ai-assistant/enable" "$USER_TOKEN" "{}")
check "$(status_of "$RESP")" "200" "POST /enable"
check_contains '"enabled":true' "$(body_of "$RESP")" "ассистент включён"

# ── Анализ заявки ─────────────────────────────────────────────

step "Анализ заявки (реальный вызов модели)"
RESP=$(api POST "/portals/$PORTAL_ID/ai-assistant/analyze/tickets/$TICKET_ID" "$USER_TOKEN" "{}")
check "$(status_of "$RESP")" "200" "POST /analyze/tickets/{ticketId}"
ANALYSIS_BODY=$(body_of "$RESP")
ANALYSIS_ID=$(json_field "$ANALYSIS_BODY" "id")
require_value "$ANALYSIS_ID" "analysisId"
check_positive "$(json_len "$ANALYSIS_BODY" "analysisText")" "длина analysisText"
echo "  analysisText: $(json_field "$ANALYSIS_BODY" "analysisText" | head -c 160)"

RESP=$(api GET "/portals/$PORTAL_ID/ai-assistant/analyses?ticketId=$TICKET_ID" "$USER_TOKEN" "")
check "$(status_of "$RESP")" "200" "GET /analyses"
check_contains "\"id\":$ANALYSIS_ID" "$(body_of "$RESP")" "история анализов содержит созданный анализ"

# ── Черновик ответа ───────────────────────────────────────────

step "Черновик ответа: генерация, правка, отправка"
RESP=$(api POST "/portals/$PORTAL_ID/ai-assistant/tickets/$TICKET_ID/reply-drafts" "$USER_TOKEN" "{}")
check "$(status_of "$RESP")" "200" "POST /tickets/{ticketId}/reply-drafts"
DRAFT_BODY=$(body_of "$RESP")
DRAFT_ID=$(json_field "$DRAFT_BODY" "id")
require_value "$DRAFT_ID" "draftId"
check_contains '"status":"DRAFT"' "$DRAFT_BODY" "статус нового черновика"
check_positive "$(json_len "$DRAFT_BODY" "originalText")" "длина originalText"

RESP=$(api PATCH "/portals/$PORTAL_ID/ai-assistant/reply-drafts/$DRAFT_ID" "$USER_TOKEN" \
  '{"text":"Здравствуйте! Мы проверили журнал отправки: причина — ошибка авторизации на почтовом сервере. Исправление уже готовится."}')
check "$(status_of "$RESP")" "200" "PATCH черновика"
check_contains '"status":"EDITED"' "$(body_of "$RESP")" "статус после правки"

RESP=$(api POST "/portals/$PORTAL_ID/ai-assistant/reply-drafts/$DRAFT_ID/send" "$USER_TOKEN" "{}")
check "$(status_of "$RESP")" "200" "POST /reply-drafts/{draftId}/send"
check_contains '"status":"SENT"' "$(body_of "$RESP")" "статус после отправки"
SENT_MESSAGE_ID=$(json_field "$(body_of "$RESP")" "sentMessageId")
require_value "$SENT_MESSAGE_ID" "sentMessageId черновика"

RESP=$(api GET "/portals/$PORTAL_ID/tickets/$TICKET_ID/messages" "$USER_TOKEN" "")
check "$(status_of "$RESP")" "200" "GET сообщений заявки"
MESSAGES_BODY=$(body_of "$RESP")
check_contains '"senderType":"AI"' "$MESSAGES_BODY" "сообщение ИИ-ассистента в заявке"
check_contains '"id":'"$SENT_MESSAGE_ID" "$MESSAGES_BODY" "отправленное сообщение в ленте заявки"

# ── Чат портала и чат заявки ──────────────────────────────────

step "Чат портала"
RESP=$(api POST "/portals/$PORTAL_ID/ai-assistant/chat" "$USER_TOKEN" \
  '{"message":"Что проверить в первую очередь, если письма не доходят?"}')
check "$(status_of "$RESP")" "200" "POST /chat"
CHAT_BODY=$(body_of "$RESP")
check_positive "$(json_len "$CHAT_BODY" "answer")" "длина ответа ассистента"
echo "  answer: $(json_field "$CHAT_BODY" "answer" | head -c 160)"

RESP=$(api GET "/portals/$PORTAL_ID/ai-assistant/chat" "$USER_TOKEN" "")
check "$(status_of "$RESP")" "200" "GET /chat"
check_contains "Что проверить в первую очередь" "$(body_of "$RESP")" "история чата содержит вопрос"

step "Чат заявки"
RESP=$(api POST "/portals/$PORTAL_ID/ai-assistant/tickets/$TICKET_ID/chat" "$USER_TOKEN" \
  '{"message":"Какую причину ошибки предположить по описанию заявки?"}')
check "$(status_of "$RESP")" "200" "POST /tickets/{ticketId}/chat"
check_positive "$(json_len "$(body_of "$RESP")" "answer")" "длина ответа по заявке"

RESP=$(api GET "/portals/$PORTAL_ID/ai-assistant/tickets/$TICKET_ID/chat" "$USER_TOKEN" "")
check "$(status_of "$RESP")" "200" "GET /tickets/{ticketId}/chat"
check_contains "Какую причину ошибки предположить" "$(body_of "$RESP")" "история чата заявки содержит вопрос"

# ── Журналы и права ───────────────────────────────────────────

step "Журналы ассистента"
RESP=$(api GET "/portals/$PORTAL_ID/ai-assistant/activity-log?size=50" "$USER_TOKEN" "")
check "$(status_of "$RESP")" "200" "GET /activity-log"
LOG_BODY=$(body_of "$RESP")
check_contains '"operation":"ANALYSIS"' "$LOG_BODY" "журнал содержит операцию ANALYSIS"
check_contains '"operation":"REPLY_GENERATED"' "$LOG_BODY" "журнал содержит операцию REPLY_GENERATED"
check_contains '"operation":"CHAT"' "$LOG_BODY" "журнал содержит операцию CHAT"
check_contains '"status":"SUCCESS"' "$LOG_BODY" "журнал содержит успешные вызовы"

RESP=$(api GET "/portals/$PORTAL_ID/ai-assistant/settings-history?size=50" "$USER_TOKEN" "")
check "$(status_of "$RESP")" "200" "GET /settings-history"
HISTORY_BODY=$(body_of "$RESP")
check_contains '"fieldName":"model"' "$HISTORY_BODY" "история настроек содержит изменение модели"
if [ -n "$AI_AGENT_API_KEY" ]; then
  check_not_contains "$AI_AGENT_API_KEY" "$HISTORY_BODY" "история настроек не раскрывает API-ключ"
fi

step "Права: оператор может управлять настройками"
RESP=$(api GET "/portals/$PORTAL_ID/ai-assistant" "$OPER_TOKEN" "")
check "$(status_of "$RESP")" "200" "GET настроек ассистента оператором (ROLE_OPERATOR)"

# ── Итог ──────────────────────────────────────────────────────

echo
echo "════════════════════════════════════════════════"
echo "  Пройдено: $COUNT_PASS, провалено: $COUNT_FAIL"
echo "════════════════════════════════════════════════"
[ "$COUNT_FAIL" -eq 0 ]
