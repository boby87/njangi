-- =============================================================================
-- V4 : Pratiques avancées du Njangi camerounais (V2)
--   F-26 : Prêts / Crédits sur la caisse & Cassation de fin de session
--   F-27 : Parts multiples & Demi-parts (« avoir 2 noms »)
--   F-28 : Tontine aux enchères (« vente de la bouffe »)
-- =============================================================================

CREATE TABLE IF NOT EXISTS part_membre (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    groupe_id UUID NOT NULL,
    session_id UUID,
    membre_id UUID NOT NULL,
    membre_nom VARCHAR(160) NOT NULL,
    nombre_parts DECIMAL(4, 2) NOT NULL DEFAULT 1.00,
    co_titulaire_nom VARCHAR(160),
    observations VARCHAR(300),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_part_membre_groupe UNIQUE (groupe_id, membre_id)
);

CREATE INDEX IF NOT EXISTS idx_part_membre_groupe ON part_membre (groupe_id);

CREATE TABLE IF NOT EXISTS pret_caisse (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    groupe_id UUID NOT NULL,
    session_id UUID,
    emprunteur_id UUID NOT NULL,
    emprunteur_nom VARCHAR(160) NOT NULL,
    garant_nom VARCHAR(160),
    montant_principal_xaf DECIMAL(15, 2) NOT NULL,
    taux_interet_mensuel DECIMAL(5, 2) NOT NULL DEFAULT 5.00,
    duree_mois INT NOT NULL DEFAULT 1,
    montant_interets_xaf DECIMAL(15, 2) NOT NULL DEFAULT 0,
    montant_total_du_xaf DECIMAL(15, 2) NOT NULL,
    montant_rembourse_xaf DECIMAL(15, 2) NOT NULL DEFAULT 0,
    statut VARCHAR(30) NOT NULL DEFAULT 'ACTIF',
    date_octroi DATE NOT NULL,
    date_echeance DATE NOT NULL,
    date_solde DATE,
    motif VARCHAR(300),
    accorde_par_id UUID,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_pret_caisse_groupe ON pret_caisse (groupe_id);
CREATE INDEX IF NOT EXISTS idx_pret_caisse_emprunteur ON pret_caisse (emprunteur_id);

CREATE TABLE IF NOT EXISTS enchere_pot (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    groupe_id UUID NOT NULL,
    session_id UUID,
    reunion_id UUID,
    libelle VARCHAR(180) NOT NULL,
    montant_pot_xaf DECIMAL(15, 2) NOT NULL,
    mise_minimale_xaf DECIMAL(15, 2) NOT NULL DEFAULT 0,
    meilleure_offre_xaf DECIMAL(15, 2) NOT NULL DEFAULT 0,
    meilleur_encherisseur_id UUID,
    meilleur_encherisseur_nom VARCHAR(160),
    montant_net_gagnant_xaf DECIMAL(15, 2),
    statut VARCHAR(25) NOT NULL DEFAULT 'OUVERTE',
    ouverte_le TIMESTAMP NOT NULL DEFAULT NOW(),
    cloturee_le TIMESTAMP,
    ouverte_par_id UUID
);

CREATE INDEX IF NOT EXISTS idx_enchere_pot_groupe ON enchere_pot (groupe_id);

CREATE TABLE IF NOT EXISTS offre_enchere (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    enchere_id UUID NOT NULL REFERENCES enchere_pot(id) ON DELETE CASCADE,
    membre_id UUID NOT NULL,
    membre_nom VARCHAR(160) NOT NULL,
    montant_offre_xaf DECIMAL(15, 2) NOT NULL,
    date_offre TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_offre_enchere_enchere ON offre_enchere (enchere_id);
