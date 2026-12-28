-- One-time setup on a local MySQL 8.4 server, as an administrator.
-- MySQL displays two generated passwords. Save them privately as they appear.
-- Use fresh accounts. This script does not change any existing user's password.
CREATE DATABASE IF NOT EXISTS faultlens_db CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS faultlens_test_db CHARACTER SET utf8mb4;

CREATE USER 'faultlens_app'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD,
            'faultlens_test'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD REQUIRE SSL;

-- Day 1 checks connectivity. No tables or write permissions are needed.
-- Escape underscores in database-level grants on a default MySQL server.
GRANT SELECT ON `faultlens\_db`.* TO 'faultlens_app'@'127.0.0.1';
GRANT SELECT ON `faultlens\_test\_db`.* TO 'faultlens_test'@'127.0.0.1';
