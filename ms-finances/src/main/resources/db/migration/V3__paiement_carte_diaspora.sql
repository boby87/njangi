-- F-07c : Support des paiements carte bancaire Diaspora (EUR / USD / GBP / CAD -> XAF via Stripe Checkout)
ALTER TABLE paiement
    ADD COLUMN IF NOT EXISTS devise_origine VARCHAR(10) NOT NULL DEFAULT 'XAF',
    ADD COLUMN IF NOT EXISTS montant_devise_origine DECIMAL(15, 2),
    ADD COLUMN IF NOT EXISTS taux_change DECIMAL(12, 4),
    ADD COLUMN IF NOT EXISTS stripe_session_id VARCHAR(150);

CREATE INDEX IF NOT EXISTS idx_paiement_stripe_session ON paiement (stripe_session_id);
