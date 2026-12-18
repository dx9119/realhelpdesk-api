#!/usr/bin/env bash
# Построчная загрузка KEY=VALUE из .env-файлов без исполнения shell-кода.
#
# Значения с compose-синтаксисом ${VAR:-default} раскрываются как default:
# infrastructure/.env содержит DB_URL=${DB_URL:-jdbc:...}, а не готовое значение.
# Используется load-env.sh, e2e-скриптами и vault-скриптами.

load_dotenv_file() {
    local file="$1" line key value
    [[ -f "$file" ]] || return 1
    while IFS= read -r line || [[ -n "$line" ]]; do
        case "$line" in
            '' | '#'*) continue ;;
        esac
        [[ "$line" =~ ^([A-Za-z_][A-Za-z0-9_]*)=(.*)$ ]] || continue
        key="${BASH_REMATCH[1]}"
        value="${BASH_REMATCH[2]}"
        if [[ "$value" == *'${'*':-'*'}' ]]; then
            value="${value#*:-}"
            value="${value%\}}"
        fi
        export "$key=$value"
    done <"$file"
}

load_dotenv_if_exists() {
    load_dotenv_file "$1" || true
}
