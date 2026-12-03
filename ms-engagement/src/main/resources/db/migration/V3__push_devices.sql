-- Migration V3 : Registre d'appareils Push Web / FCM Android / iOS (F-15)
CREATE TABLE IF NOT EXISTS engagement.appareil_push (
    id               UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    utilisateur_id   UUID         NOT NULL,
    plateforme       VARCHAR(20)  NOT NULL CHECK (plateforme IN ('WEB', 'ANDROID', 'IOS')),
    token_fcm        VARCHAR(512) NOT NULL,
    user_agent       VARCHAR(255),
    actif            BOOLEAN      NOT NULL DEFAULT TRUE,
    cree_le          TIMESTAMP    NOT NULL DEFAULT NOW(),
    dernier_usage_le TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_appareil_push_user_token UNIQUE (utilisateur_id, token_fcm)
);

CREATE INDEX IF NOT EXISTS idx_appareil_push_user ON engagement.appareil_push(utilisateur_id, actif);
