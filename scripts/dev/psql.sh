#!/usr/bin/env bash
# psql к postgres из compose-стека: scripts/dev/psql.sh "<sql>".
#
# Обёртка нужна из-за docker compose exec: на не-TTY stdin он отдаёт результат, но
# не завершается (Docker 29) и вешает e2e-скрипты. Контейнер ищется по ID через
# compose ps, запрос идёт через docker exec.
set -euo pipefail
cd "$(dirname "$0")/../.."

# --env-file как в Makefile: compose интерполирует обязательные секреты
# (AXELIX_JWT_SIGNING_KEY), которых нет в .env, — они лежат в .env.runtime.
COMPOSE_ENV=()
[[ -f infrastructure/.env.runtime ]] && COMPOSE_ENV=(--env-file infrastructure/.env.runtime)
cid=$(docker compose "${COMPOSE_ENV[@]}" -f infrastructure/docker-compose.yaml --profile infra ps -q postgres)
[[ -n "$cid" ]] || {
  echo "ОШИБКА: контейнер postgres не запущен — выполните make dev-run" >&2
  exit 1
}

exec docker exec "$cid" psql -U user -d desk -tA -c "$1"
