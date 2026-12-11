package com.njangi.engagement.saas.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "abonnement_groupe", schema = "engagement")
public class AbonnementGroupe {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "groupe_id", nullable = false, unique = true)
    private UUID groupeId;

    @Column(name = "groupe_nom", length = 200)
    private String groupeNom;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan_code", nullable = false, length = 30)
    private CodeForfait planCode = CodeForfait.GRATUIT;

    @Enumerated(EnumType.STRING)
    @Column(name = "cycle", nullable = false, length = 20)
    private CycleFacturation cycle = CycleFacturation.MENSUEL;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 30)
    private StatutAbonnement statut = StatutAbonnement.ACTIF;

    @Column(name = "prix_xaf", nullable = false, precision = 15, scale = 0)
    private BigDecimal prixXaf = BigDecimal.ZERO;

    @Column(name = "limite_membres", nullable = false)
    private Integer limiteMembres = 15;

    @Column(name = "date_debut", nullable = false)
    private LocalDateTime dateDebut;

    @Column(name = "date_fin")
    private LocalDateTime dateFin;

    @Column(name = "auto_renouvellement", nullable = false)
    private boolean autoRenouvellement = false;

    @Column(name = "reference_derniere_facture", length = 80)
    private String referenceDerniereFacture;

    @Column(name = "notes_admin", columnDefinition = "TEXT")
    private String notesAdmin;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (dateDebut == null) {
            dateDebut = now;
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getGroupeId() { return groupeId; }
    public void setGroupeId(UUID groupeId) { this.groupeId = groupeId; }
    public String getGroupeNom() { return groupeNom; }
    public void setGroupeNom(String groupeNom) { this.groupeNom = groupeNom; }
    public CodeForfait getPlanCode() { return planCode; }
    public void setPlanCode(CodeForfait planCode) { this.planCode = planCode; }
    public CycleFacturation getCycle() { return cycle; }
    public void setCycle(CycleFacturation cycle) { this.cycle = cycle; }
    public StatutAbonnement getStatut() { return statut; }
    public void setStatut(StatutAbonnement statut) { this.statut = statut; }
    public BigDecimal getPrixXaf() { return prixXaf; }
    public void setPrixXaf(BigDecimal prixXaf) { this.prixXaf = prixXaf; }
    public Integer getLimiteMembres() { return limiteMembres; }
    public void setLimiteMembres(Integer limiteMembres) { this.limiteMembres = limiteMembres; }
    public LocalDateTime getDateDebut() { return dateDebut; }
    public void setDateDebut(LocalDateTime dateDebut) { this.dateDebut = dateDebut; }
    public LocalDateTime getDateFin() { return dateFin; }
    public void setDateFin(LocalDateTime dateFin) { this.dateFin = dateFin; }
    public boolean isAutoRenouvellement() { return autoRenouvellement; }
    public void setAutoRenouvellement(boolean autoRenouvellement) { this.autoRenouvellement = autoRenouvellement; }
    public String getReferenceDerniereFacture() { return referenceDerniereFacture; }
    public void setReferenceDerniereFacture(String referenceDerniereFacture) { this.referenceDerniereFacture = referenceDerniereFacture; }
    public String getNotesAdmin() { return notesAdmin; }
    public void setNotesAdmin(String notesAdmin) { this.notesAdmin = notesAdmin; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
