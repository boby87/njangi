package com.njangi.finances.secours.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "aide_secours", schema = "finances")
public class AideSecours {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "groupe_id", nullable = false)
    private UUID groupeId;

    @Column(name = "session_id")
    private UUID sessionId;

    @Column(name = "beneficiaire_id", nullable = false)
    private UUID beneficiaireId;

    @Column(name = "beneficiaire_nom", nullable = false, length = 160)
    private String beneficiaireNom;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_evenement", nullable = false, length = 40)
    private TypeEvenementSecours typeEvenement;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "montant_demande_xaf", nullable = false, precision = 15, scale = 0)
    private BigDecimal montantDemandeXaf;

    @Column(name = "montant_accorde_xaf", precision = 15, scale = 0)
    private BigDecimal montantAccordeXaf;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 30)
    private StatutAideSecours statut = StatutAideSecours.DEMANDEE;

    @Column(name = "justificatif_url", length = 500)
    private String justificatifUrl;

    @Column(name = "mode_versement", length = 40)
    private String modeVersement;

    @Column(name = "reference_versement", length = 120)
    private String referenceVersement;

    @Column(name = "motif_decision", columnDefinition = "TEXT")
    private String motifDecision;

    @Column(name = "date_evenement")
    private LocalDate dateEvenement;

    @Column(name = "demandee_par_id")
    private UUID demandeeParId;

    @Column(name = "approuvee_par_id")
    private UUID approuveeParId;

    @Column(name = "versee_par_id")
    private UUID verseeParId;

    @Column(name = "date_approbation")
    private LocalDateTime dateApprobation;

    @Column(name = "date_versement")
    private LocalDateTime dateVersement;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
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
    public UUID getSessionId() { return sessionId; }
    public void setSessionId(UUID sessionId) { this.sessionId = sessionId; }
    public UUID getBeneficiaireId() { return beneficiaireId; }
    public void setBeneficiaireId(UUID beneficiaireId) { this.beneficiaireId = beneficiaireId; }
    public String getBeneficiaireNom() { return beneficiaireNom; }
    public void setBeneficiaireNom(String beneficiaireNom) { this.beneficiaireNom = beneficiaireNom; }
    public TypeEvenementSecours getTypeEvenement() { return typeEvenement; }
    public void setTypeEvenement(TypeEvenementSecours typeEvenement) { this.typeEvenement = typeEvenement; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getMontantDemandeXaf() { return montantDemandeXaf; }
    public void setMontantDemandeXaf(BigDecimal montantDemandeXaf) { this.montantDemandeXaf = montantDemandeXaf; }
    public BigDecimal getMontantAccordeXaf() { return montantAccordeXaf; }
    public void setMontantAccordeXaf(BigDecimal montantAccordeXaf) { this.montantAccordeXaf = montantAccordeXaf; }
    public StatutAideSecours getStatut() { return statut; }
    public void setStatut(StatutAideSecours statut) { this.statut = statut; }
    public String getJustificatifUrl() { return justificatifUrl; }
    public void setJustificatifUrl(String justificatifUrl) { this.justificatifUrl = justificatifUrl; }
    public String getModeVersement() { return modeVersement; }
    public void setModeVersement(String modeVersement) { this.modeVersement = modeVersement; }
    public String getReferenceVersement() { return referenceVersement; }
    public void setReferenceVersement(String referenceVersement) { this.referenceVersement = referenceVersement; }
    public String getMotifDecision() { return motifDecision; }
    public void setMotifDecision(String motifDecision) { this.motifDecision = motifDecision; }
    public LocalDate getDateEvenement() { return dateEvenement; }
    public void setDateEvenement(LocalDate dateEvenement) { this.dateEvenement = dateEvenement; }
    public UUID getDemandeeParId() { return demandeeParId; }
    public void setDemandeeParId(UUID demandeeParId) { this.demandeeParId = demandeeParId; }
    public UUID getApprouveeParId() { return approuveeParId; }
    public void setApprouveeParId(UUID approuveeParId) { this.approuveeParId = approuveeParId; }
    public UUID getVerseeParId() { return verseeParId; }
    public void setVerseeParId(UUID verseeParId) { this.verseeParId = verseeParId; }
    public LocalDateTime getDateApprobation() { return dateApprobation; }
    public void setDateApprobation(LocalDateTime dateApprobation) { this.dateApprobation = dateApprobation; }
    public LocalDateTime getDateVersement() { return dateVersement; }
    public void setDateVersement(LocalDateTime dateVersement) { this.dateVersement = dateVersement; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
