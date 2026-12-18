# Локальный renderer: читает все секреты стенда, чтобы собрать
# infrastructure/.env.runtime для compose и Keycloak-скриптов.
# Токен создаётся vault-init.sh и кладётся в infrastructure/.vault/bootstrap.env.

path "secret/data/realhelpdesk/*" {
  capabilities = ["read"]
}

path "secret/metadata/realhelpdesk" {
  capabilities = ["read", "list"]
}

path "secret/metadata/realhelpdesk/*" {
  capabilities = ["read", "list"]
}

path "sys/internal/ui/mounts/secret" {
  capabilities = ["read"]
}
