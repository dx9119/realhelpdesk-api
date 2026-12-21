# Конфигурация

Приложение хранит разумные дефолты в `application.properties` в виде
`${VAR:default}`: несекретные настройки (пороги рейт-лимитов, таймауты SMTP,
капча, ключи наблюдаемости) уже имеют значения в коде. Без дефолта остались
только обязательные переменные: секреты (`DB_PASSWORD`,
`CAPTCHA_HMAC_SECRET`, `MINIO_ROOT_USER/PASSWORD`, `METRICS_PASSWORD`) и специфичные для среды хосты/URL (`MAIL_HOST`,
`CORS_ALLOWED_ORIGINS`, `DB_URL`, `MINIO_ENDPOINT`, `KC_JWK_SET_URI`,
`KC_ISSUER_URI`, `FRONT_DOMAIN`, `MAIL_FROM/NOTIFY`, `STATIC_BASE_URL`,
`APP_NAME`). Если такая переменная не задана, приложение не стартует и
называет причину (`Could not resolve placeholder '<VAR>'`).

Секреты в `infrastructure/.env` не хранятся: их источник — Vault
(`infrastructure/docker-compose.vault.yaml`, профиль `vault`). Приложение
получает их через `spring.config.import=optional:vault://secret/realhelpdesk/...`
(явная локация задаёт путь целиком, mount `secret` в ней обязателен),
контейнеры инфраструктуры — через `infrastructure/.env.runtime`, который
`make vault-render` собирает из Vault.

## Где живут значения

| Файл | Что это | Когда менять |
|---|---|---|
| `src/main/resources/application*.properties` | Схема `${VAR}` или `${VAR:default}`: разумные дефолты несекретных ключей живут здесь | Изменить дефолт для всех окружений |
| `infrastructure/.env.dev.example` | Шаблон локальной разработки: адрес и режим Vault-клиента, специфичные для среды хосты (dev-домены, smtp4dev, адреса compose-сети), Keycloak, JVM-флаги. Секретов в шаблоне нет. `make env` копирует его в `.env` | Новый обязательный несекретный ключ, новый dev-дефолт |
| `infrastructure/.env` | Локальный файл, в git не попадает. `make env` создаёт его из dev-шаблона; существующий файл скрипт не меняет. Несекретные значения среды; секреты из него только мигрируют в Vault при первом `vault-seed`. Читают compose (когда нет `.env.runtime`) и хостовое приложение (`scripts/dev/load-env.sh`) | Локальные несекретные значения |
| `infrastructure/.env.runtime` | Строится `make vault-render` из Vault: копия `.env`, где секреты заменены значениями Vault. Права 600, в git не попадает. Единственный источник секретов для compose и Keycloak-скриптов (`--env-file` у make-целей) | Не правится вручную — только повторный `make vault-render` |
| `infrastructure/.env.vault` | Строит `make vault-render`: адрес Vault и токен приложения (policy `rhd-app`). Подхватывает `scripts/dev/load-env.sh` и run-конфиг IDEA | Не правится вручную — только повторный `make vault-render` |
| `infrastructure/.vault/bootstrap.env` | Создаёт `make vault-init`: unseal-ключ, root-токен и токены приложения/renderer'а. Права 600, в git не попадает | Не правится вручную. Потеря файла при живом томе `vault_data` делает Vault нераспечатываемым |

Секреты и их пути в Vault (KV v2, mount `secret`; сидирует
`scripts/vault/seed-from-env.sh`, читает приложение — policy `rhd-app`,
compose и Keycloak-скрипты — policy `rhd-renderer`):

