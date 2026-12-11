package com.njangi.finances.secours.entity;

public enum TypeEvenementSecours {
    DECES_MEMBRE("Décès d'un membre"),
    DECES_PROCHE("Décès d'un proche (parent / conjoint / enfant)"),
    NAISSANCE("Naissance / Baptême"),
    MARIAGE("Mariage"),
    HOSPITALISATION("Hospitalisation / Maladie grave"),
    SINISTRE("Sinistre / Accident"),
    AUTRE("Autre cas de solidarité");

    private final String libelle;

    TypeEvenementSecours(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }
}
