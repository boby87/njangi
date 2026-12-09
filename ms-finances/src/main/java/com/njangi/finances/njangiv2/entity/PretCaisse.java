package com.njangi.finances.njangiv2.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "pret_caisse", schema = "finances")
public class PretCaisse {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "groupe_id", nullable = false)
    private UUID groupeId;

    @Column(name = "session_id")
    private UUID sessionId;

    @Column(name = "emprunteur_id", nullable = false)
    private UUID emprunteurId;

    @Column(name = "emprunteur_nom", nullable = false, length = 160)
    private String emprunteurNom;

    @Column(name = "garant_nom", length = 160)
    private String garantNom;

    @Column(name = "montant_principal_xaf", nullable = false, precision = 15, scale = 2)
    private BigDecimal montantPrincipalXaf;

    @Column(name = "taux_interet_mensuel", nullable = false, precision = 5, scale = 2)
    private BigDecimal tauxInteretMensuel = new BigDecimal("5.00");

    @Column(name = "duree_mois", nullable = false)
    private int dureeMois = 1;

    @Column(name = "montant_interets_xaf", nullable = false, precision = 15, scale = 2)
    private BigDecimal montantInteretsXaf = BigDecimal.ZERO;

    @Column(name = "montant_total_du_xaf", nullable = false, precision = 15, scale = 2)
    private BigDecimal montantTotalDuXaf;

    @Column(name = "montant_rembourse_xaf", nullable = false, precision = 15, scale = 2)
    private BigDecimal montantRembourseXaf = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 30)
    private StatutPret statut = StatutPret.ACTIF;

    @Column(name = "date_octroi", nullable = false)
    private LocalDate dateOctroi = LocalDate.now();

    @Column(name = "date_echeance", nullable = false)
    private LocalDate dateEcheance;

    @Column(name = "date_solde")
    private LocalDate dateSolde;

    @Column(name = "motif", length = 300)
    private String motif;

    @Column(name = "accorde_par_id")
    private UUID accordeParId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getGroupeId() { return groupeId; }
    public void setGroupeId(UUID groupeId) { this.groupeId = groupeId; }
    public UUID getSessionId() { return sessionId; }
    public void setSessionId(UUID sessionId) { this.sessionId = sessionId; }
    public UUID getEmprunteurId() { return emprunteurId; }
    public void setEmprunteurId(UUID emprunteurId) { this.emprunteurId = emprunteurId; }
    public String getEmprunteurNom() { return emprunteurNom; }
    public void setEmprunteurNom(String emprunteurNom) { this.emprunteurNom = emprunteurNom; }
    public String getGarantNom() { return garantNom; }
    public void setGarantNom(String garantNom) { this.garantNom = garantNom; }
    public BigDecimal getMontantPrincipalXaf() { return montantPrincipalXaf; }
    public void setMontantPrincipalXaf(BigDecimal montantPrincipalXaf) { this.montantPrincipalXaf = montantPrincipalXaf; }
    public BigDecimal getTauxInteretMensuel() { return tauxInteretMensuel; }
    public void setTauxInteretMensuel(BigDecimal tauxInteretMensuel) { this.tauxInteretMensuel = tauxInteretMensuel; }
    public int getDureeMois() { return dureeMois; }
    public void setDureeMois(int dureeMois) { this.dureeMois = dureeMois; }
    public BigDecimal getMontantInteretsXaf() { return montantInteretsXaf; }
    public void setMontantInteretsXaf(BigDecimal montantInteretsXaf) { this.montantInteretsXaf = montantInteretsXaf; }
    public BigDecimal getMontantTotalDuXaf() { return montantTotalDuXaf; }
    public void setMontantTotalDuXaf(BigDecimal montantTotalDuXaf) { this.montantTotalDuXaf = montantTotalDuXaf; }
    public BigDecimal getMontantRembourseXaf() { return montantRembourseXaf; }
    public void setMontantRembourseXaf(BigDecimal montantRembourseXaf) { this.montantRembourseXaf = montantRembourseXaf; }
    public StatutPret getStatut() { return statut; }
    public void setStatut(StatutPret statut) { this.statut = statut; }
    public LocalDate getDateOctroi() { return dateOctroi; }
    public void setDateOctroi(LocalDate dateOctroi) { this.dateOctroi = dateOctroi; }
    public LocalDate getDateEcheance() { return dateEcheance; }
    public void setDateEcheance(LocalDate dateEcheance) { this.dateEcheance = dateEcheance; }
    public LocalDate getDateSolde() { return dateSolde; }
    public void setDateSolde(LocalDate dateSolde) { this.dateSolde = dateSolde; }
    public String getMotif() { return motif; }
    public void setMotif(String motif) { this.motif = motif; }
    public UUID getAccordeParId() { return accordeParId; }
    public void setAccordeParId(UUID accordeParId) { this.accordeParId = accordeParId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