| Путь Vault | Ключи | Кто читает |
|---|---|---|
| `secret/realhelpdesk/db` | `DB_PASSWORD` | приложение, postgres |
| `secret/realhelpdesk/captcha` | `CAPTCHA_HMAC_SECRET` | приложение |
| `secret/realhelpdesk/mail` | `MAIL_PASSWORD` | приложение (внешний SMTP) |
| `secret/realhelpdesk/minio` | `MINIO_ROOT_USER`, `MINIO_ROOT_PASSWORD` | приложение, minio |
| `secret/realhelpdesk/metrics` | `METRICS_PASSWORD` | приложение (Basic на `/actuator/prometheus`), alloy |
| `secret/realhelpdesk/axelix` | `AXELIX_JWT_SIGNING_KEY` | приложение, axelix (Master) |
| `secret/realhelpdesk/keycloak` | `KEYCLOAK_ADMIN_PASSWORD` | keycloak, `kc-sync-users.sh`, `scripts/load/run.sh` |
| `secret/realhelpdesk/keycloak-db` | `KEYCLOAK_DB_PASSWORD` | keycloak-postgres |
| `secret/realhelpdesk/keycloak-users` | `KC_DEV_USER_PASSWORD`, `KC_DEV_OPERATOR_PASSWORD` | `kc-sync-users.sh`, e2e (`scripts/e2e-credentials.sh`) |
| `secret/realhelpdesk/portals/{portalId}/ai` | `apiKey` | приложение (запись, чтение, удаление; путь динамический, не сидируется) |

Смена секрета у уже поднятого стека: `DB_PASSWORD` фиксируется при первой
инициализации тома PostgreSQL, поэтому его правка в Vault рассогласует
приложение и БД. То же касается `KEYCLOAK_DB_PASSWORD` — он фиксируется
томом `keycloak_postgres_data`. Меняйте вместе с пересозданием данных:
`make dev-down--del-volumes` + повторный подъём стека.

## Как поменять настройку

1. Найдите `${VAR}` или `${VAR:default}` в `src/main/resources/application.properties`
   (или `application-domains.properties`).
2. Задайте значение:
   * несекретный ключ среды — в `infrastructure/.env` (и в
     `infrastructure/.env.dev.example`, если он нужен всем стендам);
   * секрет — в Vault, затем пересобрать env-файлы:

     ```bash
     docker compose -f infrastructure/docker-compose.vault.yaml --profile vault \
       exec -T -e VAULT_ADDR=http://127.0.0.1:8200 \
       -e VAULT_TOKEN="$(sed -n 's/^VAULT_ROOT_TOKEN=//p' infrastructure/.vault/bootstrap.env)" \
       vault kv put secret/realhelpdesk/db DB_PASSWORD=<новое-значение>
     make vault-render
     ```
   * дефолт для всех окружений — в `application.properties`.

   В compose-окружении контейнеров секреты подставляются как `${VAR:?}` из
   `infrastructure/.env.runtime`: пустой или отсутствующий секрет валит старт
   инфраструктуры.
3. Примените: `make vault-render` пересобирает `.env.runtime` и `.env.vault`;
   приложение на хосте перезапускается вручную (`make run-local`), контейнеры
   инфраструктуры пересоздаются `make dev-run`.

Обязательная несекретная переменная (без дефолта) объявлена в env-шаблоне
`infrastructure/.env.dev.example`, обязательный секрет — в сиде
`scripts/vault/seed-from-env.sh` и в политике `infrastructure/vault/policies/rhd-app.hcl`.
Несекретный ключ с `${VAR:default}` объявлять не нужно — значение возьмётся из
схемы. Парность сверяет `ApplicationConfigSchemaTest` (`make test`).

## Compose-файлы

Ядро (`infrastructure/docker-compose.yaml`) делится профилями `infra` /
`local-tools`; наблюдаемость и нагрузочное тестирование вынесены в отдельные
файлы и подключаются цепочкой `-f`, когда они нужны. Приложения в compose нет:
процесс Java живёт на хосте.

