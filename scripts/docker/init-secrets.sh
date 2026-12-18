#!/usr/bin/env bash
#
# Создание infrastructure/.env из шаблона (make env).
#
# Секреты здесь НЕ генерируются: их источник — Vault. make dev-run вызывает
# vault-seed, который переносит значения из существующего .env (миграция) или
# генерирует новые и сохраняет в Vault, а vault-render собирает .env.runtime
# для compose и .env.vault для приложения.
#
# Если .env уже существует, файл не меняется: только предупреждение о ключах,
# которых нет в шаблоне. Значения секретов в старом .env будут перенесены в
# Vault при первом vault-seed и после этого могут быть удалены.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
EXAMPLE="$ROOT_DIR/infrastructure/.env.dev.example"
ENV_FILE="$ROOT_DIR/infrastructure/.env"

log() { printf '%s\n' "$*"; }
warn() { printf 'ПРЕДУПРЕЖДЕНИЕ: %s\n' "$*" >&2; }

[[ -f "$EXAMPLE" ]] || {
    echo "Не найден шаблон: $EXAMPLE" >&2
    exit 1
}

mkdir -p "$(dirname "$ENV_FILE")"

if [[ ! -f "$ENV_FILE" ]]; then
    cp "$EXAMPLE" "$ENV_FILE"
    log "Создан infrastructure/.env из шаблона"
else
    log "infrastructure/.env уже существует — не изменяется"
fi

# --- Предупреждение о расхождении ключей (без записи) ---
missing=()
while IFS= read -r line || [[ -n "$line" ]]; do
    [[ "$line" =~ ^[[:space:]]*# ]] && continue
    [[ "$line" =~ ^([A-Za-z_][A-Za-z0-9_]*)= ]] || continue
    key="${BASH_REMATCH[1]}"
    grep -q "^${key}=" "$ENV_FILE" || missing+=("$key")
done <"$EXAMPLE"

if ((${#missing[@]} > 0)); then
    warn "в infrastructure/.env нет ключей из шаблона: ${missing[*]}"
    warn "допишите их вручную, если они нужны текущему контуру (шаблон — $EXAMPLE)"
fi

log "Секреты: make dev-run → vault-seed (Vault) → vault-render (.env.runtime/.env.vault)"
