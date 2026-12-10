package com.njangi.identite.domain.port.in;

import java.util.List;
import java.util.UUID;

public interface ImporterMembresBatchUseCase {

    record LigneImportMembre(
            int ligneIndex,
            String nom,
            String prenom,
            String telephone,
            String email,
            String ville
    ) {}

    record ResultatLigneImport(
            int ligneIndex,
            String nomComplet,
            String telephone,
            String email,
            UUID utilisateurId,
            UUID membreId,
            boolean cree,
            String erreur
    ) {}

    record BilanImportMembres(
            int totalRecus,
            int crees,
            int existantsRattaches,
            int erreurs,
            List<ResultatLigneImport> resultats
    ) {
        public BilanImportMembres {
            resultats = resultats == null ? List.of() : List.copyOf(resultats);
        }
    }

    BilanImportMembres importerLot(List<LigneImportMembre> lignes);
}
