-- init-db.sql
-- Создаём базу для Keycloak
CREATE DATABASE keycloak_db;

GRANT ALL PRIVILEGES ON DATABASE keycloak_db TO user_service;