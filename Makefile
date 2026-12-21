# RealHelpDesk — быстрые команды разработки.
# Запуск: make help
#
# Проект запускается только локально: приложение живёт на хосте
# (make run-local / запуск из IDE), в Docker поднимается лишь инфраструктура
# и наблюдаемость.

MVN ?= ./mvnw
E2E_DIR ?= scripts

# Compose-файлы: base — ядро (postgres, minio, локальные инструменты),
# obs — наблюдаемость (mimir, tempo, otel-collector, alloy),
# load — k6. Цепочки подключают docker-compose.override.yaml: он публикует
# порты БД/MinIO на loopback хоста (для IDEA/psql/MinIO-консоли/приложения).
# Секреты compose берёт из infrastructure/.env.runtime (собирает vault-render из
# Vault). Пока файла нет, работает обычный infrastructure/.env — так остаются
# доступны цели без Vault (например, первый make env или отладочный compose config).
COMPOSE_ENV = $(if $(wildcard infrastructure/.env.runtime),--env-file infrastructure/.env.runtime,)
COMPOSE ?= docker compose $(COMPOSE_ENV) -f infrastructure/docker-compose.yaml -f infrastructure/docker-compose.override.yaml
# Цепочка с наблюдаемостью: dev-run/dev-down поднимают и гасят monitoring-сервисы
# (mimir/tempo/otel-collector/alloy), они объявлены только в obs-файле.
COMPOSE_OBS ?= docker compose $(COMPOSE_ENV) -f infrastructure/docker-compose.yaml -f infrastructure/docker-compose.obs.yaml -f infrastructure/docker-compose.override.yaml
COMPOSE_LOAD ?= docker compose $(COMPOSE_ENV) -f infrastructure/docker-compose.yaml -f infrastructure/docker-compose.load.yaml -f infrastructure/docker-compose.override.yaml
# Vault поднимается отдельным файлом: основной compose требует секреты, которых
# до vault-render ещё нет. Профиль vault, проект и сеть общие с остальным стеком.
COMPOSE_VAULT ?= docker compose -f infrastructure/docker-compose.vault.yaml
PROFILES_DEPS ?= --profile infra --profile local-tools
PROFILES_OBS ?= $(PROFILES_DEPS) --profile monitoring
PROFILES_LOAD ?= $(PROFILES_DEPS) --profile load

# Параметры образа: GIT_SHA попадает в LABEL org.opencontainers.image.revision,
# поэтому берётся из HEAD, а не оставляется unknown.
IMAGE_NAME ?= realhelpdesk
IMAGE_TAG ?= latest
GIT_SHA := $(shell git rev-parse --short HEAD 2>/dev/null || echo unknown)

.DEFAULT_GOAL := help

.PHONY: help build image clean test verify run-local \
        dev-run dev-down dev-down--del-volumes \
        axelix-up axelix-down axelix-logs \
        vault-up vault-init vault-seed vault-render vault-kc-sync vault-down \
        env dev-openapi dev-openapi-types \
        check-ci-all check-code-style check-secrets check-maven \
        load-smoke load-full .load-up \
        e2e-reset-limits \
        e2e-ratelimit \
        e2e-keycloak-auth e2e-portal-access-kc e2e-notifications-kc e2e-knowledgebase-kc \
        e2e-ai-assistant-kc \
        e2e-keycloak e2e-all \
        require-app

