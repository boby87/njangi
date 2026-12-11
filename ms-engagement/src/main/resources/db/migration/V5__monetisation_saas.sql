-- F-35 : Monétisation SaaS (forfaits par tontine) & Facturation Plateforme
CREATE TABLE IF NOT EXISTS engagement.abonnement_groupe (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    groupe_id UUID NOT NULL UNIQUE,
    groupe_nom VARCHAR(200),
    plan_code VARCHAR(30) NOT NULL DEFAULT 'GRATUIT',
    cycle VARCHAR(20) NOT NULL DEFAULT 'MENSUEL',
    statut VARCHAR(30) NOT NULL DEFAULT 'ACTIF',
    prix_xaf NUMERIC(15, 0) NOT NULL DEFAULT 0,
    limite_membres INTEGER NOT NULL DEFAULT 15,
    date_debut TIMESTAMP NOT NULL DEFAULT NOW(),
    date_fin TIMESTAMP,
    auto_renouvellement BOOLEAN NOT NULL DEFAULT FALSE,
    reference_derniere_facture VARCHAR(80),
    notes_admin TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_abonnement_groupe_plan ON engagement.abonnement_groupe (plan_code, statut);

CREATE TABLE IF NOT EXISTS engagement.facture_abonnement (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    abonnement_id UUID NOT NULL REFERENCES engagement.abonnement_groupe(id) ON DELETE CASCADE,
    groupe_id UUID NOT NULL,
    groupe_nom VARCHAR(200),
    plan_code VARCHAR(30) NOT NULL,
    cycle VARCHAR(20) NOT NULL,
    montant_xaf NUMERIC(15, 0) NOT NULL DEFAULT 0,
    mode_paiement VARCHAR(40) NOT NULL DEFAULT 'MTN_MOMO',
    statut VARCHAR(30) NOT NULL DEFAULT 'EN_ATTENTE',
    reference VARCHAR(80) NOT NULL UNIQUE,
    reference_externe VARCHAR(120),
    payeur_id UUID,
    valide_par UUID,
    date_emission TIMESTAMP NOT NULL DEFAULT NOW(),
    date_paiement TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_facture_abo_groupe ON engagement.facture_abonnement (groupe_id, date_emission DESC);
CREATE INDEX IF NOT EXISTS idx_facture_abo_statut ON engagement.facture_abonnement (statut, date_emission DESC);
