package com.njangi.gouvernance.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "sondage_groupe", schema = "gouvernance")
public class SondageGroupe {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "groupe_id", nullable = false)
    private UUID groupeId;

    @Column(name = "titre", nullable = false, length = 200)
    private String titre;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "options_texte", nullable = false, columnDefinition = "TEXT")
    private String optionsTexte;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 30)
    private StatutSondage statut = StatutSondage.OUVERT;

    @Column(name = "cree_par_id")
    private UUID creeParId;

    @Column(name = "cree_par_nom", length = 160)
    private String creeParNom;

    @Column(name = "date_echeance")
    private LocalDate dateEcheance;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "cloture_le")
    private LocalDateTime clotureLe;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.statut == null) {
            this.statut = StatutSondage.OUVERT;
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
    public String getOptionsTexte() { return optionsTexte; }
    public void setOptionsTexte(String optionsTexte) { this.optionsTexte = optionsTexte; }
    public StatutSondage getStatut() { return statut; }
    public void setStatut(StatutSondage statut) { this.statut = statut; }
    public UUID getCreeParId() { return creeParId; }
    public void setCreeParId(UUID creeParId) { this.creeParId = creeParId; }
    public String getCreeParNom() { return creeParNom; }
    public void setCreeParNom(String creeParNom) { this.creeParNom = creeParNom; }
    public LocalDate getDateEcheance() { return dateEcheance; }
    public void setDateEcheance(LocalDate dateEcheance) { this.dateEcheance = dateEcheance; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getClotureLe() { return clotureLe; }
    public void setClotureLe(LocalDateTime clotureLe) { this.clotureLe = clotureLe; }
}