| Файл | Назначение |
|---|---|
| `infrastructure/docker-compose.yaml` | Ядро: postgres, minio, локальные инструменты (`smtp4dev`, Keycloak) |
| `infrastructure/docker-compose.obs.yaml` | Наблюдаемость: mimir, tempo, otel-collector, alloy (профиль `monitoring`). Подключает `make dev-run` |
| `infrastructure/docker-compose.load.yaml` | Нагрузочное тестирование: k6 (профиль `load`). Подключают `make load-full` / `make load-smoke` |
| `infrastructure/docker-compose.override.yaml` | Локальная разработка: порты postgres/minio на `127.0.0.1` + сеть `backend` для приложения на хосте. Подключают только локальные цели make |
| `infrastructure/docker-compose.host.yaml` | Одностраничная сборка через top-level `include:` для spring-boot-docker-compose (модуль Boot принимает только один файл) |
| `infrastructure/docker-compose.vault.yaml` | Vault (профиль `vault`): file storage в томе `vault_data`, UI/API на `127.0.0.1:8200`. Поднимают `make vault-up` / `make dev-run` |

Порты БД/MinIO в базовом файле не публикуются: наружу на хост не должно
выходить ничего лишнего, а локальному хостовому приложению доступ дают
оверлейные публикации на `127.0.0.1` (плюс подключение сервисов к сети
`backend` — на internal-сети Docker порты не публикует).

Цепочки `-f` инкапсулированы в Makefile (`COMPOSE`, `COMPOSE_OBS`,
`COMPOSE_LOAD`) — запуск идёт через `make dev-run` (инфраструктура +
наблюдаемость, приложение на хосте) / `make load-full` / `make load-smoke`.

## Клиентский IP

Логи (MDC `clientIp`) и ключ рейт-лимита получают адрес посетителя из одного
резолвера (`ClientIpResolver`). Настройки — в `infrastructure/.env`:

| Переменная | Назначение |
|---|---|
| `TRUST_PROXY_HEADERS` | `false` (по умолчанию) — адрес сокета запроса; `true` — из заголовков прокси. Включать только за прокси: иначе клиент подставит чужой IP в логи и в счётчик лимита |
| `CLIENT_IP_HEADERS` | Заголовки через запятую по приоритету, берётся первый пригодный: `X-Forwarded-For`, `X-Real-IP`, `CF-Connecting-IP`, `True-Client-IP`, `X-Client-IP`, `Proxy-Client-IP`/`WL-Proxy-Client-IP`, `Forwarded` (RFC 7239) |
| `CLIENT_IP_FORWARDED_INDEX` | Какой элемент списка брать: `0` — первый слева (адрес клиента), отрицательный — справа (`-1` — ближайший прокси). За цепочкой из нескольких прокси ставьте `-1` |

## Профили Spring

Профиль задаётся переменной `SPRING_PROFILES_ACTIVE`. Для приложения на
хосте её формирует `scripts/dev/run-local.sh`: `dev,host`. Контур
аутентификации один — Keycloak, отдельного профиля для него нет.

```bash
make run-local          # SPRING_PROFILES_ACTIVE=dev,host
```

В `infrastructure/.env` переменной `SPRING_PROFILES_ACTIVE` быть не должно:
`run-local.sh` загружает `.env`, а затем принудительно выставляет `dev,host`,
поэтому значение из файла было бы перезаписано и вводило бы в заблуждение.
Отсутствие ключа в `infrastructure/.env.dev.example` проверяет
`ApplicationConfigSchemaTest`.

| Профиль | Файл | Что включает |
|---|---|---|
| `dev` | `application-dev.properties` | Локальная отладка: DEBUG по приложению, SQL-логи Hibernate без значений параметров, статистика Hibernate, экспорт трейсов в Tempo (`localhost:4318`) |
| `host` | `application-host.properties` | Запуск на хосте поверх `dev` (IDEA/CLI): loopback-адреса БД/MinIO/почты; spring-boot-docker-compose настроен, но выключен (`enabled=false` из `dev`) |
| `test` | `src/test/resources/application-test.properties` | Только тесты: активируется явно в `@SpringBootTest`-IT; тестовые бины `@Profile("test")`, fake-модель ИИ, отключён OTel |

Профили используются и в коде: `@Profile("dev")` включает `DevOpsController`
(сброс рейт-лимитов для e2e), `@Profile("test")` — тестовые
`TestAuthenticationConfiguration` и `FakeAiChatClientFactory`. В unit-срезах
`@DataJpaTest` профиль `test` не активируется.

