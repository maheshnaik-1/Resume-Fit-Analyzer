-- Phase 2.5: Additive migration for notification-to-history linkage and duplicate prevention.
-- Preserves all existing legacy notification rows (history_id remains NULL).

ALTER TABLE notifications ADD COLUMN history_id INTEGER;

CREATE INDEX IF NOT EXISTS idx_notifications_email_created_id
    ON notifications (LOWER(TRIM(email)), created_at DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_notifications_history_id
    ON notifications (history_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_notifications_email_history_type
    ON notifications (LOWER(TRIM(email)), history_id, type)
    WHERE history_id IS NOT NULL;
