package com.njangi.engagement.notification.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "appareil_push", schema = "engagement")
public class AppareilPush {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "utilisateur_id", nullable = false)
    private UUID utilisateurId;

    @Enumerated(EnumType.STRING)
    @Column(name = "plateforme", nullable = false, length = 20)
    private PlateformePush plateforme = PlateformePush.WEB;

    @Column(name = "token_fcm", nullable = false, length = 512)
    private String tokenFcm;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(name = "actif", nullable = false)
    private boolean actif = true;

    @Column(name = "cree_le", nullable = false, updatable = false)
    private LocalDateTime creeLe;

    @Column(name = "dernier_usage_le", nullable = false)
    private LocalDateTime dernierUsageLe;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.creeLe == null) {
            this.creeLe = now;
        }
        if (this.dernierUsageLe == null) {
            this.dernierUsageLe = now;
        }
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

    public PlateformePush getPlateforme() {
        return plateforme;
    }

    public void setPlateforme(PlateformePush plateforme) {
        this.plateforme = plateforme;
    }

    public String getTokenFcm() {
        return tokenFcm;
    }

    public void setTokenFcm(String tokenFcm) {
        this.tokenFcm = tokenFcm;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public boolean isActif() {
        return actif;
    }

    public void setActif(boolean actif) {
        this.actif = actif;
    }

    public LocalDateTime getCreeLe() {
        return creeLe;
    }

    public void setCreeLe(LocalDateTime creeLe) {
        this.creeLe = creeLe;
    }

    public LocalDateTime getDernierUsageLe() {
        return dernierUsageLe;
    }

    public void setDernierUsageLe(LocalDateTime dernierUsageLe) {
        this.dernierUsageLe = dernierUsageLe;
    }
}
