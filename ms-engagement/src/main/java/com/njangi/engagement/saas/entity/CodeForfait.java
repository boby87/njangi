package com.njangi.engagement.saas.entity;

public enum CodeForfait {
    GRATUIT(0L, 0L, 15, "Découverte", "Idéal pour démarrer jusqu'à 15 membres"),
    PRO(5000L, 48000L, 60, "Association Pro", "Njangi V2 (Prêts, Parts, Enchères), Vitrine photos/vidéos & Import Excel"),
    FEDERATION(15000L, 144000L, 500, "Fédération & Diaspora", "Membres illimités, multi-sessions, accompagnement & support prioritaire");

    private final long prixMensuelXaf;
    private final long prixAnnuelXaf;
    private final int limiteMembres;
    private final String libelle;
    private final String description;

    CodeForfait(long prixMensuelXaf, long prixAnnuelXaf, int limiteMembres, String libelle, String description) {
        this.prixMensuelXaf = prixMensuelXaf;
        this.prixAnnuelXaf = prixAnnuelXaf;
        this.limiteMembres = limiteMembres;
        this.libelle = libelle;
        this.description = description;
    }

    public long getPrixMensuelXaf() {
        return prixMensuelXaf;
    }

    public long getPrixAnnuelXaf() {
        return prixAnnuelXaf;
    }

    public long prixPourCycle(CycleFacturation cycle) {
        return cycle == CycleFacturation.ANNUEL ? prixAnnuelXaf : prixMensuelXaf;
    }

    public int getLimiteMembres() {
        return limiteMembres;
    }

    public String getLibelle() {
        return libelle;
    }

    public String getDescription() {
        return description;
    }
}
