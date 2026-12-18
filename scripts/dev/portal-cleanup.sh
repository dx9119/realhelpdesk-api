#!/usr/bin/env bash
# SQL-очистка порталов и всех зависимых записей перед e2e-прогонами.
#
# Порядок удаления задан FK без ON DELETE CASCADE: сначала листья
# (вложения, AI-черновики/анализы/чаты/правила/история), затем тикеты,
# ассистенты и сам портал. Использование:
#   source scripts/dev/portal-cleanup.sh
#   $PSQL "$(portal_cleanup_sql "select id from portals where name like 'x%'")"

portal_cleanup_sql() { # portal_cleanup_sql <SQL-подзапрос id порталов>
  local ids="$1"
  cat <<SQL
delete from attachment_model where message_id in (select m.id from message_model m where m.ticket_id in (select t.id from ticket_model t where t.portal_id in ($ids)));
delete from ai_reply_drafts where portal_id in ($ids);
delete from ticket_ai_analyses where portal_id in ($ids);
delete from ai_chat_messages where portal_id in ($ids);
delete from ai_notification_rules where portal_id in ($ids);
delete from user_ai_notification_preferences where portal_id in ($ids);
delete from ai_settings_history where portal_id in ($ids);
delete from ai_activity_log where portal_id in ($ids);
delete from message_model where ticket_id in (select t.id from ticket_model t where t.portal_id in ($ids));
delete from ticket_model where portal_id in ($ids);
delete from ai_assistants where portal_id in ($ids);
delete from notifications where portal_id in ($ids);
delete from portal_transfer_requests where portal_id in ($ids);
delete from portal_access where portal_id in ($ids);
delete from portal_history where portal_id in ($ids);
delete from portals where id in ($ids);
SQL
}
