-- V1__create_users_table.sql
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TYPE user_status AS ENUM ('ACTIVE', 'INACTIVE', 'SUSPENDED');

CREATE TABLE users (
    id         UUID        NOT NULL DEFAULT gen_random_uuid(),
    email      TEXT        NOT NULL,
    name       TEXT        NOT NULL,
    status     user_status NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ,

    CONSTRAINT users_pkey        PRIMARY KEY (id),
    CONSTRAINT users_email_uniq  UNIQUE      (email),
    CONSTRAINT users_email_check CHECK       (email ~* '^[^@]+@[^@]+\.[^@]+$'),
    CONSTRAINT users_name_check  CHECK       (LENGTH(TRIM(name)) >= 2)
);

-- Índice para lookups por status (frequente em relatórios)
CREATE INDEX idx_users_status ON users (status);

-- Índice para consultas temporais (ex: usuários criados recentemente)
CREATE INDEX idx_users_created_at ON users (created_at DESC);

-- Trigger para atualizar updated_at automaticamente
CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_users_updated_at
    BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

COMMENT ON TABLE  users             IS 'Usuários da aplicação';
COMMENT ON COLUMN users.id         IS 'UUID gerado automaticamente pelo banco';
COMMENT ON COLUMN users.email      IS 'Email único, case-insensitive na aplicação';
COMMENT ON COLUMN users.status     IS 'Status do ciclo de vida do usuário';
COMMENT ON COLUMN users.created_at IS 'Timestamp de criação (imutável)';
COMMENT ON COLUMN users.updated_at IS 'Timestamp da última modificação (atualizado por trigger)';
