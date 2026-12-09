-- V5 : Votes & Sondages communautaires en séance (F-29)
CREATE TABLE IF NOT EXISTS gouvernance.sondage_groupe (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    groupe_id UUID NOT NULL REFERENCES gouvernance.groupe(id) ON DELETE CASCADE,
    titre VARCHAR(200) NOT NULL,
    description TEXT,
    options_texte TEXT NOT NULL,
    statut VARCHAR(30) NOT NULL DEFAULT 'OUVERT',
    cree_par_id UUID,
    cree_par_nom VARCHAR(160),
    date_echeance DATE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cloture_le TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_sondage_groupe_id ON gouvernance.sondage_groupe(groupe_id);

CREATE TABLE IF NOT EXISTS gouvernance.vote_sondage (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sondage_id UUID NOT NULL REFERENCES gouvernance.sondage_groupe(id) ON DELETE CASCADE,
    membre_id UUID NOT NULL,
    membre_nom VARCHAR(160) NOT NULL,
    option_index INTEGER NOT NULL,
    date_vote TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_vote_sondage_membre UNIQUE (sondage_id, membre_id)
);

CREATE INDEX IF NOT EXISTS idx_vote_sondage_id ON gouvernance.vote_sondage(sondage_id);