Ключи Keycloak (`KC_JWK_SET_URI`, `KC_ISSUER_URI`) живут в
`application.properties` и действуют во всех профилях: внешний выпуск
токенов — единственный контур (см. [`authentication.md`](authentication.md)).
`KC_HOSTNAME` приложение не читает — он используется контейнером Keycloak
(`infrastructure/docker-compose.yaml`) и run-конфигом IDEA.

Профиль `host` — надстройка над `dev`, не самостоятельный профиль.
Всегда используется как `dev,host` (IDEA, `make run-local`,
`scripts/dev/run-local.sh`); в тестах не активен.

Зачем нужен: при хостовом запуске приложение работает вне Docker, но
инфраструктура — в контейнерах. По умолчанию `infrastructure/.env`
содержит compose-имена (`jdbc:postgresql://postgres:5432`,
`minio.endpoint=http://minio:9000`, `MAIL_HOST=smtp`) — из хоста они
недоступны. Профиль `host` переопределяет адреса на `127.0.0.1` с
опубликованными портами:

| Сервис | В `.env` (compose-сеть) | В `host` (loopback) | Порт |
|---|---|---|---|
| PostgreSQL | `jdbc:postgresql://postgres:5432/desk` | `jdbc:postgresql://127.0.0.1:5432/desk` | `5432` |
| MinIO | `http://minio:9000` | `http://127.0.0.1:9000` | `9000` |
| SMTP (smtp4dev) | `smtp` | `127.0.0.1` | `25` |

Keycloak: `KC_JWK_SET_URI` из `.env` указывает на `keycloak:8080` —
в `application-host.properties` он не задан: loopback-адрес задаёт
env-переменная запуска (`run-local.sh` подставляет
`http://127.0.0.1:8180/realms/realhelpdesk/protocol/openid-connect/certs`,
run-конфиг IDEA хранит его в env-карте).

spring-boot-docker-compose: в `application-host.properties` заданы файл
`docker-compose.host.yaml` (profiles `infra,local-tools`,
`lifecycle-management=start-only`) и loopback-порты, но модуль выключен:
`spring.docker.compose.enabled=false` задан в `application-dev.properties`,
а `host` это свойство не переопределяет. Инфраструктуру поднимает
`make dev-run`; в тестах профиль `host` не активен.

### Запуск из IDEA

1. `make dev-run` — поднять Vault, инфраструктуру и наблюдаемость в фоне
   (БД, MinIO, Keycloak, Mimir/Tempo/OTel). Шаг обязателен: секреты живут в
   Vault, без него приложение не стартует (`VAULT_FAIL_FAST=true`). Порт 8080
   контейнеры не занимают — приложение всегда на хосте.
2. Открыть проект в IntelliJ IDEA (2025.2+): конфигурация
   `RealHelpDeskApplication` (`.run/RealHelpDeskApplication.run.xml`)
   настроена — запуск через Maven (`spring-boot:run`, профили `dev,host`).
   Env-карта содержит только несекретные значения (снапшот
   `infrastructure/.env`: правки `.env` не подхватываются, обновляйте карту) и
   `KC_JWK_SET_URI` на loopback — переменная окружения имеет приоритет над
   `application-host.properties`, поэтому контейнерное имя `keycloak:8080` из
   `.env` пришлось бы переопределять здесь. Секретов в карте нет: приложение
   читает их из Vault.
3. Адрес Vault и токен приложения run-конфиг берёт из
   `infrastructure/.env.vault` — через Maven property
   `spring-boot.run.jvmArguments=-Dspring.config.additional-location=optional:file:./infrastructure/.env.vault[.properties]`.
   `make vault-render` перезаписывает файл, поэтому после перевыпуска токена
   конфиг править не нужно.
4. Debug: приложение стартует за несколько секунд, подключаясь к
   `127.0.0.1:5432`/`9000`/`25`.

