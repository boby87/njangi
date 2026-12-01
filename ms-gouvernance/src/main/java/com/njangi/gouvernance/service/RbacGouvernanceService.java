package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.GroupeMembreDto;
import com.njangi.gouvernance.entity.GroupeMembre;
import com.njangi.gouvernance.entity.Reunion;
import com.njangi.gouvernance.entity.RoleMembre;
import com.njangi.gouvernance.entity.SessionTontine;
import com.njangi.gouvernance.entity.StatutMembreGroupe;
import com.njangi.gouvernance.exception.ForbiddenException;
import com.njangi.gouvernance.exception.NotFoundException;
import com.njangi.gouvernance.repository.GroupeMembreRepository;
import com.njangi.gouvernance.repository.ReunionRepository;
import com.njangi.gouvernance.repository.SessionTontineRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Contrôle RBAC serveur par rôle de groupe dans ms-gouvernance (F-23d).
 * S'appuie sur l'en-tête X-User-Id injecté par l'API Gateway depuis le JWT vérifié.
 */
@Service
@Transactional(readOnly = true)
public class RbacGouvernanceService {

    private final GroupeMembreRepository groupeMembreRepository;
    private final SessionTontineRepository sessionRepository;
    private final ReunionRepository reunionRepository;

    public RbacGouvernanceService(GroupeMembreRepository groupeMembreRepository,
                                  SessionTontineRepository sessionRepository,
                                  ReunionRepository reunionRepository) {
        this.groupeMembreRepository = groupeMembreRepository;
        this.sessionRepository = sessionRepository;
        this.reunionRepository = reunionRepository;
    }

    public void verifierRole(UUID groupeId, UUID acteurId, RoleMembre... rolesAutorises) {
        if (acteurId == null || groupeId == null) {
            return;
        }
        GroupeMembre adhesion = groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, acteurId)
                .orElseThrow(() -> new ForbiddenException(
                        "Accès refusé : vous n'êtes pas membre de cette tontine."));

        if (adhesion.getStatut() != StatutMembreGroupe.ACTIF) {
            throw new ForbiddenException(
                    "Accès refusé : votre statut dans cette tontine est " + adhesion.getStatut() + ".");
        }

        Set<RoleMembre> autorises = Set.of(rolesAutorises);
        if (!autorises.contains(adhesion.getRole())) {
            String listeRoles = Arrays.stream(rolesAutorises).map(Enum::name).collect(Collectors.joining(", "));
            throw new ForbiddenException(
                    "Accès refusé : action réservée aux rôles [" + listeRoles + "] (votre rôle actuel : " + adhesion.getRole() + ").");
        }
    }

    public void verifierRoleParSession(UUID sessionId, UUID acteurId, RoleMembre... rolesAutorises) {
        if (acteurId == null) {
            return;
        }
        SessionTontine session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException("SessionTontine", sessionId));
        verifierRole(session.getGroupeId(), acteurId, rolesAutorises);
    }

    public void verifierRoleParReunion(UUID reunionId, UUID acteurId, RoleMembre... rolesAutorises) {
        if (acteurId == null) {
            return;
        }
        Reunion reunion = reunionRepository.findById(reunionId)
                .orElseThrow(() -> new NotFoundException("Reunion", reunionId));
        verifierRole(reunion.getGroupeId(), acteurId, rolesAutorises);
    }

    public GroupeMembreDto obtenirRoleMembre(UUID groupeId, UUID membreId) {
        GroupeMembre gm = groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, membreId)
                .orElseThrow(() -> new NotFoundException("Membre du groupe", membreId));
        return new GroupeMembreDto(
                gm.getId(),
                gm.getGroupeId(),
                gm.getMembreId(),
                gm.getRole(),
                gm.getStatut(),
                gm.getDateAdhesion(),
                gm.getDateFin()
        );
    }
}
