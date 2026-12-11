package com.njangi.engagement.saas.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "facture_abonnement", schema = "engagement")
public class FactureAbonnement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "abonnement_id", nullable = false)
    private UUID abonnementId;

    @Column(name = "groupe_id", nullable = false)
    private UUID groupeId;

    @Column(name = "groupe_nom", length = 200)
    private String groupeNom;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan_code", nullable = false, length = 30)
    private CodeForfait planCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "cycle", nullable = false, length = 20)
    private CycleFacturation cycle;

    @Column(name = "montant_xaf", nullable = false, precision = 15, scale = 0)
    private BigDecimal montantXaf = BigDecimal.ZERO;

    @Column(name = "mode_paiement", nullable = false, length = 40)
    private String modePaiement = "MTN_MOMO";

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 30)
    private StatutFactureSaas statut = StatutFactureSaas.EN_ATTENTE;

    @Column(name = "reference", nullable = false, unique = true, length = 80)
    private String reference;

    @Column(name = "reference_externe", length = 120)
    private String referenceExterne;

    @Column(name = "payeur_id")
    private UUID payeurId;

    @Column(name = "valide_par")
    private UUID validePar;

    @Column(name = "date_emission", nullable = false)
    private LocalDateTime dateEmission;

    @Column(name = "date_paiement")
    private LocalDateTime datePaiement;

    @PrePersist
    protected void onCreate() {
        if (dateEmission == null) {
            dateEmission = LocalDateTime.now();
        }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getAbonnementId() { return abonnementId; }
    public void setAbonnementId(UUID abonnementId) { this.abonnementId = abonnementId; }
    public UUID getGroupeId() { return groupeId; }
    public void setGroupeId(UUID groupeId) { this.groupeId = groupeId; }
    public String getGroupeNom() { return groupeNom; }
    public void setGroupeNom(String groupeNom) { this.groupeNom = groupeNom; }
    public CodeForfait getPlanCode() { return planCode; }
    public void setPlanCode(CodeForfait planCode) { this.planCode = planCode; }
    public CycleFacturation getCycle() { return cycle; }
    public void setCycle(CycleFacturation cycle) { this.cycle = cycle; }
    public BigDecimal getMontantXaf() { return montantXaf; }
    public void setMontantXaf(BigDecimal montantXaf) { this.montantXaf = montantXaf; }
    public String getModePaiement() { return modePaiement; }
    public void setModePaiement(String modePaiement) { this.modePaiement = modePaiement; }
    public StatutFactureSaas getStatut() { return statut; }
    public void setStatut(StatutFactureSaas statut) { this.statut = statut; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getReferenceExterne() { return referenceExterne; }
    public void setReferenceExterne(String referenceExterne) { this.referenceExterne = referenceExterne; }
    public UUID getPayeurId() { return payeurId; }
    public void setPayeurId(UUID payeurId) { this.payeurId = payeurId; }
    public UUID getValidePar() { return validePar; }
    public void setValidePar(UUID validePar) { this.validePar = validePar; }
    public LocalDateTime getDateEmission() { return dateEmission; }
    public void setDateEmission(LocalDateTime dateEmission) { this.dateEmission = dateEmission; }
    public LocalDateTime getDatePaiement() { return datePaiement; }
    public void setDatePaiement(LocalDateTime datePaiement) { this.datePaiement = datePaiement; }
}
