package com.njangi.finances.exception;

/**
 * Exception levée lorsqu'une tontine tente d'utiliser une fonctionnalité financière
 * réservée à un forfait SaaS supérieur (Njangi V2, Import Excel) (F-35b).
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
