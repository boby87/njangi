package com.njangi.identite.application.dto;

import com.njangi.identite.domain.model.DossierKyc;
import com.njangi.identite.domain.model.StatutKyc;
import com.njangi.identite.domain.model.TypeDocumentKyc;

import java.time.LocalDateTime;
import java.util.UUID;

public record DossierKycDto(
        UUID id,
        UUID utilisateurId,
        TypeDocumentKyc typeDocument,
        String numeroDocumentMasque,
        String nomFichier,
        String contentType,
        long tailleOctets,
        String empreinteSha256,
        StatutKyc statut,
        String motifRejet,
        UUID verifiePar,
        LocalDateTime soumisLe,
        LocalDateTime verifieLe
) {
    public static DossierKycDto fromDomain(DossierKyc d) {
        return new DossierKycDto(
                d.getId(),
                d.getUtilisateurId(),
                d.getTypeDocument(),
                d.getNumeroDocumentMasque(),
                d.getNomFichier(),
                d.getContentType(),
                d.getTailleOctets(),
                d.getEmpreinteSha256(),
                d.getStatut(),
                d.getMotifRejet(),
                d.getVerifiePar(),
                d.getSoumisLe(),
                d.getVerifieLe()
        );
    }
}
