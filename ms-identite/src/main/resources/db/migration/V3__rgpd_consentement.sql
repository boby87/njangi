-- Migration V3 : Traçabilité du consentement CGU/RGPD et horodatage d'anonymisation (F-24)
ALTER TABLE identite.utilisateurs
    ADD COLUMN IF NOT EXISTS cgu_acceptees_le TIMESTAMP,
    ADD COLUMN IF NOT EXISTS version_cgu      VARCHAR(20) DEFAULT '2026.1',
    ADD COLUMN IF NOT EXISTS anonymise_le     TIMESTAMP;
