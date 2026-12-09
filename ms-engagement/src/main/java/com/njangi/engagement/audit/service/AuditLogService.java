package com.njangi.engagement.audit.service;

import com.njangi.engagement.audit.dto.AuditIntegriteDto;
import com.njangi.engagement.audit.dto.AuditLogDto;
import com.njangi.engagement.audit.entity.AuditLog;
import com.njangi.engagement.audit.repository.AuditLogRepository;
import com.njangi.engagement.event.DomainEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Service de journalisation d'audit immuable chaîné SHA-256 (F-23c).
 * Chaque entrée est liée cryptographiquement à la précédente afin de rendre toute
 * altération détectable. Les secrets (OTP, mots de passe, jetons) sont masqués avant persistance.
 */
@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);
    static final String GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000";
    private static final DateTimeFormatter CANONICAL_TS_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "code", "codeotp", "otp", "motdepasse", "password", "token", "refreshtoken", "secret"
    );

    private final AuditLogRepository repository;
    private final ObjectMapper objectMapper;

    public AuditLogService(AuditLogRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public synchronized AuditLogDto enregistrerDepuisEvenement(DomainEvent event) {
        if (event == null || event.eventType() == null) {
            return null;
        }

        String hashPrecedent = repository.findTopByOrderByCreatedAtDescIdDesc()
                .map(AuditLog::getHashEntree)
                .orElse(GENESIS_HASH);

        Map<String, Object> sanitizedPayload = sanitizePayload(event.payload());
        String payloadJson = serializePayload(sanitizedPayload);
        LocalDateTime occurredAt = (event.occurredAt() != null
                ? LocalDateTime.ofInstant(event.occurredAt(), ZoneOffset.UTC)
                : LocalDateTime.now(ZoneOffset.UTC))
                .truncatedTo(ChronoUnit.SECONDS);

        String sourceService = event.sourceService() != null ? event.sourceService() : "njangi-platform";
        String resume = construireResume(event.eventType(), sanitizedPayload);
        String entiteType = resoudreEntiteType(event.eventType());
        String entiteId = resoudreEntiteId(event, sanitizedPayload);

        String hashEntree = calculerHashEntree(
                hashPrecedent,
                sourceService,
                event.eventType(),
                event.groupeId(),
                event.acteurId(),
                occurredAt,
                payloadJson
        );

        AuditLog entity = new AuditLog();
        entity.setEventId(event.eventId());
        entity.setSourceService(sourceService);
        entity.setEventType(event.eventType());
        entity.setGroupeId(event.groupeId());
        entity.setActeurId(event.acteurId());
        entity.setEntiteType(entiteType);
        entity.setEntiteId(entiteId);
        entity.setResume(resume);
        entity.setPayloadJson(payloadJson);
        entity.setHashPrecedent(hashPrecedent);
        entity.setHashEntree(hashEntree);
        entity.setOccurredAt(occurredAt);

        AuditLog saved = repository.save(entity);
        log.debug("Entrée d'audit immuable enregistrée : type={} hash={}...",
                saved.getEventType(), saved.getHashEntree().substring(0, 12));
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<AuditLogDto> listerParGroupe(UUID groupeId, String eventType, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        PageRequest pageable = PageRequest.of(0, safeLimit);
        List<AuditLog> entries = (eventType != null && !eventType.isBlank())
                ? repository.findByGroupeIdAndEventTypeOrderByOccurredAtDesc(groupeId, eventType.trim().toUpperCase(), pageable)
                : repository.findByGroupeIdOrderByOccurredAtDesc(groupeId, pageable);
        return entries.stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<AuditLogDto> listerRecents(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return repository.findAllByOrderByOccurredAtDesc(PageRequest.of(0, safeLimit))
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public AuditIntegriteDto verifierIntegriteChaine() {
        List<AuditLog> entries = repository.findAllByOrderByCreatedAtAscIdAsc();
        if (entries.isEmpty()) {
            return new AuditIntegriteDto(true, 0, GENESIS_HASH, GENESIS_HASH, null);
        }

        String expectedPrev = GENESIS_HASH;
        for (int i = 0; i < entries.size(); i++) {
            AuditLog entry = entries.get(i);
            if (!expectedPrev.equals(entry.getHashPrecedent())) {
                return new AuditIntegriteDto(
                        false,
                        entries.size(),
                        entries.get(0).getHashEntree(),
                        entries.get(entries.size() - 1).getHashEntree(),
                        "Rupture de chaîne détectée à l'entrée #" + (i + 1) + " (ID=" + entry.getId() + ")"
                );
            }
            String recalculated = calculerHashEntree(
                    entry.getHashPrecedent(),
                    entry.getSourceService(),
                    entry.getEventType(),
                    entry.getGroupeId(),
                    entry.getActeurId(),
                    entry.getOccurredAt(),
                    entry.getPayloadJson()
            );
            if (!recalculated.equals(entry.getHashEntree())) {
                return new AuditIntegriteDto(
                        false,
                        entries.size(),
                        entries.get(0).getHashEntree(),
                        entries.get(entries.size() - 1).getHashEntree(),
                        "Empreinte SHA-256 altérée détectée à l'entrée #" + (i + 1) + " (ID=" + entry.getId() + ")"
                );
            }
            expectedPrev = entry.getHashEntree();
        }

        return new AuditIntegriteDto(
                true,
                entries.size(),
                entries.get(0).getHashEntree(),
                entries.get(entries.size() - 1).getHashEntree(),
                null
        );
    }

    static String calculerHashEntree(
            String hashPrecedent,
            String sourceService,
            String eventType,
            UUID groupeId,
            UUID acteurId,
            LocalDateTime occurredAt,
            String payloadJson
    ) {
        String canonical = String.join("|",
                nullSafe(hashPrecedent),
                nullSafe(sourceService),
                nullSafe(eventType),
                groupeId != null ? groupeId.toString() : "",
                acteurId != null ? acteurId.toString() : "",
                occurredAt != null ? occurredAt.truncatedTo(ChronoUnit.SECONDS).format(CANONICAL_TS_FORMATTER) : "",
                nullSafe(payloadJson)
        );
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    private Map<String, Object> sanitizePayload(Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Object> clean = new TreeMap<>();
        payload.forEach((k, v) -> {
            if (k != null) {
                if (SENSITIVE_KEYS.contains(k.toLowerCase(Locale.ROOT))) {
                    clean.put(k, "***MASQUE***");
                } else {
                    clean.put(k, v);
                }
            }
        });
        return clean;
    }

    private String serializePayload(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private String construireResume(String eventType, Map<String, Object> payload) {
        String montant = payload.get("montant") != null ? payload.get("montant").toString()
                : (payload.get("montantNet") != null ? payload.get("montantNet").toString() : null);
        return switch (eventType) {
            case "PAIEMENT_VALIDE" -> "Paiement validé" + (montant != null ? " (" + montant + " XAF)" : "");
            case "PAIEMENT_REJETE" -> "Paiement rejeté" + (payload.get("motif") != null ? " : " + payload.get("motif") : "");
            case "POT_ATTRIBUE" -> "Pot attribué au bénéficiaire" + (montant != null ? " (" + montant + " XAF)" : "");
            case "POT_VERSE" -> "Décaissement du pot effectué" + (montant != null ? " (" + montant + " XAF)" : "");
            case "POT_ACCUSE_RECEPTION" -> "Accusé de réception du pot confirmé par le bénéficiaire";
            case "POT_ORDRE_MODIFIE" -> "Ordre de passage du pot mis à jour (" + payload.getOrDefault("mode", "MANUEL") + ")";
            case "SANCTION_INFLIGEE" -> "Sanction disciplinaire infligée" + (montant != null ? " (" + montant + " XAF)" : "");
            case "SANCTION_PAYEE" -> "Pénalité réglée" + (montant != null ? " (" + montant + " XAF)" : "");
            case "PRET_ACCORDE" -> "Prêt sur caisse accordé" + (montant != null ? " (" + montant + " XAF)" : "");
            case "PRET_REMBOURSE" -> "Remboursement de prêt enregistré" + (montant != null ? " (" + montant + " XAF)" : "");
            case "ENCHERE_ADJUGEE" -> "Pot adjugé aux enchères" + (montant != null ? " (net " + montant + " XAF)" : "");
            case "PARTS_MODIFIEES" -> "Parts membre mises à jour (" + payload.getOrDefault("nombreParts", "1") + " part(s))";
            case "BUREAU_ELU" -> "Élection du bureau de la tontine enregistrée";
            case "GROUPE_CREE" -> "Création du groupe " + payload.getOrDefault("nomGroupe", "Njangi");
            case "SESSION_DEMARREE" -> "Démarrage d'une nouvelle session de tontine";
            case "SESSION_CLOTUREE" -> "Clôture de la session de tontine";
            case "REUNION_DEMARREE" -> "Ouverture de séance de réunion";
            case "REUNION_TERMINEE" -> "Clôture de séance et validation du PV";
            case "ROLE_ASSIGNE" -> "Attribution du rôle " + payload.getOrDefault("role", "MEMBRE");
            case "OTP_DEMANDE" -> "Demande de code de sécurité OTP (" + payload.getOrDefault("motif", "CONNEXION") + ")";
            default -> "Événement métier enregistré : " + eventType;
        };
    }

    private String resoudreEntiteType(String eventType) {
        if (eventType.startsWith("PAIEMENT")) return "PAIEMENT";
        if (eventType.startsWith("POT")) return "POT_SESSION";
        if (eventType.startsWith("COTISATION")) return "COTISATION";
        if (eventType.startsWith("SANCTION")) return "PENALITE";
        if (eventType.startsWith("PRET")) return "PRET_CAISSE";
        if (eventType.startsWith("ENCHERE")) return "ENCHERE_POT";
        if (eventType.startsWith("PARTS")) return "PART_MEMBRE";
        if (eventType.startsWith("REUNION")) return "REUNION";
        if (eventType.startsWith("SESSION")) return "SESSION_TONTINE";
        if (eventType.startsWith("BUREAU")) return "MANDAT_BUREAU";
        if (eventType.startsWith("GROUPE") || eventType.startsWith("MEMBRE")) return "GROUPE";
        return "IDENTITE";
    }

    private String resoudreEntiteId(DomainEvent event, Map<String, Object> payload) {
        for (String key : List.of("paiementId", "potSessionId", "cotisationId", "penaliteId", "pretId", "enchereId", "partId", "reunionId", "sessionId", "utilisateurId")) {
            Object val = payload.get(key);
            if (val != null) {
                return val.toString();
            }
        }
        return event.groupeId() != null ? event.groupeId().toString() : null;
    }

    private static String nullSafe(String s) {
        return s != null ? s : "";
    }

    private AuditLogDto toDto(AuditLog entity) {
        return new AuditLogDto(
                entity.getId(),
                entity.getEventId(),
                entity.getSourceService(),
                entity.getEventType(),
                entity.getGroupeId(),
                entity.getActeurId(),
                entity.getEntiteType(),
                entity.getEntiteId(),
                entity.getResume(),
                entity.getPayloadJson(),
                entity.getHashPrecedent(),
                entity.getHashEntree(),
                entity.getOccurredAt(),
                entity.getCreatedAt()
        );
    }
}