help: ## Показать список команд
	@grep -hE '^[a-zA-Z0-9_.-]+:.*?## .*$$' $(MAKEFILE_LIST) | sort | awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-24s\033[0m %s\n", $$1, $$2}'

## --- Приложение на хосте ---

# Профили запуска — dev,host: scripts/dev/run-local.sh загружает .env и принудительно
# выставляет SPRING_PROFILES_ACTIVE=dev,host (host — loopback-адреса инфры).
# Инфраструктуру поднимает make dev-run (spring-boot-docker-compose выключен профилем dev).
run-local: env ## Приложение на хосте (профили dev,host); токены выпускает Keycloak
	bash scripts/dev/run-local.sh

## --- Сборка и тесты (Maven, на хосте) ---

build: ## Собрать jar с юнит-тестами (package; интеграционные *IT не входят)
	$(MVN) -DskipITs package

# Только сборка образа: приложение в Docker не поднимается (см. шапку файла).
# BuildKit-кэш ~/.m2 из Dockerfile требует DOCKER_BUILDKIT=1 — в Docker 29 включён по умолчанию.
image: ## Собрать контейнерный образ (IMAGE_NAME/IMAGE_TAG, без запуска и пуша)
	docker build --build-arg GIT_SHA=$(GIT_SHA) -t $(IMAGE_NAME):$(IMAGE_TAG) .

clean: ## Очистить target/
	$(MVN) clean

test: ## Юнит-тесты (surefire)
	$(MVN) test

verify: ## Тесты + интеграционные *IT (failsafe)
	$(MVN) verify

check-code-style: ## Проверки стиля (spotless:check + checkstyle)
	$(MVN) spotless:check checkstyle:check

## --- Инфраструктура (Docker, без приложения) ---

env: ## Создать infrastructure/.env (секреты генерирует vault-seed при make dev-run)
	bash scripts/docker/init-secrets.sh

dev-run: env vault-render ## Dev-среда: Vault + инфраструктура + наблюдаемость в фоне (БД, MinIO, smtp4dev, Keycloak, Axelix, Mimir/Tempo/OTel)
	$(COMPOSE_OBS) $(PROFILES_OBS) up -d --wait
	bash scripts/vault/kc-sync-users.sh

# COMPOSE_OBS, а не COMPOSE: dev-run поднимает monitoring, а down останавливает
# только сервисы из переданной цепочки -f — без obs-файла контейнеры
# наблюдаемости остались бы висеть (тома obs_* — тоже). Vault гасится первым:
# его отдельный compose down не должен трогать общую сеть backend занятого стека.
dev-down: ## Остановить dev-контур (Vault + инфраструктура + наблюдаемость)
	-$(COMPOSE_VAULT) --profile vault stop vault
	$(COMPOSE_OBS) $(PROFILES_OBS) down --remove-orphans

dev-down--del-volumes: ## Остановить dev-контур и удалить тома (данные БД/MinIO, метрики/трейсы/логи, Axelix, Vault)
	$(COMPOSE_OBS) $(PROFILES_OBS) down -v --remove-orphans
	-$(COMPOSE_VAULT) --profile vault down -v --remove-orphans

## --- Vault (секреты локального стенда) ---

vault-up: env ## Поднять Vault (http://127.0.0.1:8200/ui); профиль vault
	$(COMPOSE_VAULT) --profile vault up -d

vault-init: vault-up ## Инициализировать/распечатать Vault, применить политики и токены
	bash scripts/vault/vault-init.sh

vault-seed: vault-init ## Перенести секреты из infrastructure/.env в Vault (пути не перезаписываются)
	bash scripts/vault/seed-from-env.sh

vault-render: vault-seed ## Собрать infrastructure/.env.runtime (compose) и .env.vault (приложение)
	bash scripts/vault/render-env.sh

vault-kc-sync: vault-render ## Синхронизировать пароли тестовых пользователей Keycloak с Vault
	bash scripts/vault/kc-sync-users.sh

vault-down: ## Остановить только Vault (том vault_data сохраняется)
	$(COMPOSE_VAULT) --profile vault stop vault

## --- Axelix Master (UI мониторинга, профиль local-tools) ---
# Master входит в dev-контур (make dev-run); отдельные цели — когда нужен
# только он. Приложение на хосте регистрируется в Master само
# (application-dev.properties: self-registration на 8081).

axelix-up: ## Поднять только Axelix Master (UI http://localhost:2935, admin/admin)
	$(COMPOSE) --profile local-tools up -d --wait axelix

axelix-down: ## Остановить Axelix Master (том axelix_data сохраняется)
	$(COMPOSE) --profile local-tools stop axelix

axelix-logs: ## Логи Axelix Master
	$(COMPOSE) --profile local-tools logs -f axelix

## --- Проверки перед коммитом (те же, что job'ы в .github/workflows/ci.yml) ---

# Job CI / Статические проверки (gitleaks)
check-secrets: ## gitleaks: секреты в дереве и истории коммитов (как в CI)
	docker run --rm -v "$(CURDIR):/repo" zricethezav/gitleaks:v8.21.2 detect --source /repo --redact

# Job CI / Maven (checkstyle, spotless, verify) — одной командой, как в CI
check-maven: ## Maven-проверки CI: spotless:check, checkstyle:check, verify
	$(MVN) -B spotless:check checkstyle:check verify

# Оба job'а CI: gitleaks + Maven (стиль, юнит- и интеграционные тесты)
check-ci-all: check-secrets check-maven ## Все CI-проверки локально: gitleaks + spotless/checkstyle/verify

## --- OpenAPI (нужно запущенное приложение; порт берётся из SERVER_PORT в infrastructure/.env) ---

# Порт приложения не захардкожен: SERVER_PORT переопределяется в .env и в compose.
APP_PORT ?= $(shell grep -m1 '^SERVER_PORT=' infrastructure/.env 2>/dev/null | cut -d= -f2 | tr -d '\r')
APP_URL ?= http://localhost:$(if $(APP_PORT),$(APP_PORT),8080)

# Спека пишется во временный файл и проверяется по маркеру "openapi": чужое приложение на
# порту или редирект на логин отдают пустое тело с кодом 0, и curl затёр бы openapi.json пустышкой.
dev-openapi: ## Забрать OpenAPI-спеку с запущенного приложения в openapi.json
	@curl -fsS "$(APP_URL)/v3/api-docs" -o openapi.json.tmp \
	  && grep -q '"openapi"' openapi.json.tmp \
	  && mv openapi.json.tmp openapi.json \
	  && echo "openapi.json обновлён ($(APP_URL))" \
	  || { rm -f openapi.json.tmp; echo "Спека не получена: $(APP_URL) не отдаёт OpenAPI." >&2; \
	       echo "Запустите приложение (make run-local) или укажите порт: make dev-openapi APP_PORT=18080" >&2; exit 1; }

dev-openapi-types: dev-openapi ## Сгенерировать TypeScript-типы из спеки (нужен npx)
	npx --yes openapi-typescript openapi.json -o web/src/api/schema.d.ts

## --- Нагрузочное тестирование (k6, scripts/load/) ---
# Приложение — на хосте; в контейнерах поднимаются инфраструктура и k6 (make load-full),
# k6 смотрит на хост через host.docker.internal. Пул сидируется через Keycloak Admin API.
# Приложение нужно запустить с TRUST_PROXY_HEADERS=true (TRUST_PROXY_HEADERS=true make run-local):
# доверие X-Forwarded-For даёт каждой VU свой bucket рейт-лимита.

# Служебная (не в help): k6-стек без app — профиль load + инфраструктура.
.load-up: env
	$(COMPOSE_LOAD) $(PROFILES_LOAD) up -d --no-build

load-full: .load-up ## Нагрузочный user journey: TARGET_VUS=10 DURATION=5m POOL_SIZE=8 (env)
	bash scripts/load/run.sh

load-smoke: .load-up ## Короткий smoke-прогон user journey (2 VU, 1 минута)
	TARGET_VUS=2 DURATION=1m bash scripts/load/run.sh

## --- E2E (нужно запущенное приложение на localhost:8080) ---
# Контур аутентификации один: токены выпускает Keycloak (direct access grant),
# приложение проверяет их как OAuth2 Resource Server. Локального
# /api/v1/auth/* в приложении нет.
#
# Перед сценариями сбрасываются in-memory бакеты рейт-лимитов
# (POST /api/v1/dev/ratelimit-reset, @Profile("dev")) — без перезапуска app.

e2e-reset-limits: ## Сбросить rate-limit бакеты (dev-эндпоинт; приложение запущено)
	@code=$$(curl -s -o /dev/null -w '%{http_code}' -X POST \
	  -H 'X-Requested-With: XMLHttpRequest' \
	  http://localhost:8080/api/v1/dev/ratelimit-reset); \
	if [ "$$code" = "204" ] || [ "$$code" = "200" ]; then \
	  echo "rate-limit бакеты сброшены"; \
	else \
	  echo "предупреждение: сброс лимитов не прошёл (HTTP $$code) — приложение запущено? профиль dev?"; \
	fi

## --- Проверка доступности перед e2e ---
# e2e-цели не управляют приложением: они лишь убеждаются, что оно доступно
# на localhost:8080 (make run-local поднимает приложение на хосте).

require-app:
	@code=$$(curl -sk -o /dev/null -w '%{http_code}' http://localhost:8080/api/v1/health); \
	if [ "$$code" != "200" ]; then \
	  echo "ошибка: приложение недоступно на http://localhost:8080 — поднимите инфраструктуру (make dev-run) и запустите приложение на хосте (make run-local)"; \
	  exit 1; \
	fi; \
	echo "приложение доступно на http://localhost:8080"

## --- Keycloak-контур ---

e2e-ratelimit: require-app e2e-reset-limits ## E2E: рейт-лимиты
	bash $(E2E_DIR)/e2e-ratelimit.sh

e2e-keycloak-auth: require-app e2e-reset-limits ## E2E: вход через Keycloak (OAuth2 RS, роли, блокировка)
	bash $(E2E_DIR)/e2e-keycloak.sh

e2e-portal-access-kc: require-app e2e-reset-limits ## E2E: портал через Keycloak (Bearer, CRUD)
	bash $(E2E_DIR)/e2e-portal-access-kc.sh

e2e-notifications-kc: require-app e2e-reset-limits ## E2E: уведомления через Keycloak (Bearer)
	bash $(E2E_DIR)/e2e-notifications-kc.sh

e2e-knowledgebase-kc: require-app e2e-reset-limits ## E2E: база знаний через Keycloak (Bearer, CRUD, поиск)
	bash $(E2E_DIR)/e2e-knowledgebase-kc.sh

# Требует доступный OpenAI-совместимый провайдер (AI_AGENT_URL, AI_AGENT_MODEL, ключ).
e2e-ai-assistant-kc: require-app e2e-reset-limits ## E2E: ИИ-ассистент через Keycloak и реального провайдера
	bash $(E2E_DIR)/e2e-ai-assistant-kc.sh

## --- Агрегатор ---
# e2e-цели чисто тестовые: контейнеры не поднимают и не пересобирают, только
# проверяют доступность приложения и запускают сценарии.

e2e-keycloak: require-app ## E2E: контур Keycloak (Bearer)
	$(MAKE) e2e-reset-limits
	bash $(E2E_DIR)/e2e-keycloak.sh
	$(MAKE) e2e-reset-limits
	bash $(E2E_DIR)/e2e-portal-access-kc.sh
	$(MAKE) e2e-reset-limits
	bash $(E2E_DIR)/e2e-notifications-kc.sh
	$(MAKE) e2e-reset-limits
	bash $(E2E_DIR)/e2e-knowledgebase-kc.sh

e2e-all: e2e-keycloak ## E2E: все сценарии Keycloak-контура
