package com.njangi.gouvernance.exception;

/**
 * Exception levée lorsqu'une tontine dépasse la limite de membres ou tente
 * d'utiliser une fonctionnalité réservée à un forfait SaaS supérieur (F-35b).
 */
public class QuotaForfaitDepasseException extends RuntimeException {

    private final String forfaitActuel;
    private final String forfaitRequis;
    private final String fonctionnalite;

    public QuotaForfaitDepasseException(
            String message,
            String forfaitActuel,
            String forfaitRequis,
            String fonctionnalite
    ) {
        super(message);
        this.forfaitActuel = forfaitActuel;
        this.forfaitRequis = forfaitRequis;
        this.fonctionnalite = fonctionnalite;
    }

    public String getForfaitActuel() {
        return forfaitActuel;
    }

    public String getForfaitRequis() {
        return forfaitRequis;
    }

    public String getFonctionnalite() {
        return fonctionnalite;
    }
}
