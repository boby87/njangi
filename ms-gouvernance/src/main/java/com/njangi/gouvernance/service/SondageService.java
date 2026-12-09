package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.SondageDtos.*;
import com.njangi.gouvernance.entity.RoleMembre;
import com.njangi.gouvernance.entity.SondageGroupe;
import com.njangi.gouvernance.entity.StatutSondage;
import com.njangi.gouvernance.entity.VoteSondage;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.NotFoundException;
import com.njangi.gouvernance.repository.GroupeRepository;
import com.njangi.gouvernance.repository.SondageGroupeRepository;
import com.njangi.gouvernance.repository.VoteSondageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
public class SondageService {

    private static final Logger log = LoggerFactory.getLogger(SondageService.class);
    private static final String DELIM = "\n";

    private final SondageGroupeRepository sondageRepository;
    private final VoteSondageRepository voteRepository;
    private final GroupeRepository groupeRepository;
    private final RbacGouvernanceService rbacService;

    public SondageService(
            SondageGroupeRepository sondageRepository,
            VoteSondageRepository voteRepository,
            GroupeRepository groupeRepository,
            RbacGouvernanceService rbacService
    ) {
        this.sondageRepository = sondageRepository;
        this.voteRepository = voteRepository;
        this.groupeRepository = groupeRepository;
        this.rbacService = rbacService;
    }

    @Transactional(readOnly = true)
    public List<SondageDto> listerSondages(UUID groupeId, UUID lecteurId) {
        return sondageRepository.findByGroupeIdOrderByCreatedAtDesc(groupeId).stream()
                .map(s -> toDto(s, lecteurId))
                .toList();
    }

    @Transactional
    public SondageDto creerSondage(UUID groupeId, CreerSondageRequest request, UUID acteurId) {
        if (!groupeRepository.existsById(groupeId)) {
            throw new NotFoundException("Groupe", groupeId);
        }
        rbacService.verifierRole(groupeId, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);

        List<String> cleanOptions = request.options().stream()
                .map(o -> o == null ? "" : o.replace("\r", " ").replace("\n", " ").trim())
                .filter(o -> !o.isEmpty())
                .distinct()
                .toList();

        if (cleanOptions.size() < 2 || cleanOptions.size() > 6) {
            throw new BusinessException("Un sondage doit comporter entre 2 et 6 choix distincts.");
        }

        SondageGroupe sondage = new SondageGroupe();
        sondage.setGroupeId(groupeId);
        sondage.setTitre(request.titre().trim());
        sondage.setDescription(request.description() != null && !request.description().isBlank()
                ? request.description().trim() : null);
        sondage.setOptionsTexte(String.join(DELIM, cleanOptions));
        sondage.setStatut(StatutSondage.OUVERT);
        sondage.setCreeParId(acteurId);
        sondage.setCreeParNom(request.creeParNom() != null && !request.creeParNom().isBlank()
                ? request.creeParNom().trim() : "Bureau exécutif");
        sondage.setDateEcheance(request.dateEcheance());

        SondageGroupe saved = sondageRepository.save(sondage);
        log.info("[SONDAGE] Créé : id={}, groupe={}, titre='{}'", saved.getId(), groupeId, saved.getTitre());
        return toDto(saved, acteurId);
    }

    @Transactional
    public SondageDto voter(UUID sondageId, VoterSondageRequest request, UUID acteurId) {
        SondageGroupe sondage = sondageRepository.findById(sondageId)
                .orElseThrow(() -> new NotFoundException("Sondage", sondageId));

        if (sondage.getStatut() != StatutSondage.OUVERT) {
            throw new BusinessException("Ce vote est clôturé et n'accepte plus de bulletins.");
        }

        UUID votantId = acteurId != null ? acteurId : request.membreId();
        if (votantId == null) {
            throw new BusinessException("Identifiant du membre votant obligatoire.");
        }

        List<String> options = parserOptions(sondage.getOptionsTexte());
        if (request.optionIndex() < 0 || request.optionIndex() >= options.size()) {
            throw new BusinessException("Option de vote invalide.");
        }

        if (voteRepository.existsBySondageIdAndMembreId(sondageId, votantId)) {
            throw new BusinessException("Vous avez déjà voté pour ce sondage (1 vote unique par membre).");
        }

        VoteSondage vote = new VoteSondage();
        vote.setSondageId(sondageId);
        vote.setMembreId(votantId);
        vote.setMembreNom(request.membreNom().trim());
        vote.setOptionIndex(request.optionIndex());
        vote.setDateVote(LocalDateTime.now());
        voteRepository.save(vote);

        log.info("[SONDAGE] Vote enregistré : sondage={}, membre={}, option={}", sondageId, votantId, request.optionIndex());
        return toDto(sondage, votantId);
    }

    @Transactional
    public SondageDto cloturerSondage(UUID sondageId, UUID acteurId) {
        SondageGroupe sondage = sondageRepository.findById(sondageId)
                .orElseThrow(() -> new NotFoundException("Sondage", sondageId));

        rbacService.verifierRole(sondage.getGroupeId(), acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);

        if (sondage.getStatut() == StatutSondage.CLOTURE) {
            throw new BusinessException("Ce sondage est déjà clôturé.");
        }

        sondage.setStatut(StatutSondage.CLOTURE);
        sondage.setClotureLe(LocalDateTime.now());
        SondageGroupe saved = sondageRepository.save(sondage);
        log.info("[SONDAGE] Clôturé : id={}", sondageId);
        return toDto(saved, acteurId);
    }

    private SondageDto toDto(SondageGroupe s, UUID lecteurId) {
        List<String> libelles = parserOptions(s.getOptionsTexte());
        List<VoteSondage> votes = voteRepository.findBySondageIdOrderByDateVoteAsc(s.getId());
        int total = votes.size();

        int[] counts = new int[libelles.size()];
        Integer monChoix = null;
        for (VoteSondage v : votes) {
            if (v.getOptionIndex() >= 0 && v.getOptionIndex() < counts.length) {
                counts[v.getOptionIndex()]++;
            }
            if (lecteurId != null && lecteurId.equals(v.getMembreId())) {
                monChoix = v.getOptionIndex();
            }
        }

        List<OptionResultatDto> resultats = new ArrayList<>();
        for (int i = 0; i < libelles.size(); i++) {
            int pct = total > 0 ? Math.round((counts[i] * 100.0f) / total) : 0;
            resultats.add(new OptionResultatDto(i, libelles.get(i), counts[i], pct));
        }

        return new SondageDto(
                s.getId(),
                s.getGroupeId(),
                s.getTitre(),
                s.getDescription(),
                s.getStatut().name(),
                s.getCreeParNom(),
                s.getDateEcheance(),
                s.getCreatedAt(),
                s.getClotureLe(),
                total,
                monChoix,
                resultats
        );
    }

    private static List<String> parserOptions(String optionsTexte) {
        if (optionsTexte == null || optionsTexte.isBlank()) {
            return List.of();
        }
        return Arrays.stream(optionsTexte.split("\n"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
