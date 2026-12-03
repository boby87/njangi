package com.njangi.identite.infrastructure.adapter.out.persistence.entity;

import com.njangi.identite.domain.model.StatutUtilisateur;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "utilisateurs", schema = "identite")
public class UtilisateurJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(unique = true, length = 30)
    private String telephone;

    @Column(unique = true, length = 255)
    private String email;

    @Column(name = "mot_de_passe_hash", length = 255)
    private String motDePasseHash;

    @Column(length = 100)
    private String nom;

    @Column(length = 100)
    private String prenom;

    @Column(name = "photo_url", length = 500)
    private String photoUrl;

    @Column(length = 100)
    private String ville;

    @Column(length = 100)
    private String pays;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatutUtilisateur statut;

    @Column(name = "provider_auth", nullable = false, length = 30)
    private String providerAuth = "LOCAL";

    @Column(name = "provider_id", length = 255)
    private String providerId;

    @Column(name = "cgu_acceptees_le")
    private LocalDateTime cguAccepteesLe;

    @Column(name = "version_cgu", length = 20)
    private String versionCgu = "2026.1";

    @Column(name = "anonymise_le")
    private LocalDateTime anonymiseLe;

    @Column(name = "cree_le", nullable = false, updatable = false)
    private LocalDateTime creeLe;

    @Column(name = "modifie_le")
    private LocalDateTime modifieLe;

    public UtilisateurJpaEntity() {
    }

    @PrePersist
    protected void onCreate() {
        if (this.creeLe == null) {
            this.creeLe = LocalDateTime.now();
        }
        if (this.statut == null) {
            this.statut = StatutUtilisateur.EN_ATTENTE_VERIFICATION;
        }
        if (this.providerAuth == null) {
            this.providerAuth = "LOCAL";
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.modifieLe = LocalDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getTelephone() {
        return telephone;
    }

    public void setTelephone(String telephone) {
        this.telephone = telephone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getMotDePasseHash() {
        return motDePasseHash;
    }

    public void setMotDePasseHash(String motDePasseHash) {
        this.motDePasseHash = motDePasseHash;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getPrenom() {
        return prenom;
    }

    public void setPrenom(String prenom) {
        this.prenom = prenom;
    }

    public String getPhotoUrl() {
        return photoUrl;
    }

    public void setPhotoUrl(String photoUrl) {
        this.photoUrl = photoUrl;
    }

    public String getVille() {
        return ville;
    }

    public void setVille(String ville) {
        this.ville = ville;
    }

    public String getPays() {
        return pays;
    }

    public void setPays(String pays) {
        this.pays = pays;
    }

    public StatutUtilisateur getStatut() {
        return statut;
    }

    public void setStatut(StatutUtilisateur statut) {
        this.statut = statut;
    }

    public String getProviderAuth() {
        return providerAuth;
    }

    public LocalDateTime getCguAccepteesLe() {
        return cguAccepteesLe;
    }

    public void setCguAccepteesLe(LocalDateTime cguAccepteesLe) {
        this.cguAccepteesLe = cguAccepteesLe;
    }

    public String getVersionCgu() {
        return versionCgu;
    }

    public void setVersionCgu(String versionCgu) {
        this.versionCgu = versionCgu;
    }

    public LocalDateTime getAnonymiseLe() {
        return anonymiseLe;
    }

    public void setAnonymiseLe(LocalDateTime anonymiseLe) {
        this.anonymiseLe = anonymiseLe;
    }

    public void setProviderAuth(String providerAuth) {
        this.providerAuth = providerAuth;
    }

    public String getProviderId() {
        return providerId;
    }

    public void setProviderId(String providerId) {
        this.providerId = providerId;
    }

    public LocalDateTime getCreeLe() {
        return creeLe;
    }

    public void setCreeLe(LocalDateTime creeLe) {
        this.creeLe = creeLe;
    }

    public LocalDateTime getModifieLe() {
        return modifieLe;
    }

    public void setModifieLe(LocalDateTime modifieLe) {
        this.modifieLe = modifieLe;
    }
}
