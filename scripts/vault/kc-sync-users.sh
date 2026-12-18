#!/usr/bin/env bash
#
# Синхронизация паролей тестовых пользователей Keycloak с Vault
# (make vault-kc-sync; автоматически после make dev-run).
#
# Realm больше не хранит пароли в realhelpdesk-realm.json: при импорте
# пользователи создаются без credentials, а пароли приходят из
# secret/realhelpdesk/keycloak-users через infrastructure/.env.runtime.
# Скрипт идемпотентен: сбрасывает пароль существующим пользователям.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT_DIR"

# shellcheck source=../dev/dotenv.sh
source scripts/dev/dotenv.sh
load_dotenv_file infrastructure/.env
load_dotenv_file infrastructure/.env.runtime

KEYCLOAK_URL="${KEYCLOAK_URL:-http://localhost:${KEYCLOAK_PORT:-8180}}"
REALM="${REALM:-realhelpdesk}"
ADMIN_USER="${KEYCLOAK_ADMIN:-admin}"
ADMIN_PASS="${KEYCLOAK_ADMIN_PASSWORD:-}"

[[ -n "$ADMIN_PASS" ]] || {
    echo "ОШИБКА: KEYCLOAK_ADMIN_PASSWORD не задан (infrastructure/.env.runtime) — выполните make vault-render" >&2
    exit 1
}

fail() { printf 'ОШИБКА: %s\n' "$*" >&2; exit 1; }

wait_for_keycloak() {
    local code
    for _ in $(seq 1 120); do
        code=$(curl -s -o /dev/null -w '%{http_code}' \
            "$KEYCLOAK_URL/realms/$REALM/.well-known/openid-configuration" || true)
        [[ "$code" == "200" ]] && return 0
        sleep 1
    done
    fail "Keycloak/realm $REALM не готов за 120 секунд"
}

admin_token() {
    curl -s -X POST "$KEYCLOAK_URL/realms/master/protocol/openid-connect/token" \
        -H 'Content-Type: application/x-www-form-urlencoded' \
        --data-urlencode 'grant_type=password' \
        --data-urlencode 'client_id=admin-cli' \
        --data-urlencode "username=$ADMIN_USER" \
        --data-urlencode "password=$ADMIN_PASS" |
        python3 -c 'import json,sys; print(json.load(sys.stdin).get("access_token",""))'
}

user_id() {
    local token="$1" username="$2"
    curl -s -H "Authorization: Bearer $token" --get \
        --data-urlencode "username=$username" --data-urlencode 'exact=true' \
        "$KEYCLOAK_URL/admin/realms/$REALM/users" |
        python3 -c 'import json,sys; users=json.load(sys.stdin); print(users[0]["id"] if users else "")'
}

reset_password() {
    local token="$1" id="$2" password="$3"
    curl -s -o /dev/null -w '%{http_code}' -X PUT \
        -H "Authorization: Bearer $token" -H 'Content-Type: application/json' \
        --data "$(python3 - "$password" <<'PY'
import json, sys
print(json.dumps({"type": "password", "value": sys.argv[1], "temporary": False}))
PY
)" \
        "$KEYCLOAK_URL/admin/realms/$REALM/users/$id/reset-password"
}

wait_for_keycloak
TOKEN=$(admin_token)
[[ -n "$TOKEN" ]] || fail "admin-токен Keycloak не получен — проверьте KEYCLOAK_ADMIN/KEYCLOAK_ADMIN_PASSWORD"

sync_user() {
    local username="$1" password="$2" id code
    [[ -n "$password" ]] || fail "пустой пароль для $username в Vault (keycloak-users)"
    id=$(user_id "$TOKEN" "$username")
    [[ -n "$id" ]] || fail "пользователь $username не найден в realm $REALM — переимпортируйте realm"
    code=$(reset_password "$TOKEN" "$id" "$password")
    [[ "$code" == "204" ]] || fail "reset-password $username -> HTTP $code"
    printf '  %s — пароль синхронизирован\n' "$username"
}

echo "Синхронизация паролей Keycloak из Vault"
sync_user "${KC_DEV_USER_USERNAME:-user@example.com}" "${KC_DEV_USER_PASSWORD:-}"
sync_user "${KC_DEV_OPERATOR_USERNAME:-operator@example.com}" "${KC_DEV_OPERATOR_PASSWORD:-}"
