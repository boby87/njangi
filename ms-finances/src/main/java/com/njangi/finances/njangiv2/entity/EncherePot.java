package com.njangi.finances.njangiv2.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "enchere_pot", schema = "finances")
public class EncherePot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "groupe_id", nullable = false)
    private UUID groupeId;

    @Column(name = "session_id")
    private UUID sessionId;

    @Column(name = "reunion_id")
    private UUID reunionId;

    @Column(name = "libelle", nullable = false, length = 180)
    private String libelle;

    @Column(name = "montant_pot_xaf", nullable = false, precision = 15, scale = 2)
    private BigDecimal montantPotXaf;

    @Column(name = "mise_minimale_xaf", nullable = false, precision = 15, scale = 2)
    private BigDecimal miseMinimaleXaf = BigDecimal.ZERO;

    @Column(name = "meilleure_offre_xaf", nullable = false, precision = 15, scale = 2)
    private BigDecimal meilleureOffreXaf = BigDecimal.ZERO;

    @Column(name = "meilleur_encherisseur_id")
    private UUID meilleurEncherisseurId;

    @Column(name = "meilleur_encherisseur_nom", length = 160)
    private String meilleurEncherisseurNom;

    @Column(name = "montant_net_gagnant_xaf", precision = 15, scale = 2)
    private BigDecimal montantNetGagnantXaf;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 25)
    private StatutEnchere statut = StatutEnchere.OUVERTE;

    @Column(name = "ouverte_le", nullable = false)
    private LocalDateTime ouverteLe = LocalDateTime.now();

    @Column(name = "cloturee_le")
    private LocalDateTime clotureeLe;

    @Column(name = "ouverte_par_id")
    private UUID ouverteParId;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getGroupeId() { return groupeId; }
    public void setGroupeId(UUID groupeId) { this.groupeId = groupeId; }
    public UUID getSessionId() { return sessionId; }
    public void setSessionId(UUID sessionId) { this.sessionId = sessionId; }
    public UUID getReunionId() { return reunionId; }
    public void setReunionId(UUID reunionId) { this.reunionId = reunionId; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public BigDecimal getMontantPotXaf() { return montantPotXaf; }
    public void setMontantPotXaf(BigDecimal montantPotXaf) { this.montantPotXaf = montantPotXaf; }
    public BigDecimal getMiseMinimaleXaf() { return miseMinimaleXaf; }
    public void setMiseMinimaleXaf(BigDecimal miseMinimaleXaf) { this.miseMinimaleXaf = miseMinimaleXaf; }
    public BigDecimal getMeilleureOffreXaf() { return meilleureOffreXaf; }
    public void setMeilleureOffreXaf(BigDecimal meilleureOffreXaf) { this.meilleureOffreXaf = meilleureOffreXaf; }
    public UUID getMeilleurEncherisseurId() { return meilleurEncherisseurId; }
    public void setMeilleurEncherisseurId(UUID meilleurEncherisseurId) { this.meilleurEncherisseurId = meilleurEncherisseurId; }
    public String getMeilleurEncherisseurNom() { return meilleurEncherisseurNom; }
    public void setMeilleurEncherisseurNom(String meilleurEncherisseurNom) { this.meilleurEncherisseurNom = meilleurEncherisseurNom; }
    public BigDecimal getMontantNetGagnantXaf() { return montantNetGagnantXaf; }
    public void setMontantNetGagnantXaf(BigDecimal montantNetGagnantXaf) { this.montantNetGagnantXaf = montantNetGagnantXaf; }
    public StatutEnchere getStatut() { return statut; }
    public void setStatut(StatutEnchere statut) { this.statut = statut; }
    public LocalDateTime getOuverteLe() { return ouverteLe; }
    public void setOuverteLe(LocalDateTime ouverteLe) { this.ouverteLe = ouverteLe; }
    public LocalDateTime getClotureeLe() { return clotureeLe; }
    public void setClotureeLe(LocalDateTime clotureeLe) { this.clotureeLe = clotureeLe; }
    public UUID getOuverteParId() { return ouverteParId; }
    public void setOuverteParId(UUID ouverteParId) { this.ouverteParId = ouverteParId; }
}
