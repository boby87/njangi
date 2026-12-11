package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.BatchPresencesRequest;
import com.njangi.gouvernance.dto.DeclarerProcurationRequest;
import com.njangi.gouvernance.dto.EnregistrerPresenceRequest;
import com.njangi.gouvernance.dto.PresenceDto;
import com.njangi.gouvernance.dto.QuorumDto;
import com.njangi.gouvernance.entity.Presence;
import com.njangi.gouvernance.entity.Reunion;
import com.njangi.gouvernance.entity.StatutPresence;
import com.njangi.gouvernance.entity.StatutReunion;
import com.njangi.gouvernance.event.GouvernanceEventPublisher;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.NotFoundException;
import com.njangi.gouvernance.repository.PresenceRepository;
import com.njangi.gouvernance.repository.ReunionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class PresenceService {

    private static final Logger log = LoggerFactory.getLogger(PresenceService.class);

    private final PresenceRepository presenceRepository;
    private final ReunionRepository reunionRepository;
    private final GouvernanceEventPublisher eventPublisher;

    public PresenceService(PresenceRepository presenceRepository,
                           ReunionRepository reunionRepository,
                           GouvernanceEventPublisher eventPublisher) {
        this.presenceRepository = presenceRepository;
        this.reunionRepository = reunionRepository;
        this.eventPublisher = eventPublisher;
    }

    public List<PresenceDto> getPresences(UUID reunionId) {
        verifierExistenceReunion(reunionId);
        return presenceRepository.findByReunionId(reunionId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public PresenceDto enregistrerPresence(UUID reunionId, EnregistrerPresenceRequest req) {
        Reunion reunion = reunionRepository.findById(reunionId)
                .orElseThrow(() -> new NotFoundException("Reunion", reunionId));

        return upsertPresence(reunion, req);
    }

    @Transactional
    public List<PresenceDto> enregistrerPresencesBatch(UUID reunionId, BatchPresencesRequest req) {
        Reunion reunion = reunionRepository.findById(reunionId)
                .orElseThrow(() -> new NotFoundException("Reunion", reunionId));

        List<PresenceDto> results = new ArrayList<>(req.presences().size());
        for (EnregistrerPresenceRequest item : req.presences()) {
            results.add(upsertPresence(reunion, item));
        }
        return results;
    }

    @Transactional
    public PresenceDto declarerProcuration(UUID reunionId, UUID membreId, DeclarerProcurationRequest req) {
        Reunion reunion = reunionRepository.findById(reunionId)
                .orElseThrow(() -> new NotFoundException("Reunion", reunionId));

        if (reunion.getStatut() == StatutReunion.TERMINEE || reunion.getStatut() == StatutReunion.ANNULEE) {
            throw new BusinessException("Impossible de donner procuration pour une séance déjà clôturée ou annulée.");
        }

        UUID cibleMembreId = membreId != null ? membreId : req.membreId();
        if (cibleMembreId == null) {
            throw new BusinessException("Identifiant du membre mandant obligatoire.");
        }

        String motif = (req.justification() != null && !req.justification().isBlank())
                ? req.justification().trim()
                : "Représenté par procuration";

        EnregistrerPresenceRequest presenceReq = new EnregistrerPresenceRequest(
                cibleMembreId,
                StatutPresence.EXCUSE,
                null,
                motif,
                true,
                req.mandataireId()
        );
        return upsertPresence(reunion, presenceReq);
    }

    @Transactional
    public PresenceDto annulerProcuration(UUID reunionId, UUID membreId) {
        Reunion reunion = reunionRepository.findById(reunionId)
                .orElseThrow(() -> new NotFoundException("Reunion", reunionId));

        if (reunion.getStatut() == StatutReunion.TERMINEE || reunion.getStatut() == StatutReunion.ANNULEE) {
            throw new BusinessException("Impossible de modifier une procuration après clôture de la séance.");
        }

        Presence presence = presenceRepository.findByReunionIdAndMembreId(reunionId, membreId)
                .orElseThrow(() -> new NotFoundException("Procuration / Présence", membreId));

        presence.setProcuration(false);
        presence.setMandataireId(null);
        Presence saved = presenceRepository.save(presence);
        log.info("[PROCURATION] Procuration annulée : reunionId={}, membreId={}", reunionId, membreId);
        return toDto(saved);
    }

    public QuorumDto calculerQuorum(UUID reunionId) {
        verifierExistenceReunion(reunionId);

        List<Presence> toutes = presenceRepository.findByReunionId(reunionId);
        long total = toutes.size();
        long presents = 0;
        long retards = 0;
        long excuses = 0;
        long absents = 0;
        long representesParProcuration = 0;

        for (Presence p : toutes) {
            if (p.getStatut() == StatutPresence.PRESENT) {
                presents++;
            } else if (p.getStatut() == StatutPresence.RETARD) {
                retards++;
            } else if (p.getStatut() == StatutPresence.EXCUSE) {
                excuses++;
                if (Boolean.TRUE.equals(p.getProcuration()) && p.getMandataireId() != null) {
                    representesParProcuration++;
                }
            } else if (p.getStatut() == StatutPresence.ABSENT) {
                absents++;
            }
        }

        // Un membre représenté par procuration compte dans le quorum statutaire (Diaspora / excusé représenté)
        long effectifsPresents = presents + retards + representesParProcuration;
        double taux = total > 0 ? Math.min(100.0, ((double) effectifsPresents / total) * 100.0) : 0.0;
        boolean quorumAtteint = total > 0 && taux >= 50.0;

        return new QuorumDto(
                reunionId,
                total,
                presents,
                retards,
                excuses,
                absents,
                Math.round(taux * 100.0) / 100.0,
                quorumAtteint
        );
    }

    private PresenceDto upsertPresence(Reunion reunion, EnregistrerPresenceRequest req) {
        UUID reunionId = reunion.getId();
        boolean estProcuration = Boolean.TRUE.equals(req.procuration());
        if (estProcuration) {
            if (req.mandataireId() == null) {
                throw new BusinessException("Veuillez désigner le membre mandataire pour enregistrer une procuration.");
            }
            if (req.mandataireId().equals(req.membreId())) {
                throw new BusinessException("Un membre ne peut pas se donner procuration à lui-même.");
            }
            long procurationsDejaDetenues = presenceRepository.findByReunionId(reunionId).stream()
                    .filter(p -> Boolean.TRUE.equals(p.getProcuration())
                            && req.mandataireId().equals(p.getMandataireId())
                            && !req.membreId().equals(p.getMembreId()))
                    .count();
            if (procurationsDejaDetenues >= 2) {
                throw new BusinessException("Un même mandataire ne peut détenir plus de 2 procurations lors d'une même séance.");
            }
        }

        Presence presence = presenceRepository.findByReunionIdAndMembreId(reunionId, req.membreId())
                .orElseGet(() -> {
                    Presence p = new Presence();
                    p.setReunionId(reunionId);
                    p.setMembreId(req.membreId());
                    p.setEnregistreLe(LocalDateTime.now());
                    return p;
                });

        presence.setStatut(req.statut());
        presence.setHeureArrivee(req.heureArrivee() != null ? req.heureArrivee() : LocalDateTime.now());
        presence.setJustification(req.justification());
        presence.setProcuration(estProcuration);
        presence.setMandataireId(estProcuration ? req.mandataireId() : null);

        Presence saved = presenceRepository.save(presence);
        log.info("Présence enregistrée : reunionId={}, membreId={}, statut={}, procuration={}",
                reunionId, req.membreId(), req.statut(), estProcuration);

        eventPublisher.publierPresenceEnregistree(reunionId, reunion.getGroupeId(), req.membreId(), req.statut().name());

        return toDto(saved);
    }

    private void verifierExistenceReunion(UUID reunionId) {
        if (!reunionRepository.existsById(reunionId)) {
            throw new NotFoundException("Reunion", reunionId);
        }
    }

    private PresenceDto toDto(Presence p) {
        return new PresenceDto(
                p.getId(),
                p.getReunionId(),
                p.getMembreId(),
                p.getStatut(),
                p.getHeureArrivee(),
                p.getJustification(),
                p.getProcuration(),
                p.getMandataireId(),
                p.getEnregistreLe()
        );
    }
}
