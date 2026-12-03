-- Migration V2 : Journal d'audit immuable chaîné SHA-256 (F-23c)
CREATE TABLE IF NOT EXISTS engagement.audit_log (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id        UUID,
    source_service  VARCHAR(80)  NOT NULL,
    event_type      VARCHAR(100) NOT NULL,
    groupe_id       UUID,
    acteur_id       UUID,
    entite_type     VARCHAR(80),
    entite_id       VARCHAR(100),
    resume          VARCHAR(500) NOT NULL,
    payload_json    TEXT,
    hash_precedent  VARCHAR(64)  NOT NULL,
    hash_entree     VARCHAR(64)  NOT NULL UNIQUE,
    occurred_at     TIMESTAMP    NOT NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_audit_groupe_date
    ON engagement.audit_log (groupe_id, occurred_at DESC);

CREATE INDEX IF NOT EXISTS idx_audit_event_type
    ON engagement.audit_log (event_type);

CREATE INDEX IF NOT EXISTS idx_audit_acteur
    ON engagement.audit_log (acteur_id);

CREATE INDEX IF NOT EXISTS idx_audit_created_at
    ON engagement.audit_log (created_at DESC);

-- Garantie d'immutabilité au niveau PostgreSQL (toute tentative de modification ou suppression échoue)
CREATE OR REPLACE FUNCTION engagement.prevent_audit_log_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'engagement.audit_log est immuable : opération % interdite', TG_OP;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_audit_log_immutable ON engagement.audit_log;
CREATE TRIGGER trg_audit_log_immutable
    BEFORE UPDATE OR DELETE ON engagement.audit_log
    FOR EACH ROW
    EXECUTE FUNCTION engagement.prevent_audit_log_mutation();
