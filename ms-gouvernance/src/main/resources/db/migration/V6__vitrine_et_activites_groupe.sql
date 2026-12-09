-- V6 : Lien Vitrine unique (slug) par tontine + Fil d'activités, événements, photos & vidéos (F-30)
ALTER TABLE gouvernance.groupe
    ADD COLUMN IF NOT EXISTS slug VARCHAR(120);

-- Génération d'un slug unique propre pour les groupes existants
UPDATE gouvernance.groupe
SET slug = LOWER(
        TRIM(BOTH '-' FROM REGEXP_REPLACE(COALESCE(nom, 'tontine'), '[^a-zA-Z0-9]+', '-', 'g'))
    ) || '-' || LOWER(SUBSTRING(id::text, 1, 6))
WHERE slug IS NULL OR slug = '';

CREATE UNIQUE INDEX IF NOT EXISTS uq_groupe_slug ON gouvernance.groupe (LOWER(slug));

CREATE TABLE IF NOT EXISTS gouvernance.activite_groupe (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    groupe_id UUID NOT NULL REFERENCES gouvernance.groupe(id) ON DELETE CASCADE,
    titre VARCHAR(200) NOT NULL,
    description TEXT,
    categorie VARCHAR(40) NOT NULL DEFAULT 'SEANCE',
    date_evenement DATE NOT NULL,
    lieu VARCHAR(200),
    visibilite VARCHAR(20) NOT NULL DEFAULT 'PUBLIC',
    video_externe_url VARCHAR(500),
    auteur_id UUID,
    auteur_nom VARCHAR(160) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_activite_groupe_id ON gouvernance.activite_groupe(groupe_id, date_evenement DESC);

CREATE TABLE IF NOT EXISTS gouvernance.media_activite (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    activite_id UUID NOT NULL REFERENCES gouvernance.activite_groupe(id) ON DELETE CASCADE,
    type_media VARCHAR(20) NOT NULL,
    nom_fichier VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    taille_octets BIGINT NOT NULL,
    chemin_relatif VARCHAR(500) NOT NULL,
    legende VARCHAR(300),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_media_activite_id ON gouvernance.media_activite(activite_id);
