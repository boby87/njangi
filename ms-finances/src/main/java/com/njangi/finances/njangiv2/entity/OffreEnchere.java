package com.njangi.finances.njangiv2.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "offre_enchere", schema = "finances")
public class OffreEnchere {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "enchere_id", nullable = false)
    private UUID enchereId;

    @Column(name = "membre_id", nullable = false)
    private UUID membreId;

    @Column(name = "membre_nom", nullable = false, length = 160)
    private String membreNom;

    @Column(name = "montant_offre_xaf", nullable = false, precision = 15, scale = 2)
    private BigDecimal montantOffreXaf;

    @Column(name = "date_offre", nullable = false)
    private LocalDateTime dateOffre = LocalDateTime.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getEnchereId() { return enchereId; }
    public void setEnchereId(UUID enchereId) { this.enchereId = enchereId; }
    public UUID getMembreId() { return membreId; }
    public void setMembreId(UUID membreId) { this.membreId = membreId; }
    public String getMembreNom() { return membreNom; }
    public void setMembreNom(String membreNom) { this.membreNom = membreNom; }
    public BigDecimal getMontantOffreXaf() { return montantOffreXaf; }
    public void setMontantOffreXaf(BigDecimal montantOffreXaf) { this.montantOffreXaf = montantOffreXaf; }
    public LocalDateTime getDateOffre() { return dateOffre; }
    public void setDateOffre(LocalDateTime dateOffre) { this.dateOffre = dateOffre; }
}
