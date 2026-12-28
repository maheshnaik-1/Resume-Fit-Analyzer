-- Phase 2.5 Security Correction: Persistent per-user JWT token version for restart-safe revocation.
-- Existing user rows receive token_version = 0; BCrypt password hashes, history, and notifications are untouched.

ALTER TABLE users ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;
