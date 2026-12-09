-- V4 : Statuts (texte + PDF) et Règlement intérieur (PDF) par groupe de tontine
ALTER TABLE gouvernance.groupe
    ADD COLUMN IF NOT EXISTS statuts_texte TEXT,
    ADD COLUMN IF NOT EXISTS statuts_pdf_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS reglement_pdf_url VARCHAR(500);
