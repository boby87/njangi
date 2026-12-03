-- Migration V2 : Table des Refresh Tokens rotatifs (F-02d)
CREATE TABLE IF NOT EXISTS identite.refresh_token (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    utilisateur_id UUID         NOT NULL REFERENCES identite.utilisateurs(id) ON DELETE CASCADE,
    token_hash     VARCHAR(128) NOT NULL UNIQUE,
    expire_le      TIMESTAMP    NOT NULL,
    revoque        BOOLEAN      NOT NULL DEFAULT FALSE,
    cree_le        TIMESTAMP    NOT NULL DEFAULT NOW(),
    utilise_le     TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_refresh_token_user
    ON identite.refresh_token(utilisateur_id);

CREATE INDEX IF NOT EXISTS idx_refresh_token_hash
    ON identite.refresh_token(token_hash);
