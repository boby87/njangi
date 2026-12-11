-- F-32 : Workflow de décaissement de la Caisse Secours / Solidarité
CREATE TABLE IF NOT EXISTS finances.aide_secours (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    groupe_id UUID NOT NULL,
    session_id UUID,
    beneficiaire_id UUID NOT NULL,
    beneficiaire_nom VARCHAR(160) NOT NULL,
    type_evenement VARCHAR(40) NOT NULL,
    description TEXT,
    montant_demande_xaf NUMERIC(15, 0) NOT NULL,
    montant_accorde_xaf NUMERIC(15, 0),
    statut VARCHAR(30) NOT NULL DEFAULT 'DEMANDEE',
    justificatif_url VARCHAR(500),
    mode_versement VARCHAR(40),
    reference_versement VARCHAR(120),
    motif_decision TEXT,
    date_evenement DATE,
    demandee_par_id UUID,
    approuvee_par_id UUID,
    versee_par_id UUID,
    date_approbation TIMESTAMP,
    date_versement TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_aide_secours_groupe ON finances.aide_secours (groupe_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_aide_secours_statut ON finances.aide_secours (groupe_id, statut);