Альтернатива без env-карты — `make run-local`: `scripts/dev/load-env.sh`
загружает `infrastructure/.env` и `infrastructure/.env.vault`, переводит
адреса инфраструктуры на loopback и запускает `spring-boot:run`.
Секреты (`DB_PASSWORD`, `CAPTCHA_HMAC_SECRET`, `MAIL_PASSWORD`,
`MINIO_ROOT_USER/PASSWORD`, `METRICS_PASSWORD`, `AXELIX_JWT_SIGNING_KEY`)
скрипт из `.env` не экспортирует: OS-env приоритетнее импортов Vault, и
значение из `.env` перекрыло бы Vault. Источник секретов хостового запуска —
только Vault.

## Почта

Приложение отправляет письма только во внешний SMTP; встроенного SMTP нет.
В dev-среде поднимается smtp4dev — тестовый SMTP-сервис (контейнер `smtp`,
UI на `http://localhost:3000`), профиль compose `local-tools`.

smtp4dev нужен dev и e2e: подтверждение email, передача владения порталом и
оповещения отправляют письма. Сценарии проверяют результат через API
приложения; сами письма видны в UI smtp4dev.
В интеграционных тестах (`mvn verify`) почту принимает GreenMail.

Настройки — `spring.mail.*` в `infrastructure/.env`:

| Переменная | Назначение |
|---|---|
| `MAIL_PROTOCOL` / `MAIL_HOST` / `MAIL_PORT` | Транспорт и адрес SMTP-сервера |
| `MAIL_USER` / `MAIL_PASSWORD` | Учётная запись SMTP; локальному smtp4dev пароль не нужен (`SMTP_AUTH=false`) |
| `SMTP_AUTH` / `SMTP_STARTTLS` | Аутентификация и STARTTLS; `SMTP_AUTH=true` требует `MAIL_USER` |
| `MAIL_FROM` | Отправитель писем |
| `MAIL_NOTIFY` | Адрес для уведомлений о заявках |
| `APP_PROJECT_NAME` | Название проекта в письмах |
| `MAIL_SMTP_CONNECTION_TIMEOUT` / `_READ_TIMEOUT` / `_WRITE_TIMEOUT` | Таймауты SMTP в мс: соединение, чтение, запись |

Пустой `MAIL_HOST` валит старт (переменная обязательна), адрес локального
SMTP (`localhost`, `127.0.0.1`, контейнер `smtp`) — штатная конфигурация dev и
тестов. Доступность
сервера отдаёт health-группа `smtp` (`/actuator/health/smtp`; в деталях блок
`mail`, рукопожатие без письма, кэш 5 с); она вне readiness — недоступная почта
не останавливает приём заявок.

## ИИ-ассистент

Ключи провайдера хранятся в Vault KV v2 по пути
`secret/data/realhelpdesk/portals/{portalId}/ai` (поле `apiKey`), политика
`rhd-app` даёт приложению `read`/`create`/`update` на
`secret/data/realhelpdesk/portals/*` и `read`/`delete`/`list` на
`secret/metadata/realhelpdesk/portals/*`. Путь динамический — через
`spring.config.import` он не импортируется. В профиле `test` используется
in-memory хранилище и fake-фабрика клиентов.

