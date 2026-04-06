-- Poll 1: Feature Prioritization
INSERT INTO polls (id, code, question, status, expires_at, created_at)
VALUES ('poll_001', 'FT2024', 'What feature should we build next?', 'OPEN', NULL, '2024-06-01 10:00:00.000000');

INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_001a', 'poll_001', 'Dark mode');
INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_001b', 'poll_001', 'Mobile app');
INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_001c', 'poll_001', 'API v2');
INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_001d', 'poll_001', 'Better search');

-- Poll 2: Team Lunch
INSERT INTO polls (id, code, question, status, expires_at, created_at)
VALUES ('poll_002', 'LUNCH1', 'Where should we go for team lunch?', 'OPEN', '2026-12-31 18:00:00.000000', '2024-06-10 09:00:00.000000');

INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_002a', 'poll_002', 'Pizza Palace');
INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_002b', 'poll_002', 'Sushi Garden');
INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_002c', 'poll_002', 'Taco Town');

-- Poll 3: Tech Stack Vote
INSERT INTO polls (id, code, question, status, expires_at, created_at)
VALUES ('poll_003', 'TECH99', 'Which framework should we adopt for the new project?', 'OPEN', '2026-12-31 23:59:59.000000', '2024-06-15 12:00:00.000000');

INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_003a', 'poll_003', 'Next.js');
INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_003b', 'poll_003', 'Remix');
INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_003c', 'poll_003', 'SvelteKit');
INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_003d', 'poll_003', 'Nuxt');
INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_003e', 'poll_003', 'Astro');

-- Poll 4: Closed Poll (for testing error handling)
INSERT INTO polls (id, code, question, status, expires_at, created_at)
VALUES ('poll_004', 'OLD123', 'Should we switch to microservices?', 'CLOSED', '2024-01-01 00:00:00.000000', '2023-11-01 08:00:00.000000');

INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_004a', 'poll_004', 'Yes, fully');
INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_004b', 'poll_004', 'Partial migration');
INSERT INTO poll_options (id, poll_id, text) VALUES ('opt_004c', 'poll_004', 'No, stay monolith');
