-- Migration V2 : Chat de groupe, annonces épinglées et partage de documents (F-14)
CREATE TABLE IF NOT EXISTS gouvernance.message_groupe (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    groupe_id UUID NOT NULL REFERENCES gouvernance.groupe(id) ON DELETE CASCADE,
    auteur_id UUID NOT NULL,
    auteur_nom VARCHAR(200) NOT NULL,
    auteur_role VARCHAR(50) NOT NULL CHECK (auteur_role IN ('CREATEUR', 'PRESIDENT', 'TRESORIER', 'SECRETAIRE', 'AUDITEUR', 'MEMBRE')),
    type_message VARCHAR(30) NOT NULL DEFAULT 'TEXTE' CHECK (type_message IN ('TEXTE', 'ANNONCE', 'DOCUMENT')),
    contenu TEXT NOT NULL,
    piece_jointe_url TEXT,
    piece_jointe_nom VARCHAR(255),
    est_epingle BOOLEAN NOT NULL DEFAULT false,
    supprime BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_message_groupe_created ON gouvernance.message_groupe(groupe_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_message_groupe_epingle ON gouvernance.message_groupe(groupe_id, est_epingle) WHERE est_epingle = true AND supprime = false;
