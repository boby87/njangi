package com.njangi.gouvernance.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "message_groupe", schema = "gouvernance")
public class MessageGroupe {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "groupe_id", nullable = false)
    private UUID groupeId;

    @Column(name = "auteur_id", nullable = false)
    private UUID auteurId;

    @Column(name = "auteur_nom", nullable = false, length = 200)
    private String auteurNom;

    @Enumerated(EnumType.STRING)
    @Column(name = "auteur_role", nullable = false, length = 50)
    private RoleMembre auteurRole = RoleMembre.MEMBRE;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_message", nullable = false, length = 30)
    private TypeMessageGroupe typeMessage = TypeMessageGroupe.TEXTE;

    @Column(name = "contenu", nullable = false, columnDefinition = "TEXT")
    private String contenu;

    @Column(name = "piece_jointe_url", columnDefinition = "TEXT")
    private String pieceJointeUrl;

    @Column(name = "piece_jointe_nom", length = 255)
    private String pieceJointeNom;

    @Column(name = "est_epingle", nullable = false)
    private boolean estEpingle = false;

    @Column(name = "supprime", nullable = false)
    private boolean supprime = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getGroupeId() {
        return groupeId;
    }

    public void setGroupeId(UUID groupeId) {
        this.groupeId = groupeId;
    }

    public UUID getAuteurId() {
        return auteurId;
    }

    public void setAuteurId(UUID auteurId) {
        this.auteurId = auteurId;
    }

    public String getAuteurNom() {
        return auteurNom;
    }

    public void setAuteurNom(String auteurNom) {
        this.auteurNom = auteurNom;
    }

    public RoleMembre getAuteurRole() {
        return auteurRole;
    }

    public void setAuteurRole(RoleMembre auteurRole) {
        this.auteurRole = auteurRole;
    }

    public TypeMessageGroupe getTypeMessage() {
        return typeMessage;
    }

    public void setTypeMessage(TypeMessageGroupe typeMessage) {
        this.typeMessage = typeMessage;
    }

    public String getContenu() {
        return contenu;
    }

    public void setContenu(String contenu) {
        this.contenu = contenu;
    }

    public String getPieceJointeUrl() {
        return pieceJointeUrl;
    }

    public void setPieceJointeUrl(String pieceJointeUrl) {
        this.pieceJointeUrl = pieceJointeUrl;
    }

    public String getPieceJointeNom() {
        return pieceJointeNom;
    }

    public void setPieceJointeNom(String pieceJointeNom) {
        this.pieceJointeNom = pieceJointeNom;
    }

    public boolean isEstEpingle() {
        return estEpingle;
    }

    public void setEstEpingle(boolean estEpingle) {
        this.estEpingle = estEpingle;
    }

    public boolean isSupprime() {
        return supprime;
    }

    public void setSupprime(boolean supprime) {
        this.supprime = supprime;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
