# Приложение на хосте читает только собственные секреты.
# KV v2: данные лежат в secret/data/*, метаданные — в secret/metadata/*.

path "secret/data/realhelpdesk/db" {
  capabilities = ["read"]
}

path "secret/data/realhelpdesk/captcha" {
  capabilities = ["read"]
}

path "secret/data/realhelpdesk/mail" {
  capabilities = ["read"]
}

path "secret/data/realhelpdesk/minio" {
  capabilities = ["read"]
}

path "secret/data/realhelpdesk/metrics" {
  capabilities = ["read"]
}

path "secret/data/realhelpdesk/axelix" {
  capabilities = ["read"]
}

# ИИ-ассистент портала: ключ провайдера пишет и удаляет само приложение
# (при передаче владения и удалении портала), поэтому нужны create/update и удаление метаданных.
path "secret/data/realhelpdesk/portals/*" {
  capabilities = ["read", "create", "update"]
}

path "secret/metadata/realhelpdesk/portals/*" {
  capabilities = ["read", "delete", "list"]
}

path "secret/metadata/realhelpdesk" {
  capabilities = ["read", "list"]
}

path "secret/metadata/realhelpdesk/*" {
  capabilities = ["read", "list"]
}

# Spring Cloud Vault определяет версию KV и монтирует контекстные пути.
path "sys/internal/ui/mounts/secret" {
  capabilities = ["read"]
}
