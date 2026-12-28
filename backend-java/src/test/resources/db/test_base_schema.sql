-- Synthetic base schema for isolated security & integration tests (zero legacy data dependency).

CREATE TABLE IF NOT EXISTS users (
    id       INTEGER PRIMARY KEY AUTOINCREMENT,
    name     TEXT    NOT NULL,
    email    TEXT    NOT NULL UNIQUE,
    password TEXT    NOT NULL
);

CREATE TABLE IF NOT EXISTS resume_history (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    email       TEXT,
    company     TEXT,
    role        TEXT,
    ats_score   REAL,
    analyzed_at TEXT,
    result_json TEXT
);

CREATE TABLE IF NOT EXISTS notifications (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    email      TEXT NOT NULL,
    message    TEXT NOT NULL,
    type       TEXT,
    is_read    INTEGER DEFAULT 0,
    created_at TEXT
);
