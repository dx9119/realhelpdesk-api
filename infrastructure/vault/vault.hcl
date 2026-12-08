# Vault для локального стенда: file storage + снятый mlock.
#
# -dev здесь не используется: секреты должны пережить рестарт контейнера,
# иначе пароль тома PostgreSQL разойдётся с Vault. Авто-unseal выполняет
# scripts/vault/vault-init.sh по ключу из infrastructure/.vault/bootstrap.env.
# TLS выключен: порт публикуется только на loopback (127.0.0.1).

ui = true
disable_mlock = true
api_addr = "http://127.0.0.1:8200"

listener "tcp" {
  address     = "0.0.0.0:8200"
  tls_disable = true
}

storage "file" {
  path = "/vault/file"
}
