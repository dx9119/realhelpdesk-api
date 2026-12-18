#!/usr/bin/env bash
#
# Сборка env-файлов из Vault (make vault-render).
#
# infrastructure/.env.runtime — полная копия infrastructure/.env с секретами из
# Vault: только для Docker Compose и Keycloak-скриптов. Приложение его не читает.
# infrastructure/.env.vault — адрес Vault и токен приложения (policy rhd-app):
# этот файл подхватывает scripts/dev/load-env.sh при make run-local.
#
# Оба файла в .gitignore и создаются с правами 600. Значения не печатаются.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ENV_FILE="$ROOT_DIR/infrastructure/.env"
RUNTIME_FILE="$ROOT_DIR/infrastructure/.env.runtime"
VAULT_ENV_FILE="$ROOT_DIR/infrastructure/.env.vault"
BOOTSTRAP_FILE="$ROOT_DIR/infrastructure/.vault/bootstrap.env"
COMPOSE=(docker compose -f "$ROOT_DIR/infrastructure/docker-compose.vault.yaml" --profile vault)

[[ -f "$ENV_FILE" ]] || {
    echo "ОШИБКА: нет $ENV_FILE — выполните: make env" >&2
    exit 1
}
[[ -f "$BOOTSTRAP_FILE" ]] || {
    echo "ОШИБКА: нет $BOOTSTRAP_FILE — выполните: make vault-init" >&2
    exit 1
}

VAULT_RENDER_TOKEN=$(sed -n 's/^VAULT_RENDER_TOKEN=//p' "$BOOTSTRAP_FILE")
VAULT_APP_TOKEN=$(sed -n 's/^VAULT_APP_TOKEN=//p' "$BOOTSTRAP_FILE")
[[ -n "$VAULT_RENDER_TOKEN" && -n "$VAULT_APP_TOKEN" ]] || {
    echo "ОШИБКА: токены Vault не найдены в $BOOTSTRAP_FILE — выполните: make vault-init" >&2
    exit 1
}

# shellcheck source=../dev/dotenv.sh
source "$ROOT_DIR/scripts/dev/dotenv.sh"
load_dotenv_file "$ENV_FILE"

# docker exec вместо `docker compose exec`: последний зависает на не-TTY stdin.
VAULT_CONTAINER=$("${COMPOSE[@]}" ps -q vault 2>/dev/null || true)
[[ -n "$VAULT_CONTAINER" ]] || {
    echo "ОШИБКА: контейнер Vault не запущен — выполните: make vault-up" >&2
    exit 1
}

vault_get() {
    local token="$1" path="$2" key="$3" json
    json=$(docker exec -e VAULT_ADDR=http://127.0.0.1:8200 -e VAULT_TOKEN="$token" \
        "$VAULT_CONTAINER" vault kv get -format=json "secret/realhelpdesk/$path")
    printf '%s' "$json" | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["data"][sys.argv[1]])' "$key"
}

is_secret_key() {
    case "$1" in
        DB_PASSWORD | CAPTCHA_HMAC_SECRET | MAIL_PASSWORD | MINIO_ROOT_USER | MINIO_ROOT_PASSWORD | \
            METRICS_PASSWORD | AXELIX_JWT_SIGNING_KEY | KEYCLOAK_ADMIN_PASSWORD | KEYCLOAK_DB_PASSWORD)
            return 0
            ;;
    esac
    return 1
}

umask 077
mkdir -p "$(dirname "$RUNTIME_FILE")"

tmp_runtime="${RUNTIME_FILE}.tmp"
{
    while IFS= read -r line || [[ -n "$line" ]]; do
        case "$line" in
            '' | '#'*) printf '%s\n' "$line" ;;
            *)
                key="${line%%=*}"
                if is_secret_key "$key"; then
                    continue
                fi
                printf '%s\n' "$line"
                ;;
        esac
    done <"$ENV_FILE"

    printf '\n# --- Секреты из Vault (scripts/vault/render-env.sh) ---\n'
    printf 'DB_PASSWORD=%s\n' "$(vault_get "$VAULT_RENDER_TOKEN" db DB_PASSWORD)"
    printf 'CAPTCHA_HMAC_SECRET=%s\n' "$(vault_get "$VAULT_RENDER_TOKEN" captcha CAPTCHA_HMAC_SECRET)"
    printf 'MAIL_PASSWORD=%s\n' "$(vault_get "$VAULT_RENDER_TOKEN" mail MAIL_PASSWORD)"
    printf 'MINIO_ROOT_USER=%s\n' "$(vault_get "$VAULT_RENDER_TOKEN" minio MINIO_ROOT_USER)"
    printf 'MINIO_ROOT_PASSWORD=%s\n' "$(vault_get "$VAULT_RENDER_TOKEN" minio MINIO_ROOT_PASSWORD)"
    printf 'METRICS_PASSWORD=%s\n' "$(vault_get "$VAULT_RENDER_TOKEN" metrics METRICS_PASSWORD)"
    printf 'AXELIX_JWT_SIGNING_KEY=%s\n' "$(vault_get "$VAULT_RENDER_TOKEN" axelix AXELIX_JWT_SIGNING_KEY)"
    printf 'KEYCLOAK_ADMIN_PASSWORD=%s\n' "$(vault_get "$VAULT_RENDER_TOKEN" keycloak KEYCLOAK_ADMIN_PASSWORD)"
    printf 'KEYCLOAK_DB_PASSWORD=%s\n' "$(vault_get "$VAULT_RENDER_TOKEN" keycloak-db KEYCLOAK_DB_PASSWORD)"
    printf 'KC_DEV_USER_PASSWORD=%s\n' "$(vault_get "$VAULT_RENDER_TOKEN" keycloak-users KC_DEV_USER_PASSWORD)"
    printf 'KC_DEV_OPERATOR_PASSWORD=%s\n' "$(vault_get "$VAULT_RENDER_TOKEN" keycloak-users KC_DEV_OPERATOR_PASSWORD)"
} >"$tmp_runtime"
chmod 600 "$tmp_runtime"
mv "$tmp_runtime" "$RUNTIME_FILE"

tmp_vault="${VAULT_ENV_FILE}.tmp"
cat >"$tmp_vault" <<EOF
# Сгенерировано scripts/vault/render-env.sh. Не коммитить.
VAULT_ENABLED=true
VAULT_ADDR=http://127.0.0.1:${VAULT_PORT:-8200}
VAULT_AUTHENTICATION=TOKEN
VAULT_KV_BACKEND=secret
VAULT_FAIL_FAST=true
VAULT_TOKEN=${VAULT_APP_TOKEN}
EOF
chmod 600 "$tmp_vault"
mv "$tmp_vault" "$VAULT_ENV_FILE"

echo "Готово: infrastructure/.env.runtime (compose) и infrastructure/.env.vault (приложение)"
