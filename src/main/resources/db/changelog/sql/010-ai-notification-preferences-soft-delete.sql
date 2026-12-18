-- Мягкое удаление персональных настроек ИИ-оповещений: при удалении портала строки
-- скрываются вместе с ассистентом, а не удаляются физически (единый контракт
-- is_deleted/time_delete у доменных сущностей).

ALTER TABLE user_ai_notification_preferences
    ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN time_delete TIMESTAMP(6) WITH TIME ZONE;
