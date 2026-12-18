#!/usr/bin/env bash
#
# Креды тестовых пользователей для e2e-сценариев Keycloak-контура.
#
# Пароли живут в Vault (secret/realhelpdesk/keycloak-users), vault-render
# кладёт их в infrastructure/.env.runtime, kc-sync-users.sh заводит в realm.
# Явные USER_PASS/OPER_PASS из окружения остаются приоритетными — так сценарии
# остаются запускаемыми на произвольном стенде.
#
# Использование: source "$(dirname "$0")/e2e-credentials.sh"

E2E_ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

# shellcheck source=dev/dotenv.sh
source "$E2E_ROOT_DIR/scripts/dev/dotenv.sh"
load_dotenv_if_exists "$E2E_ROOT_DIR/infrastructure/.env"
load_dotenv_if_exists "$E2E_ROOT_DIR/infrastructure/.env.runtime"

USER_EMAIL="${USER_EMAIL:-${KC_DEV_USER_USERNAME:-user@example.com}}"
OPER_EMAIL="${OPER_EMAIL:-${KC_DEV_OPERATOR_USERNAME:-operator@example.com}}"
USER_PASS="${USER_PASS:-${KC_DEV_USER_PASSWORD:-}}"
OPER_PASS="${OPER_PASS:-${KC_DEV_OPERATOR_PASSWORD:-}}"

if [[ -z "$USER_PASS" || -z "$OPER_PASS" ]]; then
    printf 'ОШИБКА: пароли тестовых пользователей не найдены в %s ' \
        "$E2E_ROOT_DIR/infrastructure/.env.runtime" >&2
    printf '(KC_DEV_USER_PASSWORD/KC_DEV_OPERATOR_PASSWORD) — выполните: make vault-render\n' >&2
    printf 'или передайте USER_PASS/OPER_PASS явно.\n' >&2
    exit 1
fi
