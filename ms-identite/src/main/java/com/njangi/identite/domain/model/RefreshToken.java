package com.njangi.identite.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Modèle de domaine pur (sans dépendance Spring/JPA) représentant un Refresh Token rotatif (F-02d).
 * Seul l'empreinte SHA-256 du jeton est conservée en base.
 */
public class RefreshToken {

    private UUID id;
    private UUID utilisateurId;
    private String tokenHash;
    private LocalDateTime expireLe;
    private boolean revoque;
    private LocalDateTime creeLe;
    private LocalDateTime utiliseLe;

    public RefreshToken() {
    }

    public RefreshToken(UUID utilisateurId, String tokenHash, LocalDateTime expireLe) {
        this.utilisateurId = utilisateurId;
        this.tokenHash = tokenHash;
        this.expireLe = expireLe;
        this.revoque = false;
        this.creeLe = LocalDateTime.now();
    }

    public boolean isExpire() {
        return expireLe != null && LocalDateTime.now().isAfter(expireLe);
    }

    public boolean isValide() {
        return !revoque && !isExpire();
    }

    public void revoquerEtMarquerUtilise() {
        this.revoque = true;
        this.utiliseLe = LocalDateTime.now();
    }

    public void revoquer() {
        this.revoque = true;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getUtilisateurId() {
        return utilisateurId;
    }

    public void setUtilisateurId(UUID utilisateurId) {
        this.utilisateurId = utilisateurId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    public LocalDateTime getExpireLe() {
        return expireLe;
    }

    public void setExpireLe(LocalDateTime expireLe) {
        this.expireLe = expireLe;
    }

    public boolean isRevoque() {
        return revoque;
    }

    public void setRevoque(boolean revoque) {
        this.revoque = revoque;
    }

    public LocalDateTime getCreeLe() {
        return creeLe;
    }

    public void setCreeLe(LocalDateTime creeLe) {
        this.creeLe = creeLe;
    }

    public LocalDateTime getUtiliseLe() {
        return utiliseLe;
    }

    public void setUtiliseLe(LocalDateTime utiliseLe) {
        this.utiliseLe = utiliseLe;
    }
}
