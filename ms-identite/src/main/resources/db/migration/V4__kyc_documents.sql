-- Migration V4 : Vérification KYC sécurisée (upload CNI / Passeport / Permis de séjour · F-01b)
CREATE TABLE IF NOT EXISTS identite.dossier_kyc (
    id                      UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    utilisateur_id          UUID         NOT NULL REFERENCES identite.utilisateurs(id) ON DELETE CASCADE,
    type_document           VARCHAR(30)  NOT NULL CHECK (type_document IN ('CNI', 'PASSEPORT', 'PERMIS_SEJOUR')),
    numero_document_masque  VARCHAR(50),
    nom_fichier             VARCHAR(255) NOT NULL,
    chemin_stockage         VARCHAR(500) NOT NULL,
    content_type            VARCHAR(100) NOT NULL,
    taille_octets           BIGINT       NOT NULL CHECK (taille_octets > 0),
    empreinte_sha256        VARCHAR(64)  NOT NULL,
    statut                  VARCHAR(30)  NOT NULL DEFAULT 'EN_ATTENTE'
                                         CHECK (statut IN ('EN_ATTENTE', 'APPROUVE', 'REJETE')),
    motif_rejet             TEXT,
    verifie_par             UUID,
    soumis_le               TIMESTAMP    NOT NULL DEFAULT NOW(),
    verifie_le              TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_dossier_kyc_user ON identite.dossier_kyc(utilisateur_id, soumis_le DESC);
CREATE INDEX IF NOT EXISTS idx_dossier_kyc_statut ON identite.dossier_kyc(statut, soumis_le ASC);