| Переменная | Дефолт | Назначение |
|---|---|---|
| `AI_EXECUTOR_CORE_SIZE` / `AI_EXECUTOR_MAX_SIZE` / `AI_EXECUTOR_QUEUE_CAPACITY` | `2` / `4` / `100` | Пул потоков асинхронных LLM-вызовов и размер очереди |
| `AI_HTTP_CONNECT_TIMEOUT_MS` / `AI_HTTP_READ_TIMEOUT_MS` | `5000` / `60000` | Таймауты HTTP-клиента провайдера, мс |
| `AI_SECRETS_BACKEND` | `vault` | Хранилище ключей: `vault` или `memory` (тесты) |
| `AI_SECRETS_PATH_PREFIX` | `realhelpdesk/portals` | Префикс пути KV v2 без mount |
| `AI_CACHE_MAX_SIZE` / `AI_CACHE_TTL_MINUTES` | `100` / `30` | Кэш `ChatClient` по порталу (Caffeine) |
| `AI_CHAT_FACTORY` | `openai` | Фабрика клиентов: `openai` или `fake` (тесты) |
| `AI_PROMPT_MAX_LENGTH` | `20000` | Предел длины промта, символов |
| `AI_DEFAULT_TEMPERATURE` / `AI_DEFAULT_MAX_TOKENS` / `AI_DEFAULT_TIMEOUT_SECONDS` | `0.2` / `1000` / `60` | Дефолты профиля провайдера нового ассистента |
| `AI_DEFAULT_DAILY_REQUESTS` / `AI_DEFAULT_DAILY_TOKENS` / `AI_DEFAULT_MONTHLY_TOKENS` | `100` / `100000` / `2000000` | Дефолтные лимиты запросов и токенов |
| `AI_DEFAULT_MAX_INPUT_CHARS` | `12000` | Предел входного текста, символов |
| `AI_DEFAULT_CHAT_DAILY_REQUESTS` / `AI_DEFAULT_BATCH_DAILY_REQUESTS` | `50` / `10` | Дефолтные дневные лимиты чата и пакетного анализа |
| `AI_DEFAULT_MAX_BATCH_SIZE` | `50` | Максимум заявок в пакетном анализе |
| `AI_DEFAULT_MAX_ARTICLES` / `AI_DEFAULT_MAX_KNOWLEDGE_CHARS` | `5` / `8000` | Контекст базы знаний: статей и символов |
| `AI_DEFAULT_MAX_ATTACHMENT_CHARS` / `AI_DEFAULT_MAX_ATTACHMENT_BYTES` | `4000` / `5242880` | Вложения: извлечённых символов и размер файла |
| `AI_DEFAULT_MAX_VARIANTS` | `1` | Вариантов ответа на черновик |

## Axelix

Мониторинг приложения через Axelix: Master с веб-интерфейсом, стартер в
classpath и Maven-плагин сборки. У всех трёх одна версия — property
`axelix.version` в `pom.xml`; тег образа Master в
`infrastructure/docker-compose.yaml` обязан совпадать с ним
(`AxelixVersionConsistencyTest`).

Контур — только dev: self-registration включён в `application-dev.properties`,
Master поднимается в профиле compose `local-tools`.

| Что | Значение |
|---|---|
| UI Master | `http://localhost:2935`, вход `admin/admin` (локальный trial, публикуется на `127.0.0.1`) |
| Профиль compose | `local-tools`, сервис `axelix`, том `axelix_data` (SQLite) |
| `make axelix-up` / `axelix-down` / `axelix-logs` | Поднять / остановить / смотреть логи Master |
| `axelix.sbs.discovery.master-url` | `http://localhost:2935/api/internal/service/register` |
| `axelix.sbs.discovery.instance-actuator-url` | `http://host.docker.internal:${MANAGEMENT_PORT:8081}/actuator` — Master опрашивает управляющий порт из контейнера |
| `axelix.sbs.discovery.instance-name` | `realhelpdesk-api` |

Обновление версии Master:

```bash
make axelix-down
docker volume rm realhelpdesk_axelix_data
make axelix-up
```

Maven-плагин на фазе `validate` генерирует `META-INF/axelix-info.properties`
(версия сборки, git-коммит, ветка) и `META-INF/axelix/dependencies.cdx.json`
(CycloneDX SBOM); оба уходят в Master при регистрации.

`/actuator/axelix-*` живут на управляющем порту и проверяют JWT Master внутри
стартера (`ManagementSecurityConfiguration` их только пропускает мимо
Basic-кредов скрейпа). Ключ подписи `AXELIX_JWT_SIGNING_KEY` хранится в Vault
(`secret/realhelpdesk/axelix`): приложение читает его через
`axelix.sbs.auth.jwt.signing-key`, Master получает из `.env.runtime` как
`AXELIX_MASTER_AUTH_JWT_SIGNINGKEY`. Один ключ на оба процесса обязателен —
при несовпадении Master не сможет читать `/actuator/axelix-*`. Пустой ключ
не допускается: без него Master и приложение подписывают токены общеизвестным
встроенным дефолтом.

## Миграции БД

