-- Migration V2 : Enrichissement des pots (frais de gestion, accusé de réception, tirage/échange)
-- et des cotisations événementielles à montant libre (F-06, F-10, F-12)
SET search_path TO finances;

ALTER TABLE pot_session
    ADD COLUMN IF NOT EXISTS frais_gestion DECIMAL(15, 2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS accuse_reception_confirme BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS date_accuse_reception TIMESTAMP,
    ADD COLUMN IF NOT EXISTS commentaire_reception TEXT,
    ADD COLUMN IF NOT EXISTS mode_ordre VARCHAR(40) NOT NULL DEFAULT 'MANUEL';

ALTER TABLE type_cotisation
    ADD COLUMN IF NOT EXISTS est_montant_libre BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS evenement_motif VARCHAR(150),
    ADD COLUMN IF NOT EXISTS date_evenement DATE,
    ADD COLUMN IF NOT EXISTS montant_minimum DECIMAL(15, 2);
