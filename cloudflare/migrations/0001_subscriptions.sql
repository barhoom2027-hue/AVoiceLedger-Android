PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS subscription_users (
  uid TEXT PRIMARY KEY NOT NULL,
  created_at INTEGER NOT NULL,
  trial_started_at INTEGER,
  trial_ends_at INTEGER
);

CREATE TABLE IF NOT EXISTS subscriptions (
  uid TEXT PRIMARY KEY NOT NULL,
  status TEXT NOT NULL CHECK (status IN ('active', 'expired', 'cancelled')),
  started_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  FOREIGN KEY (uid) REFERENCES subscription_users(uid)
);

CREATE TABLE IF NOT EXISTS payment_requests (
  id TEXT PRIMARY KEY NOT NULL,
  uid TEXT NOT NULL,
  method TEXT NOT NULL CHECK (method IN ('الكريمي', 'كاش', 'ون كاش')),
  amount REAL NOT NULL CHECK (amount > 0),
  currency TEXT NOT NULL CHECK (currency IN ('YER', 'USD', 'SAR')),
  transaction_ref TEXT NOT NULL,
  note TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL CHECK (status IN ('pending', 'approved', 'rejected')),
  created_at INTEGER NOT NULL,
  reviewed_at INTEGER,
  reviewed_by TEXT,
  FOREIGN KEY (uid) REFERENCES subscription_users(uid)
);

CREATE INDEX IF NOT EXISTS idx_payment_requests_status_created
  ON payment_requests(status, created_at);

CREATE INDEX IF NOT EXISTS idx_payment_requests_uid_created
  ON payment_requests(uid, created_at DESC);
