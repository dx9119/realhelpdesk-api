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
