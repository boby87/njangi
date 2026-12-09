package com.njangi.gouvernance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "media_activite", schema = "gouvernance")
public class MediaActivite {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "activite_id", nullable = false)
    private UUID activiteId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_media", nullable = false, length = 20)
    private TypeMediaActivite typeMedia;

    @Column(name = "nom_fichier", nullable = false, length = 255)
    private String nomFichier;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "taille_octets", nullable = false)
    private long tailleOctets;

    @Column(name = "chemin_relatif", nullable = false, length = 500)
    private String cheminRelatif;

    @Column(name = "legende", length = 300)
    private String legende;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getActiviteId() { return activiteId; }
    public void setActiviteId(UUID activiteId) { this.activiteId = activiteId; }
    public TypeMediaActivite getTypeMedia() { return typeMedia; }
    public void setTypeMedia(TypeMediaActivite typeMedia) { this.typeMedia = typeMedia; }
    public String getNomFichier() { return nomFichier; }
    public void setNomFichier(String nomFichier) { this.nomFichier = nomFichier; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public long getTailleOctets() { return tailleOctets; }
    public void setTailleOctets(long tailleOctets) { this.tailleOctets = tailleOctets; }
    public String getCheminRelatif() { return cheminRelatif; }
    public void setCheminRelatif(String cheminRelatif) { this.cheminRelatif = cheminRelatif; }
    public String getLegende() { return legende; }
    public void setLegende(String legende) { this.legende = legende; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
