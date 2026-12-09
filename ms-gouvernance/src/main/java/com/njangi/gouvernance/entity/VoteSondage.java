package com.njangi.gouvernance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "vote_sondage", schema = "gouvernance")
public class VoteSondage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "sondage_id", nullable = false)
    private UUID sondageId;

    @Column(name = "membre_id", nullable = false)
    private UUID membreId;

    @Column(name = "membre_nom", nullable = false, length = 160)
    private String membreNom;

    @Column(name = "option_index", nullable = false)
    private int optionIndex;

    @Column(name = "date_vote", nullable = false, updatable = false)
    private LocalDateTime dateVote;

    @PrePersist
    protected void onCreate() {
        if (this.dateVote == null) {
            this.dateVote = LocalDateTime.now();
        }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getSondageId() { return sondageId; }
    public void setSondageId(UUID sondageId) { this.sondageId = sondageId; }
    public UUID getMembreId() { return membreId; }
    public void setMembreId(UUID membreId) { this.membreId = membreId; }
    public String getMembreNom() { return membreNom; }
    public void setMembreNom(String membreNom) { this.membreNom = membreNom; }
    public int getOptionIndex() { return optionIndex; }
    public void setOptionIndex(int optionIndex) { this.optionIndex = optionIndex; }
    public LocalDateTime getDateVote() { return dateVote; }
    public void setDateVote(LocalDateTime dateVote) { this.dateVote = dateVote; }
}
