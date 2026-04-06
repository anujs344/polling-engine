-- Polls table
CREATE TABLE polls (
    id          VARCHAR(50)  NOT NULL PRIMARY KEY,
    code        VARCHAR(20)  NOT NULL UNIQUE,
    question    TEXT         NOT NULL,
    status      VARCHAR(10)  NOT NULL DEFAULT 'OPEN',
    expires_at  DATETIME(6)  NULL,
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Index on status for listing open polls
CREATE INDEX idx_polls_status ON polls(status);

-- Poll options table
CREATE TABLE poll_options (
    id         VARCHAR(50)  NOT NULL PRIMARY KEY,
    poll_id    VARCHAR(50)  NOT NULL,
    text       TEXT         NOT NULL,
    vote_count INT          NOT NULL DEFAULT 0,
    CONSTRAINT fk_poll_options_poll FOREIGN KEY (poll_id) REFERENCES polls(id) ON DELETE CASCADE,
    CONSTRAINT chk_vote_count_non_negative CHECK (vote_count >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Index on poll_id for fetching options of a poll
CREATE INDEX idx_poll_options_poll_id ON poll_options(poll_id);

-- Votes table: one vote per user per poll
CREATE TABLE votes (
    id         BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    poll_id    VARCHAR(50)  NOT NULL,
    user_id    VARCHAR(100) NOT NULL,
    option_id  VARCHAR(50)  NOT NULL,
    created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uq_votes_poll_user UNIQUE (poll_id, user_id),
    CONSTRAINT fk_votes_poll FOREIGN KEY (poll_id) REFERENCES polls(id) ON DELETE CASCADE,
    CONSTRAINT fk_votes_option FOREIGN KEY (option_id) REFERENCES poll_options(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Index on option_id for count aggregation verification
CREATE INDEX idx_votes_option_id ON votes(option_id);

-- Index on poll_id for counting votes per poll
CREATE INDEX idx_votes_poll_id ON votes(poll_id);
