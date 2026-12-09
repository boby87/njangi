package com.njangi.finances.njangiv2.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "part_membre", schema = "finances")
public class PartMembre {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "groupe_id", nullable = false)
    private UUID groupeId;

    @Column(name = "session_id")
    private UUID sessionId;

    @Column(name = "membre_id", nullable = false)
    private UUID membreId;

    @Column(name = "membre_nom", nullable = false, length = 160)
    private String membreNom;

    @Column(name = "nombre_parts", nullable = false, precision = 4, scale = 2)
    private BigDecimal nombreParts = BigDecimal.ONE;

    @Column(name = "co_titulaire_nom", length = 160)
    private String coTitulaireNom;

    @Column(name = "observations", length = 300)
    private String observations;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getGroupeId() { return groupeId; }
    public void setGroupeId(UUID groupeId) { this.groupeId = groupeId; }
    public UUID getSessionId() { return sessionId; }
    public void setSessionId(UUID sessionId) { this.sessionId = sessionId; }
    public UUID getMembreId() { return membreId; }
    public void setMembreId(UUID membreId) { this.membreId = membreId; }
    public String getMembreNom() { return membreNom; }
    public void setMembreNom(String membreNom) { this.membreNom = membreNom; }
    public BigDecimal getNombreParts() { return nombreParts; }
    public void setNombreParts(BigDecimal nombreParts) { this.nombreParts = nombreParts; }
    public String getCoTitulaireNom() { return coTitulaireNom; }
    public void setCoTitulaireNom(String coTitulaireNom) { this.coTitulaireNom = coTitulaireNom; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
