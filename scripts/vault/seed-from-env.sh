#!/usr/bin/env bash
#
# Перенос секретов в Vault (make vault-seed).
#
# Источник значений — infrastructure/.env (миграция существующего стенда) и
# дефолты для пустых ключей. Заполненные пути Vault не перезаписываются:
# повторный make dev-run не меняет пароль PostgreSQL/Keycloak под уже
# инициализированными томами. Для осознанной перезаписи:
#   VAULT_SEED_FORCE=true make vault-seed
#
# Секреты в .env после миграции можно удалить: приложение и compose читают
# Vault/render-файлы, а не .env.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
BOOTSTRAP_FILE="$ROOT_DIR/infrastructure/.vault/bootstrap.env"
COMPOSE=(docker compose -f "$ROOT_DIR/infrastructure/docker-compose.vault.yaml" --profile vault)

# .env — источник миграции; секретов может уже не быть.
# shellcheck source=../dev/dotenv.sh
source "$ROOT_DIR/scripts/dev/dotenv.sh"
load_dotenv_file "$ROOT_DIR/infrastructure/.env"

[[ -f "$BOOTSTRAP_FILE" ]] || {
    echo "ОШИБКА: нет $BOOTSTRAP_FILE — выполните: make vault-init" >&2
    exit 1
}
VAULT_ROOT_TOKEN=$(sed -n 's/^VAULT_ROOT_TOKEN=//p' "$BOOTSTRAP_FILE")
[[ -n "$VAULT_ROOT_TOKEN" ]] || {
    echo "ОШИБКА: VAULT_ROOT_TOKEN не найден в $BOOTSTRAP_FILE" >&2
    exit 1
}

# docker exec вместо `docker compose exec`: последний зависает на не-TTY stdin.
VAULT_CONTAINER=$("${COMPOSE[@]}" ps -q vault 2>/dev/null || true)
[[ -n "$VAULT_CONTAINER" ]] || {
    echo "ОШИБКА: контейнер Vault не запущен — выполните: make vault-up" >&2
    exit 1
}

vault_cli_auth() {
    docker exec -e VAULT_ADDR=http://127.0.0.1:8200 -e VAULT_TOKEN="$VAULT_ROOT_TOKEN" \
        "$VAULT_CONTAINER" vault "$@"
}

value_for_key() {
    local key="$1"
    local current="${!key:-}"
    if [[ -n "$current" ]]; then
        printf '%s' "$current"
        return 0
    fi
    case "$key" in
        MAIL_PASSWORD) printf '%s' '' ;;
        MINIO_ROOT_USER) printf '%s' 'minioadmin' ;;
        KC_DEV_USER_PASSWORD) printf '%s' 'user-pass' ;;
        KC_DEV_OPERATOR_PASSWORD) printf '%s' 'operator-pass' ;;
        *) openssl rand -hex 32 ;;
    esac
}

seed_path() {
    local path="$1"
    shift
    local full="secret/realhelpdesk/$path"
    if [[ "${VAULT_SEED_FORCE:-false}" != "true" ]] && vault_cli_auth kv get "$full" >/dev/null 2>&1; then
        printf '  %-14s уже заполнен — пропуск\n' "$path"
        return 0
    fi
    local args=() key
    for key in "$@"; do
        args+=("${key}=$(value_for_key "$key")")
    done
    vault_cli_auth kv put "$full" "${args[@]}" >/dev/null
    printf '  %-14s записан\n' "$path"
}

echo "Заполнение Vault (значения не печатаются)"
seed_path db DB_PASSWORD
seed_path captcha CAPTCHA_HMAC_SECRET
seed_path mail MAIL_PASSWORD
seed_path minio MINIO_ROOT_USER MINIO_ROOT_PASSWORD
seed_path metrics METRICS_PASSWORD
seed_path axelix AXELIX_JWT_SIGNING_KEY
seed_path keycloak KEYCLOAK_ADMIN_PASSWORD
seed_path keycloak-db KEYCLOAK_DB_PASSWORD
seed_path keycloak-users KC_DEV_USER_PASSWORD KC_DEV_OPERATOR_PASSWORD
