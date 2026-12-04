-- Migration V3 : Approbation manuelle des adhésions & blason personnalisé par tontine
ALTER TABLE gouvernance.groupe
    ADD COLUMN IF NOT EXISTS approbation_manuelle BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS logo_url             VARCHAR(500);

-- Autoriser le statut EN_ATTENTE dans gouvernance.groupe_membre
DO $$
DECLARE
    constraint_name TEXT;
BEGIN
    SELECT con.conname INTO constraint_name
    FROM pg_constraint con
    JOIN pg_class rel ON rel.oid = con.conrelid
    JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
    WHERE nsp.nspname = 'gouvernance'
      AND rel.relname = 'groupe_membre'
      AND con.contype = 'c'
      AND pg_get_constraintdef(con.oid) LIKE '%DEMISSIONNAIRE%';

    IF constraint_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE gouvernance.groupe_membre DROP CONSTRAINT %I', constraint_name);
    END IF;
END $$;

ALTER TABLE gouvernance.groupe_membre
    ADD CONSTRAINT chk_groupe_membre_statut
    CHECK (statut IN ('EN_ATTENTE', 'ACTIF', 'SUSPENDU', 'RADIE', 'DEMISSIONNAIRE'));
