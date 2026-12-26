CREATE TABLE users (
  id BINARY(16) PRIMARY KEY,
  email VARCHAR(254) NOT NULL UNIQUE,
  full_name VARCHAR(100) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  role VARCHAR(20) NOT NULL,
  team VARCHAR(40),
  is_active BOOLEAN NOT NULL,
  theme VARCHAR(10) NOT NULL,
  notifications_enabled BOOLEAN NOT NULL,
  created_at DATETIME(6) NOT NULL,
  last_login_at DATETIME(6),
  CONSTRAINT users_role CHECK (role IN ('employee', 'agent', 'admin'))
);

CREATE TABLE refresh_tokens (
  id BINARY(16) PRIMARY KEY,
  user_id BINARY(16) NOT NULL,
  token_hash CHAR(64) NOT NULL UNIQUE,
  expires_at DATETIME(6) NOT NULL,
  revoked_at DATETIME(6),
  FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE notifications (
  id BINARY(16) PRIMARY KEY,
  user_id BINARY(16) NOT NULL,
  title VARCHAR(200) NOT NULL,
  body VARCHAR(500) NOT NULL,
  link VARCHAR(300),
  read_at DATETIME(6),
  created_at DATETIME(6) NOT NULL,
  INDEX notifications_user (user_id, created_at DESC),
  FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE audit_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  actor_id BINARY(16),
  action VARCHAR(50) NOT NULL,
  target VARCHAR(254) NOT NULL,
  detail VARCHAR(500) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE SET NULL
);

-- Many people report the same problem at the same time
CREATE TABLE outbreaks (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(160) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  resolved_at DATETIME(6)
);

CREATE TABLE incidents (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(160) NOT NULL,
  description TEXT NOT NULL,
  team VARCHAR(40),                  -- NULL: a person has to choose the team
  suggested_team VARCHAR(40) NOT NULL,
  certainty DOUBLE NOT NULL,
  priority INT NOT NULL,
  status VARCHAR(20) NOT NULL,
  reporter_id BINARY(16) NOT NULL,
  assignee_id BINARY(16),
  outbreak_id BIGINT,
  handovers INT NOT NULL,
  reopened INT NOT NULL,
  solution TEXT,
  created_at DATETIME(6) NOT NULL,
  due_at DATETIME(6) NOT NULL,
  resolved_at DATETIME(6),
  version INT NOT NULL,              -- two agents cannot overwrite each other
  CONSTRAINT incidents_priority CHECK (priority BETWEEN 1 AND 4),
  CONSTRAINT incidents_status CHECK (status IN ('NEW', 'ACTIVE', 'WAITING', 'RESOLVED', 'CLOSED')),
  INDEX incidents_status_due (status, due_at),
  FOREIGN KEY (reporter_id) REFERENCES users (id),
  FOREIGN KEY (assignee_id) REFERENCES users (id),
  FOREIGN KEY (outbreak_id) REFERENCES outbreaks (id)
);

CREATE TABLE incident_events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  incident_id BIGINT NOT NULL,
  author_id BINARY(16),              -- NULL: the application did it
  comment BOOLEAN NOT NULL,
  text VARCHAR(2000) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  FOREIGN KEY (incident_id) REFERENCES incidents (id) ON DELETE CASCADE,
  FOREIGN KEY (author_id) REFERENCES users (id)
);
