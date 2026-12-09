-- Migration V4 : Normalisation à la seconde des horodatages occurred_at et recalcul unique
-- de la chaîne SHA-256 (corrige le décalage nanosecondes Java vs microsecondes PostgreSQL).
ALTER TABLE engagement.audit_log DISABLE TRIGGER trg_audit_log_immutable;

DO $$
DECLARE
    rec RECORD;
    v_prev_hash VARCHAR(64) := '0000000000000000000000000000000000000000000000000000000000000000';
    v_ts TEXT;
    v_canonical TEXT;
    v_new_hash VARCHAR(64);
BEGIN
    FOR rec IN
        SELECT id, source_service, event_type, groupe_id, acteur_id, occurred_at, payload_json
        FROM engagement.audit_log
        ORDER BY created_at ASC, id ASC
    LOOP
        v_ts := to_char(date_trunc('second', rec.occurred_at), 'YYYY-MM-DD"T"HH24:MI:SS');
        v_canonical := v_prev_hash || '|'
            || COALESCE(rec.source_service, '') || '|'
            || COALESCE(rec.event_type, '') || '|'
            || COALESCE(rec.groupe_id::text, '') || '|'
            || COALESCE(rec.acteur_id::text, '') || '|'
            || COALESCE(v_ts, '') || '|'
            || COALESCE(rec.payload_json, '');
        v_new_hash := encode(sha256(convert_to(v_canonical, 'UTF8')), 'hex');

        UPDATE engagement.audit_log
        SET occurred_at = date_trunc('second', rec.occurred_at),
            hash_precedent = v_prev_hash,
            hash_entree = v_new_hash
        WHERE id = rec.id;

        v_prev_hash := v_new_hash;
    END LOOP;
END $$;

ALTER TABLE engagement.audit_log ENABLE TRIGGER trg_audit_log_immutable;
