import sqlite3
from pathlib import Path

ROOT = Path(__file__).parent
SCHEMA = (ROOT / "schema.sql").read_text(encoding="utf-8")
MIGRATION = (ROOT / "security_migration.sql").read_text(encoding="utf-8")

def check_fresh_database():
    db = sqlite3.connect(":memory:")
    db.executescript(SCHEMA)
    tables = {row[0] for row in db.execute("SELECT name FROM sqlite_master WHERE type='table'")}
    assert {"users", "auth_sessions", "security_rate_limits"} <= tables
    columns = {row[1] for row in db.execute("PRAGMA table_info(users)")}
    assert "password_iterations" in columns
    db.execute(
        "INSERT INTO users (id, first_name, username, password_hash, salt, created_at) VALUES (?, ?, ?, ?, ?, ?)",
        ("new-user", "New", "new_user", "hash", "salt", "2026-01-01")
    )
    assert db.execute("SELECT password_iterations FROM users WHERE id='new-user'").fetchone()[0] == 210000
    db.close()

def check_existing_database_migration():
    db = sqlite3.connect(":memory:")
    db.executescript("""
        CREATE TABLE users (
          id TEXT PRIMARY KEY NOT NULL,
          first_name TEXT NOT NULL,
          username TEXT NOT NULL UNIQUE COLLATE NOCASE,
          password_hash TEXT NOT NULL,
          salt TEXT NOT NULL,
          created_at TEXT NOT NULL
        );
        INSERT INTO users VALUES ('u1', 'Test', 'test_user', 'hash', 'salt', '2026-01-01');
    """)
    db.executescript(MIGRATION)
    row = db.execute("SELECT username, password_iterations FROM users WHERE id='u1'").fetchone()
    assert row == ("test_user", 100000), row
    tables = {row[0] for row in db.execute("SELECT name FROM sqlite_master WHERE type='table'")}
    assert {"auth_sessions", "security_rate_limits"} <= tables
    upsert = (
        "INSERT INTO security_rate_limits (rate_key, window_start, hit_count) VALUES (?, ?, 1) "
        "ON CONFLICT(rate_key) DO UPDATE SET "
        "hit_count = CASE WHEN security_rate_limits.window_start = excluded.window_start "
        "THEN security_rate_limits.hit_count + 1 ELSE 1 END, "
        "window_start = excluded.window_start RETURNING hit_count"
    )
    assert db.execute(upsert, ("test", 100)).fetchone()[0] == 1
    assert db.execute(upsert, ("test", 100)).fetchone()[0] == 2
    assert db.execute(upsert, ("test", 200)).fetchone()[0] == 1
    db.close()

if __name__ == "__main__":
    check_fresh_database()
    check_existing_database_migration()
    print("POPA security schema checks passed.")
