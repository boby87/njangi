package com.njangi.identite.application.service;

import com.njangi.identite.domain.event.MembreInscritEvent;
import com.njangi.identite.domain.model.Email;
import com.njangi.identite.domain.model.Membre;
import com.njangi.identite.domain.model.MembreId;
import com.njangi.identite.domain.model.StatutMembre;
import com.njangi.identite.domain.model.StatutUtilisateur;
import com.njangi.identite.domain.model.Telephone;
import com.njangi.identite.domain.model.Utilisateur;
import com.njangi.identite.domain.port.in.ImporterMembresBatchUseCase;
import com.njangi.identite.domain.port.out.IdentiteEventPublisherPort;
import com.njangi.identite.domain.port.out.MembreRepositoryPort;
import com.njangi.identite.domain.port.out.UtilisateurRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class ImporterMembresBatchService implements ImporterMembresBatchUseCase {

    private static final Logger log = LoggerFactory.getLogger(ImporterMembresBatchService.class);

    private final UtilisateurRepositoryPort utilisateurRepository;
    private final MembreRepositoryPort membreRepository;
    private final PasswordEncoder passwordEncoder;
    private final IdentiteEventPublisherPort eventPublisher;

    public ImporterMembresBatchService(
            UtilisateurRepositoryPort utilisateurRepository,
            MembreRepositoryPort membreRepository,
            PasswordEncoder passwordEncoder,
            IdentiteEventPublisherPort eventPublisher
    ) {
        this.utilisateurRepository = utilisateurRepository;
        this.membreRepository = membreRepository;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public BilanImportMembres importerLot(List<LigneImportMembre> lignes) {
        if (lignes == null || lignes.isEmpty()) {
            return new BilanImportMembres(0, 0, 0, 0, List.of());
        }

        List<ResultatLigneImport> resultats = new ArrayList<>(lignes.size());
        int crees = 0;
        int existants = 0;
        int erreurs = 0;

        for (LigneImportMembre ligne : lignes) {
            try {
                ResultatLigneImport res = traiterLigne(ligne);
                resultats.add(res);
                if (res.erreur() != null) {
                    erreurs++;
                } else if (res.cree()) {
                    crees++;
                } else {
                    existants++;
                }
            } catch (RuntimeException ex) {
                erreurs++;
                String nomComplet = construireNomComplet(ligne.prenom(), ligne.nom());
                resultats.add(new ResultatLigneImport(
                        ligne.ligneIndex(),
                        nomComplet,
                        ligne.telephone(),
                        ligne.email(),
                        null,
                        null,
                        false,
                        ex.getMessage() != null ? ex.getMessage() : "Ligne invalide"
                ));
            }
        }

        log.info("[IMPORT-EXCEL-IDENTITE] Lot traité : total={}, crees={}, existants={}, erreurs={}",
                lignes.size(), crees, existants, erreurs);
        return new BilanImportMembres(lignes.size(), crees, existants, erreurs, resultats);
    }

    private ResultatLigneImport traiterLigne(LigneImportMembre ligne) {
        String nom = ligne.nom() != null ? ligne.nom().trim() : "";
        String prenom = ligne.prenom() != null ? ligne.prenom().trim() : "";
        if (nom.isBlank() && prenom.isBlank()) {
            throw new IllegalArgumentException("Le nom ou le prénom est obligatoire.");
        }
        if (nom.isBlank()) {
            nom = prenom;
        }
        if (prenom.isBlank()) {
            prenom = nom;
        }

        String telBrut = ligne.telephone() != null ? ligne.telephone().trim() : "";
        if (telBrut.isBlank()) {
            throw new IllegalArgumentException("Le numéro de téléphone est obligatoire (format +237XXXXXXXXX ou 6XXXXXXXX).");
        }
        Telephone telephone = new Telephone(telBrut);
        String telNormalise = telephone.numero();

        String emailNormalise = normaliserEmail(ligne.email(), telNormalise);
        Email emailVo = new Email(emailNormalise);
        String ville = ligne.ville() != null && !ligne.ville().isBlank() ? ligne.ville().trim() : null;

        // 1. Rechercher ou créer le compte Utilisateur (idempotent)
        Optional<Utilisateur> existant = utilisateurRepository.trouverParTelephone(telNormalise);
        if (existant.isEmpty() && ligne.email() != null && !ligne.email().isBlank()) {
            existant = utilisateurRepository.trouverParEmail(emailNormalise);
        }

        boolean cree = false;
        Utilisateur utilisateur;
        if (existant.isPresent()) {
            utilisateur = existant.get();
        } else {
            Utilisateur nouveau = new Utilisateur();
            nouveau.setTelephone(telNormalise);
            nouveau.setEmail(ligne.email() != null && !ligne.email().isBlank() ? emailNormalise : null);
            nouveau.setMotDePasseHash(passwordEncoder.encode(UUID.randomUUID().toString()));
            nouveau.setNom(nom);
            nouveau.setPrenom(prenom);
            nouveau.setVille(ville);
            nouveau.setPays("Cameroun");
            nouveau.setStatut(StatutUtilisateur.ACTIF);
            nouveau.setCguAccepteesLe(LocalDateTime.now());
            nouveau.setVersionCgu("2026.1-IMPORT");
            utilisateur = utilisateurRepository.sauvegarder(nouveau);
            cree = true;
            eventPublisher.publishUtilisateurInscrit(
                    utilisateur.getId(),
                    telNormalise,
                    utilisateur.getEmail(),
                    utilisateur.getNomComplet()
            );
        }

        // 2. Rechercher ou créer le profil Membre lié (idempotent)
        Optional<Membre> membreExistant = membreRepository.trouverParAuthId(utilisateur.getId());
        if (membreExistant.isEmpty()) {
            membreExistant = membreRepository.trouverParTelephone(telNormalise);
        }
        Membre membre;
        if (membreExistant.isPresent()) {
            membre = membreExistant.get();
        } else {
            Email emailMembre = membreRepository.existeParEmail(emailVo.value())
                    ? new Email(construireEmailSynthetique(telNormalise))
                    : emailVo;
            Membre nouveauMembre = new Membre(
                    MembreId.generate(),
                    utilisateur.getId(),
                    nom,
                    prenom,
                    emailMembre,
                    telephone,
                    null,
                    null,
                    ville,
                    null,
                    StatutMembre.ACTIF,
                    LocalDateTime.now(),
                    LocalDateTime.now(),
                    new ArrayList<>()
            );
            membre = membreRepository.sauvegarder(nouveauMembre);
            eventPublisher.publishMembreInscrit(new MembreInscritEvent(
                    membre.getId(),
                    membre.getAuthUtilisateurId(),
                    membre.getNom(),
                    membre.getPrenom(),
                    membre.getEmail().value(),
                    membre.getTelephone().numero()
            ));
        }

        return new ResultatLigneImport(
                ligne.ligneIndex(),
                construireNomComplet(utilisateur.getPrenom(), utilisateur.getNom()),
                telNormalise,
                utilisateur.getEmail() != null ? utilisateur.getEmail() : emailVo.value(),
                utilisateur.getId(),
                membre.getId().value(),
                cree,
                null
        );
    }

    private String normaliserEmail(String emailBrut, String telNormalise) {
        if (emailBrut != null && !emailBrut.isBlank() && emailBrut.contains("@")) {
            return emailBrut.trim().toLowerCase(Locale.ROOT);
        }
        return construireEmailSynthetique(telNormalise);
    }

    private String construireEmailSynthetique(String telNormalise) {
        String digits = telNormalise.replaceAll("[^0-9]", "");
        return "membre." + digits + "@njangi.local";
    }

    private String construireNomComplet(String prenom, String nom) {
        String p = prenom != null ? prenom.trim() : "";
        String n = nom != null ? nom.trim() : "";
        return (p + " " + n).trim();
    }
}
