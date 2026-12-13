#!/usr/bin/env bash
#
# Инициализация и распечатывание локального Vault (make vault-init).
#
# Что делает:
#   1. ждёт HTTP API Vault на loopback;
#   2. при первом запуске выполняет operator init (1 ключ, порог 1) и сохраняет
#      unseal-ключ и root-токен в infrastructure/.vault/bootstrap.env (chmod 600);
#   3. после рестарта контейнера распечатывает Vault тем же ключом;
#   4. монтирует KV v2 в secret/, применяет политики rhd-app/rhd-renderer;
#   5. создаёт (или переиспользует) токены приложения и renderer'а.
#
# bootstrap.env — единственный источник unseal/root-токена. Потеря файла при
# живом томе Vault означает потерю доступа: стек придётся пересоздать вместе
# с томом vault_data.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
BOOTSTRAP_FILE="$ROOT_DIR/infrastructure/.vault/bootstrap.env"
POLICY_DIR="$ROOT_DIR/infrastructure/vault/policies"
VAULT_INTERNAL_ADDR="http://127.0.0.1:8200"
COMPOSE=(docker compose -f "$ROOT_DIR/infrastructure/docker-compose.vault.yaml" --profile vault)

# .env нужен только для VAULT_PORT (loopback-порт на хосте), секреты не читаем.
# shellcheck source=../dev/dotenv.sh
source "$ROOT_DIR/scripts/dev/dotenv.sh"
load_dotenv_file "$ROOT_DIR/infrastructure/.env"
VAULT_HOST_ADDR="http://127.0.0.1:${VAULT_PORT:-8200}"

log() { printf '%s\n' "$*"; }
fail() { printf 'ОШИБКА: %s\n' "$*" >&2; exit 1; }

vault_cli() {
    docker exec -e VAULT_ADDR="$VAULT_INTERNAL_ADDR" "$VAULT_CONTAINER" vault "$@"
}

vault_cli_auth() {
    local token="$1"
    shift
    docker exec -e VAULT_ADDR="$VAULT_INTERNAL_ADDR" -e VAULT_TOKEN="$token" "$VAULT_CONTAINER" vault "$@"
}

json_value() {
    python3 -c 'import json,sys; print(json.load(sys.stdin)[sys.argv[1]])' "$1"
}

json_nested() {
    python3 -c 'import json,sys; print(json.load(sys.stdin)[sys.argv[1]][sys.argv[2]])' "$1" "$2"
}

wait_for_api() {
    local code
    for _ in $(seq 1 60); do
        code=$(curl -s -o /dev/null -w '%{http_code}' "$VAULT_HOST_ADDR/v1/sys/health" || true)
        case "$code" in
            200 | 429 | 472 | 473 | 501 | 503) return 0 ;;
        esac
        sleep 1
    done
    "${COMPOSE[@]}" logs --no-color vault >&2 || true
    fail "Vault не ответил на $VAULT_HOST_ADDR за 60 секунд"
}

read_bootstrap() {
    [[ -f "$BOOTSTRAP_FILE" ]] || return 1
    local line key value
    while IFS= read -r line || [[ -n "$line" ]]; do
        case "$line" in
            '' | '#'*) continue ;;
        esac
        [[ "$line" =~ ^([A-Za-z_][A-Za-z0-9_]*)=(.*)$ ]] || continue
        key="${BASH_REMATCH[1]}"
        value="${BASH_REMATCH[2]}"
        printf -v "$key" '%s' "$value"
    done <"$BOOTSTRAP_FILE"
}

write_bootstrap() {
    umask 077
    mkdir -p "$(dirname "$BOOTSTRAP_FILE")"
    cat >"$BOOTSTRAP_FILE" <<EOF
# Сгенерировано scripts/vault/vault-init.sh. Не коммитить.
# Потеря unseal-ключа при живом томе vault_data делает Vault нераспечатываемым.
VAULT_UNSEAL_KEY=${VAULT_UNSEAL_KEY}
VAULT_ROOT_TOKEN=${VAULT_ROOT_TOKEN}
VAULT_APP_TOKEN=${VAULT_APP_TOKEN}
VAULT_RENDER_TOKEN=${VAULT_RENDER_TOKEN}
EOF
    chmod 600 "$BOOTSTRAP_FILE"
}

ensure_token() {
    local policy="$1" current="$2"
    if [[ -n "$current" ]] && vault_cli_auth "$current" token lookup >/dev/null 2>&1; then
        printf '%s' "$current"
        return 0
    fi
    vault_cli_auth "$VAULT_ROOT_TOKEN" token create \
        -policy="$policy" -orphan -ttl="${VAULT_TOKEN_TTL:-720h}" -field=token
}

wait_for_api

# Команды идут docker exec по ID контейнера: `docker compose exec` в локальном
# стенде зависает на не-TTY stdin.
VAULT_CONTAINER=$("${COMPOSE[@]}" ps -q vault 2>/dev/null || true)
[[ -n "$VAULT_CONTAINER" ]] || fail "Контейнер Vault не запущен — выполните: make vault-up"

status_json=$(vault_cli status -format=json 2>/dev/null || true)
[[ -n "$status_json" ]] || fail "Vault не отдал status JSON (контейнер запущен?)"
initialized=$(printf '%s' "$status_json" | json_value initialized)
sealed=$(printf '%s' "$status_json" | json_value sealed)

VAULT_UNSEAL_KEY=""
VAULT_ROOT_TOKEN=""
VAULT_APP_TOKEN=""
VAULT_RENDER_TOKEN=""

if [[ "$initialized" != "True" && "$initialized" != "true" ]]; then
    log "Vault не инициализирован — создаю unseal-ключ и root-токен"
    init_json=$(vault_cli operator init -key-shares=1 -key-threshold=1 -format=json)
    VAULT_UNSEAL_KEY=$(printf '%s' "$init_json" | python3 -c 'import json,sys; print(json.load(sys.stdin)["unseal_keys_b64"][0])')
    VAULT_ROOT_TOKEN=$(printf '%s' "$init_json" | json_value root_token)
    sealed=true
else
    read_bootstrap || fail "Vault инициализирован, но $BOOTSTRAP_FILE отсутствует. Восстановите файл или пересоздайте том vault_data"
fi

if [[ "$sealed" == "True" || "$sealed" == "true" ]]; then
    [[ -n "$VAULT_UNSEAL_KEY" ]] || fail "Vault sealed, а unseal-ключ не найден в $BOOTSTRAP_FILE"
    log "Vault sealed — распечатываю"
    vault_cli operator unseal "$VAULT_UNSEAL_KEY" >/dev/null
fi

if ! vault_cli_auth "$VAULT_ROOT_TOKEN" secrets list -format=json | grep -q '"secret/"'; then
    log "Монтирую KV v2 в secret/"
    vault_cli_auth "$VAULT_ROOT_TOKEN" secrets enable -path=secret -version=2 kv >/dev/null
fi

for policy in rhd-app rhd-renderer; do
    [[ -f "$POLICY_DIR/$policy.hcl" ]] || fail "Нет политики $POLICY_DIR/$policy.hcl"
    vault_cli_auth "$VAULT_ROOT_TOKEN" policy write "$policy" "/vault/policies/$policy.hcl" >/dev/null
    log "Политика применена: $policy"
done

VAULT_APP_TOKEN=$(ensure_token rhd-app "$VAULT_APP_TOKEN")
VAULT_RENDER_TOKEN=$(ensure_token rhd-renderer "$VAULT_RENDER_TOKEN")
write_bootstrap

log "Vault готов: $VAULT_HOST_ADDR/ui"
