package com.njangi.identite.domain.port.out;

import com.njangi.identite.domain.model.DossierKyc;
import com.njangi.identite.domain.model.StatutKyc;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DossierKycRepositoryPort {

    DossierKyc sauvegarder(DossierKyc dossier);

    Optional<DossierKyc> trouverParId(UUID id);

    Optional<DossierKyc> trouverDernierParUtilisateurId(UUID utilisateurId);

    List<DossierKyc> trouverParStatut(StatutKyc statut);
}
