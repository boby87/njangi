package com.njangi.gouvernance.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "activite_groupe", schema = "gouvernance")
public class ActiviteGroupe {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "groupe_id", nullable = false)
    private UUID groupeId;

    @Column(name = "titre", nullable = false, length = 200)
    private String titre;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "categorie", nullable = false, length = 40)
    private CategorieActivite categorie = CategorieActivite.SEANCE;

    @Column(name = "date_evenement", nullable = false)
    private LocalDate dateEvenement;

    @Column(name = "lieu", length = 200)
    private String lieu;

    @Enumerated(EnumType.STRING)
    @Column(name = "visibilite", nullable = false, length = 20)
    private VisibiliteActivite visibilite = VisibiliteActivite.PUBLIC;

    @Column(name = "video_externe_url", length = 500)
    private String videoExterneUrl;

    @Column(name = "auteur_id")
    private UUID auteurId;

    @Column(name = "auteur_nom", nullable = false, length = 160)
    private String auteurNom;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.categorie == null) {
            this.categorie = CategorieActivite.SEANCE;
        }
        if (this.visibilite == null) {
            this.visibilite = VisibiliteActivite.PUBLIC;
        }
        if (this.dateEvenement == null) {
            this.dateEvenement = LocalDate.now();
        }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getGroupeId() { return groupeId; }
    public void setGroupeId(UUID groupeId) { this.groupeId = groupeId; }
    public String getTitre() { return titre; }
    public void setTitre(String titre) { this.titre = titre; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public CategorieActivite getCategorie() { return categorie; }
    public void setCategorie(CategorieActivite categorie) { this.categorie = categorie; }
    public LocalDate getDateEvenement() { return dateEvenement; }
    public void setDateEvenement(LocalDate dateEvenement) { this.dateEvenement = dateEvenement; }
    public String getLieu() { return lieu; }
    public void setLieu(String lieu) { this.lieu = lieu; }
    public VisibiliteActivite getVisibilite() { return visibilite; }
    public void setVisibilite(VisibiliteActivite visibilite) { this.visibilite = visibilite; }
    public String getVideoExterneUrl() { return videoExterneUrl; }
    public void setVideoExterneUrl(String videoExterneUrl) { this.videoExterneUrl = videoExterneUrl; }
    public UUID getAuteurId() { return auteurId; }
    public void setAuteurId(UUID auteurId) { this.auteurId = auteurId; }
    public String getAuteurNom() { return auteurNom; }
    public void setAuteurNom(String auteurNom) { this.auteurNom = auteurNom; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
