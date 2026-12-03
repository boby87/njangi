package com.njangi.engagement.audit.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "audit_log", schema = "engagement")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "source_service", nullable = false, length = 80)
    private String sourceService;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "groupe_id")
    private UUID groupeId;

    @Column(name = "acteur_id")
    private UUID acteurId;

    @Column(name = "entite_type", length = 80)
    private String entiteType;

    @Column(name = "entite_id", length = 100)
    private String entiteId;

    @Column(name = "resume", nullable = false, length = 500)
    private String resume;

    @Column(name = "payload_json", columnDefinition = "TEXT")
    private String payloadJson;

    @Column(name = "hash_precedent", nullable = false, length = 64)
    private String hashPrecedent;

    @Column(name = "hash_entree", nullable = false, unique = true, length = 64)
    private String hashEntree;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public AuditLog() {
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.occurredAt == null) {
            this.occurredAt = this.createdAt;
        }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getEventId() { return eventId; }
    public void setEventId(UUID eventId) { this.eventId = eventId; }

    public String getSourceService() { return sourceService; }
    public void setSourceService(String sourceService) { this.sourceService = sourceService; }

    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }

    public UUID getGroupeId() { return groupeId; }
    public void setGroupeId(UUID groupeId) { this.groupeId = groupeId; }

    public UUID getActeurId() { return acteurId; }
    public void setActeurId(UUID acteurId) { this.acteurId = acteurId; }

    public String getEntiteType() { return entiteType; }
    public void setEntiteType(String entiteType) { this.entiteType = entiteType; }

    public String getEntiteId() { return entiteId; }
    public void setEntiteId(String entiteId) { this.entiteId = entiteId; }

    public String getResume() { return resume; }
    public void setResume(String resume) { this.resume = resume; }

    public String getPayloadJson() { return payloadJson; }
    public void setPayloadJson(String payloadJson) { this.payloadJson = payloadJson; }

    public String getHashPrecedent() { return hashPrecedent; }
    public void setHashPrecedent(String hashPrecedent) { this.hashPrecedent = hashPrecedent; }

    public String getHashEntree() { return hashEntree; }
    public void setHashEntree(String hashEntree) { this.hashEntree = hashEntree; }

    public LocalDateTime getOccurredAt() { return occurredAt; }
    public void setOccurredAt(LocalDateTime occurredAt) { this.occurredAt = occurredAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