Структуру создаёт и обновляет Liquibase при старте; Hibernate только сверяет
сущности со схемой (`spring.jpa.hibernate.ddl-auto=validate`). Миграции —
`src/main/resources/db/changelog` (baseline `001-baseline-schema` + новые
changeset'ы). `make dev-down--del-volumes` удаляет том PostgreSQL.

### Изменение модели данных

При каждом изменении схемы (новая таблица, колонка, индекс, constraint)
создаётся отдельный файл миграции — это гарантирует идемпотентность,
возможность отката и чёткий audit-лог.

Порядок действий:

1. **Создать changeset.** Файл `db/changelog/changes/NNN-<slug>.xml`
   (число больше любого существующего, `slug` — краткое описание на
   английском, например `add-attachment-size-column`).
2. **SQL вне XML.** Если изменения сложное — DDL с несколькими шагами,
   conditional logic, или просто чтобы не раздувать XML — создайте
   `db/changelog/sql/NNN-<slug>.sql` и подключите через `<sqlFile>` в
   changeset. Путь указывается от корня classpath
   (`db/changelog/sql/NNN-<slug>.sql`).
3. **Подключить в мастер-челодже.** Добавьте `<include>` в
   `db.changelog-master.xml` **перед** сид-файлом (`seed/100-...`).
   Нумерация не меняется после применения миграций — если changeset уже
   накатан на базу, создавайте новый с большим номером, а не правьте
   существующий (Liquibase считает контрольную сумму и упадёт).
4. **Синхронизировать сущности.** Измените JPA-модель (`@Column`,
   `@Table`, `@Index` и т.д.) — Hibernate валидирует модель против схемы
   при старте (`validate`). Если `validate` падает — схема и сущности
   рассинхронизированы.
5. **Проверить локально.** `make dev-run` + запуск приложения из IDE — Liquibase
   применит миграцию автоматически. Убедитесь, что приложение стартует без ошибок.
6. **Тесты.** `LiquibaseChangelogGuardTest` следит, чтобы в `changes/`
   не было DML (INSERT/UPDATE/DELETE) — только DDL. Данные, если нужны,
   кладутся в `seed/` с `context="seed"`.
7. **Продакшен.** При деплое миграции применяются автоматически при
   первом старте нового репликата. Liquibase хранит историю в таблице
   `databasechangelog` — повторный запуск одного и того же changeset
   безопасен (он уже в истории).

**Важные правила:**

* Один changeset — одно логическое изменение. Не смешивайте в одном файле
  добавление колонки и пересоздание индекса.
* Изменения enum-значений в колонках с CHECK-ограничением требуют
  отдельного changeset'а с пересозданием ограничения (ALTER TABLE DROP
  CONSTRAINT → ALTER TYPE → ALTER TABLE ADD CONSTRAINT).
* Удаление колонки — полный флоу: отключение в сущности → migration →
  проверка, что все места кода очищены → удаление. Не удаляйте колонку,
  пока на ней есть активные зависимости.
* ID-колонки — `GENERATED ... AS IDENTITY`, отдельные последовательности (например, `email_log_seq`) создаются
  миграциями; `databasechangeloglock` сериализует только запуск Liquibase (конкурентные деплои миграций).

Контекст задаёт `DB_MIGRATIONS_CONTEXTS`: в `application.properties` дефолт `schema`
(база поднимается пустой), в `dev`-профиле — `schema,seed` (при старте применяется
демо-набор из `db/changelog/seed`). Структура применяется всегда, фикстуры помечены
`context="seed"`:

```bash
DB_MIGRATIONS_CONTEXTS=schema,seed  # демо-пользователи, порталы, заявки, переписка, ИИ-данные
DB_MIGRATIONS_CONTEXTS=schema       # чистая схема без фикстур
make dev-down--del-volumes          # пересоздать dev-базу
```

Сиды `100-demo-data` (минимальный демо-портал) и `101-prod-like-data`
(производственно-подобный набор: несколько владельцев и порталов, заявки,
сообщения, уведомления, база знаний, ИИ-ассистенты и журналы) идемпотентны —
повторный прогон безопасен. E2E и нагрузка сид не используют — создают данные
через HTTP API.
