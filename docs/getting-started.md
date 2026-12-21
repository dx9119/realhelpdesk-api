# Запуск проекта

Практический путеводитель: что запускать, чем отличаются сценарии, где какие
порты и креды. Подробный разбор конфигурации — в
[`configuration.md`](configuration.md).

## Быстрый старт

```bash
make env && make dev-run && make run-local
```

`make env` создаёт `infrastructure/.env` из шаблона (секретов в шаблоне нет),
`make dev-run` инициализирует Vault, генерирует и сохраняет секреты в Vault,
собирает `infrastructure/.env.runtime`/`.env.vault` и поднимает инфраструктуру
и наблюдаемость (приложение в контейнер не собирается), `make run-local`
запускает приложение на хосте; токены выпускает Keycloak. Адреса
поднятых сервисов (API, Swagger, Actuator, smtp4dev, Keycloak) —
[таблица в §2.1](#21-dev-контур-первый-запуск).

## 1. Подготовка (однократно)

```bash
make env
```

Создаёт `infrastructure/.env` из шаблона. Существующий `.env` скрипт не меняет.

```bash
make dev-run
```

Инициализирует Vault (unseal-ключ и токены — в `infrastructure/.vault/bootstrap.env`),
применяет политики, переносит секреты из `infrastructure/.env` в Vault
(заполненные пути не перезаписываются; для осознанной перезаписи —
`VAULT_SEED_FORCE=true make vault-seed`), собирает
`infrastructure/.env.runtime` (compose) и `infrastructure/.env.vault`
(приложение), поднимает инфраструктуру и наблюдаемость, синхронизирует
пароли тестовых пользователей Keycloak с Vault.

Секреты в `.env` заполнять не нужно: пустые ключи `vault-seed` генерирует сам
(`openssl rand -hex 32`); исключения — `MAIL_PASSWORD` (остаётся пустым),
`MINIO_ROOT_USER` (`minioadmin`) и пароли тестовых пользователей Keycloak
`KC_DEV_USER_PASSWORD`/`KC_DEV_OPERATOR_PASSWORD` (`user-pass`/`operator-pass`).
Сгенерированные значения, включая `KEYCLOAK_ADMIN_PASSWORD`, видны в Vault
(`http://127.0.0.1:8200/ui`).

---

## 2. Dev: запуск проекта

Штатный путь: приложение на хосте против dockerized-инфраструктуры.

| Вариант | Команды | Когда выбирать |
|---|---|---|
| Приложение на хосте | `make dev-run` (в фоне, полный стек) + Debug в IDEA / `make run-local` | частая правка Java: рестарт за секунды, JVM hot-swap, без пересборки образа |

### 2.1 Dev-контур: первый запуск

```bash
make dev-run                # инфраструктура + наблюдаемость в фоне: БД, MinIO, smtp4dev, Keycloak, Mimir/Tempo/OTel
make run-local              # приложение на хосте (dev,host); токены выпускает Keycloak
```

После старта:

| Сервис | Адрес | Креды / заметки |
|---|---|---|
| API | `http://localhost:8080` | |
| Swagger | `http://localhost:8080/swagger-ui.html` | |
| Actuator health | `http://localhost:8081/actuator/health` | управляющий порт, HTTP |
| Prometheus-скрейп | `http://localhost:8081/actuator/prometheus` | HTTP Basic: `METRICS_USER`/`METRICS_PASSWORD` |
| PostgreSQL | `127.0.0.1:5432` | `user`/`desk` (override публикует порт только на loopback) |
| MinIO API | `http://127.0.0.1:9000` | `MINIO_ROOT_USER`/`MINIO_ROOT_PASSWORD` |
| MinIO Console | `http://127.0.0.1:9001` | те же cred |
| smtp4dev UI | `http://127.0.0.1:3000` | письма dev-стенда; SMTP `127.0.0.1:25` |
| Keycloak | `http://127.0.0.1:8180` | `KEYCLOAK_ADMIN` (дефолт `admin`) / `KEYCLOAK_ADMIN_PASSWORD` из Vault или `.env.runtime`; realm из `infrastructure/keycloak/` |

Первое обращение к API: получить токен в Keycloak (direct access grant) и
передать его заголовком `Authorization: Bearer <token>`:

```bash
TOKEN=$(curl -s -X POST \
  http://localhost:8180/realms/realhelpdesk/protocol/openid-connect/token \
  -d grant_type=password -d client_id=realhelpdesk-api \
  -d username=user@example.com -d password=user-pass | jq -r .access_token)
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/users/profile
```

Учётная запись заводится в БД при первом запросе с валидным токеном
(`KeycloakAuthenticationConverter`). Пока email не подтверждён в Keycloak,
создание портала отвечает `403`.

Профиль приложения один — `dev,host`; переключения контура нет. Подробности —
в [`configuration.md`](configuration.md#профили-spring).

### 2.2 Повседневные команды

| Сценарий | Команда |
|---|---|
| Поднять инфраструктуру и наблюдаемость в фоне (БД, MinIO, smtp4dev, Keycloak, Mimir/Tempo/OTel) | `make dev-run` |
| Запустить приложение на хосте (`dev,host`) | `make run-local` |
| Остановить dev-контур | `make dev-down` |
| Полная очистка (с удалением томов) | `make dev-down--del-volumes` |

### 2.3 Приложение на хосте (IDEA / CLI)

Инфраструктура — в Docker, приложение — на хосте с отладчиком:

```bash
make dev-run       # инфраструктура + наблюдаемость в фоне
```

Стек остаётся в фоне; порт 8080 свободен для хостового процесса. Наблюдаемость
(`monitoring`) продолжает работать: хостовое приложение шлёт трейсы на
`localhost:4318` (порт Collector'а опубликован на loopback), а Alloy собирает
логи и метрики контейнерных сервисов.

В IntelliJ IDEA (2025.2+) конфигурация `RealHelpDeskApplication`
(`.run/RealHelpDeskApplication.run.xml`) уже настроена: запуск через Maven
(`spring-boot:run`, профили `dev,host`) — фазы validate не обходятся
IDE-сборкой. Файл коммитится в git и хранит только несекретные значения:
секретов в env-карте нет, приложение читает их из Vault. Адрес Vault и токен
подключает Maven property
`spring-boot.run.jvmArguments=-Dspring.config.additional-location=optional:file:./infrastructure/.env.vault[.properties]` —
после `make vault-render` конфиг править не нужно.
Кнопка Debug — приложение стартует за несколько секунд против
`127.0.0.1:5432`/`9000`/`25`. Альтернатива без IDEA: `make run-local`.

#### Inner loop: правка Java-кода

**На хосте** (быстрый, штатный dev-путь):

```bash
make dev-run        # Vault + инфраструктура + наблюдаемость в фоне (один раз)
# Debug в IDEA (конфиг RealHelpDeskApplication, профили dev,host);
# либо CLI:
make run-local  # spring-boot:run на хосте (нужен JDK 25)
```

Правка кода → перезапуск процесса (секунды, без пересборки образа); в Debug
JVM hot-swap меняет тела методов без рестарта.

Профиль `host` (`application-host.properties`) переводит адреса на loopback
(`127.0.0.1:5432`, `9000`, `25`). OS-env перекрывает профильные файлы:
`KC_JWK_SET_URI` из `.env` указывает на `keycloak:8080`, поэтому run-конфиг
IDEA задаёт loopback-адрес инлайном, а `make run-local` подставляет его сам.
`TRUST_PROXY_HEADERS`/`CLIENT_IP_FORWARDED_INDEX` в `make run-local`
экспортируются явно, в IDEA берутся из дефолтов схемы (`false`/`0` в
`application.properties`). Трейсы в dev идут в Tempo без переменных: адрес
Collector'а задан дефолтом в `application-dev.properties`.

Keycloak работает в любом запуске: `KC_JWK_SET_URI` из `.env` указывает на
`keycloak:8080` (compose-сеть), поэтому при запуске на хосте задайте
`KC_JWK_SET_URI=http://127.0.0.1:8180/realms/realhelpdesk/protocol/openid-connect/certs`
инлайном в env-карте IDEA — `make run-local` подставляет loopback-адрес сам.

---

## 3. CI (GitHub Actions)

Запускается на push в main, на теги `v*` и PR. Приложение нигде не контейнеризуется: в CI,
как и локально, оно стартует на хосте через `spring-boot:run`, в Docker
поднимается только инфраструктура.

```
job: build — Maven (JDK 25)
  └─► spotless:check + checkstyle:check + verify (юнит + Testcontainers IT)

job: checks — статические проверки
  └─► gitleaks (секреты в дереве и истории коммитов)

job: e2e — инфраструктура в compose, приложение на хосте (JDK 25)
  └─► make dev-run (инфраструктура + наблюдаемость)
  └─► make run-local (приложение на хосте, в фоне)
  └─► wait health (app) → wait Keycloak → make e2e-all
  └─► при провале — ps + logs контейнеров и хостовые логи в CI-вывод
  └─► always: make dev-down
```

---

## 4. Тесты и проверки

```bash
make test             # юнит-тесты (surefire; H2 для слоя репозиториев, быстро)
make verify           # юнит + интеграционные *IT (failsafe; Testcontainers PostgreSQL 18)
make check-code-style # spotless:check + checkstyle:check
make check-ci-all     # CI-проверки локально: gitleaks + spotless/checkstyle/verify
```

Форматирование и компиляция — goals Maven, отдельных целей нет
(проверки стиля живут в фазе `validate`, поэтому компиляция без них
невозможна):

```bash
./mvnw spotless:apply            # автоформатирование
./mvnw -q test-compile           # компиляция main и test
make build                       # jar с юнит-тестами (package -DskipITs)
make clean                       # очистить target/
```

E2E-прогон собирается из целей вручную: запустить приложение на хосте
(`make run-local`) → `make e2e-all`.

Отдельно: `ApplicationConfigSchemaTest` сверяет парность ключей между
`application*.properties` (`${VAR}` без дефолтов) и `infrastructure/.env.dev.example`,
а для секретов проверяет путь Vault в политике `rhd-app` и запись в
`scripts/vault/seed-from-env.sh` — сломали схему → упал `make test`.

### E2E-тесты

Шелл-сценарии в `scripts/e2e-*.sh`, ходят в реальный стек по
`http://localhost:8080` (нужно запустить приложение на хосте: `make run-local`).
Контур аутентификации один — Keycloak: токены берутся direct access grant'ом,
дальше запросы идут с `Authorization: Bearer`. E2E-цели отвечают только за
тесты: контейнеры они не поднимают и не пересобирают. Приложение нужно запустить
заранее — `make run-local`; цель `make require-app` проверяет доступность и
подсказывает нужную команду, а `make e2e-reset-limits` сбрасывает in-memory
рейт-лимиты.

| Команда | Сценарий |
|---|---|
| `make e2e-all` | все сценарии: вход, порталы, уведомления, база знаний |
| `make e2e-keycloak` | агрегатор: вход, порталы, уведомления, база знаний подряд |
| `make e2e-keycloak-auth` | вход через Keycloak, синхронизация ролей, блокировка |
| `make e2e-portal-access-kc` | порталы через Bearer-токен Keycloak (CRUD) |
| `make e2e-notifications-kc` | уведомления через Bearer-токен Keycloak |
| `make e2e-knowledgebase-kc` | база знаний через Bearer-токен Keycloak (CRUD, поиск, права) |
| `make e2e-ratelimit` | отклонения по rate-limit (ручной прогон, вне `e2e-all`) |
| `make e2e-reset-limits` | сбросить in-memory рейт-лимиты вручную (dev-эндпоинт) |

Подробности, список сценариев и нагрузочное тестирование (k6) —
в [`testing.md`](testing.md).

---

## 5. Наблюдаемость

Наблюдаемость поднимается вместе с dev-стеком (`make dev-run`):
Mimir :9090, Tempo :3200, OTLP :4318 — все порты на loopback.

Сбор метрик: `alloy` → Mimir (скрейп
хостового приложения `127.0.0.1:8081/actuator/prometheus`, из контейнера —
`host.docker.internal:8081`); трейсы: app → otel-collector → Tempo.
Архитектура сигналов, правила кардинальности и отладка —
в [`observability/overview.md`](observability/overview.md).

---

## 6. Нагрузочное тестирование (k6)

```bash
make load-smoke  # smoke: 2 VU, 1 минута
make load-full   # user journey: TARGET_VUS=10 DURATION=5m POOL_SIZE=8 (env)
```

Обе цели сначала поднимают load-стек (инфраструктура и k6, служебная цель
`.load-up`), затем гоняют k6. Пул пользователей сидируется через Keycloak Admin
API (master realm, `admin-cli`). Приложение нужно заранее запустить с
`TRUST_PROXY_HEADERS=true` (`TRUST_PROXY_HEADERS=true make run-local`) — только
локально; load-цели приложение не запускают.
Скрипты и сценарии — `scripts/load/`. Устройство пула пользователей, пороги k6
и параметры — в [`testing.md`](testing.md#нагрузочное-тестирование-k6).

---

## 7. Миграции и сиды (Liquibase с хоста)

Миграции применяет само приложение при старте (`DB_MIGRATIONS_ENABLED`),
отдельной цели для них нет. Контекст — `DB_MIGRATIONS_CONTEXTS`: в `application.properties`
дефолт `schema`, в `dev`-профиле — `schema,seed` (демо-данные применяются при старте).
Ручной прогон без контейнера приложения — goal Maven против `127.0.0.1:5432`, который
публикует `docker-compose.override.yaml`:

```bash
source scripts/dev/dotenv.sh
load_dotenv_file infrastructure/.env.runtime   # DB_PASSWORD из Vault (make vault-render)
./mvnw -q liquibase:update \
  -Dliquibase.url=jdbc:postgresql://127.0.0.1:5432/desk \
  -Dliquibase.username=user -Dliquibase.password="$DB_PASSWORD" \
  -Dliquibase.contexts=schema

make dev-down--del-volumes   # чистая dev-база: тома БД/MinIO удаляются
```

---

## 8. OpenAPI для фронтенда

```bash
make dev-openapi        # вытащить спеку с запущенного стека → openapi.json
make dev-openapi-types  # TypeScript-типы → web/src/api/schema.d.ts (нужен npx)
```

Порт берётся из `SERVER_PORT` в `infrastructure/.env` (по умолчанию 8080), переопределяется `APP_PORT=…`.
Если по адресу не OpenAPI (приложение не запущено или порт занят чужим процессом), цель падает
с ошибкой, а прежний `openapi.json` остаётся нетронутым.

---

## 9. Вспомогательные скрипты

Каждый скрипт вызывается из цели Makefile — руками запускать их не нужно,
разве что для отладки самого скрипта. Каталог `scripts/` не содержит
«мёртвых» файлов: всё, что в нём лежит, задействовано в Makefile, CI
или compose.

### `scripts/dev/` — запуск на хосте

| Скрипт | Назначение | Вызывается из |
|---|---|---|
| `run-local.sh` | CLI-эквивалент run-конфига IDEA (§2.3): подгружает `.env`, переводит адреса на loopback и запускает `spring-boot:run` против dockerized-инфры | `make run-local` |
| `load-env.sh` | Загружает `infrastructure/.env` и `.env.vault`, снимает секреты из окружения, переводит адреса инфраструктуры на loopback | `run-local.sh`, e2e- и load-скрипты |
| `dotenv.sh` | Функции построчного чтения `KEY=VALUE`-файлов (`load_dotenv_file`, `load_dotenv_if_exists`) | `source` из `load-env.sh`, vault-скриптов, `run.sh`, `e2e-credentials.sh` |
| `psql.sh` | `psql` к postgres из compose-стека: `scripts/dev/psql.sh "<sql>"` | e2e-скрипты |
| `portal-cleanup.sh` | Удаление артефактов прошлых e2e-прогонов (порталы по префиксу) | `source` из e2e-скриптов |

### `scripts/docker/` — env и образ

| Скрипт | Назначение | Вызывается из |
|---|---|---|
| `init-secrets.sh` | Создаёт `infrastructure/.env` из `infrastructure/.env.dev.example`, существующий файл не меняет | `make env` |
| `entrypoint.sh` | Точка входа контейнерного образа | `Dockerfile` (`ENTRYPOINT`) |

### `scripts/load/` — нагрузочное тестирование (k6)

| Скрипт | Назначение | Вызывается из |
|---|---|---|
| `run.sh` | Оркестрация прогона: проверяет стек, сидирует пул пользователей через Keycloak Admin API (создание пользователей, роль `ROLE_USER`), запускает k6 | `make load-full`, `make load-smoke` |
| `user-journey.js` | Сценарий k6: пользовательский путь (вход → заявка → вложение → оповещения) с проверками порогов; токены — direct access grant Keycloak | `docker-compose.load.yaml`, сервис `k6` |

### `scripts/e2e-*.sh` — сквозные сценарии

Шелл-сценарии против реального стека (см. §4). Цели Makefile сначала
проверяют доступность приложения (`make require-app`) и сбрасывают in-memory
рейт-лимиты, поэтому запускать их напрямую не следует — проверка готовности
не выполнится.

| Скрипт | Проверяет |
|---|---|
| `e2e-keycloak.sh` | вход через Keycloak: realm, direct access grant, синхронизацию ролей, блокировку |
| `e2e-portal-access-kc.sh` | порталы через Bearer-токен Keycloak (CRUD) |
| `e2e-notifications-kc.sh` | уведомления через Bearer-токен Keycloak |
| `e2e-knowledgebase-kc.sh` | база знаний через Bearer-токен Keycloak (CRUD, поиск, права) |
| `e2e-ai-assistant-kc.sh` | ИИ-ассистент через Keycloak и реального OpenAI-совместимого провайдера; в `e2e-all` не входит |
| `e2e-ratelimit.sh` | бакеты рейт-лимитов, `429` и `Retry-After`; в `e2e-all` не входит — логика покрыта `RateLimitServiceTest` |
| `e2e-credentials.sh` | Не сценарий: общий источник кредов тестовых пользователей — читает `KC_DEV_*` из `infrastructure/.env.runtime`, явные `USER_PASS`/`OPER_PASS` приоритетнее | `source` из `e2e-*.sh` |

### `scripts/vault/` — секреты локального стенда

| Скрипт | Назначение | Вызывается из |
|---|---|---|
| `vault-init.sh` | Ждёт API Vault, при первом запуске делает `operator init` (1 ключ) и сохраняет unseal-ключ и токены в `infrastructure/.vault/bootstrap.env`, после рестарта распечатывает, применяет политики `rhd-app`/`rhd-renderer`, создаёт токены | `make vault-init`, `make vault-seed` |
| `seed-from-env.sh` | Переносит секреты из `infrastructure/.env` в `secret/realhelpdesk/*`; пустые ключи генерирует, заполненные пути не перезаписывает (перезапись — `VAULT_SEED_FORCE=true`) | `make vault-seed`, `make vault-render` |
| `render-env.sh` | Собирает `infrastructure/.env.runtime` (копия `.env` с секретами из Vault, для compose и Keycloak-скриптов) и `infrastructure/.env.vault` (адрес и токен приложения); права 600 | `make vault-render` |
| `kc-sync-users.sh` | Идемпотентно сбрасывает пароли `user@example.com`/`operator@example.com` в Keycloak из `secret/realhelpdesk/keycloak-users` (realm больше не хранит credentials) | `make vault-kc-sync`, `make dev-run` |
