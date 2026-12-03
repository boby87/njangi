package com.njangi.identite.infrastructure.adapter.out.persistence;

import com.njangi.identite.domain.model.DossierKyc;
import com.njangi.identite.domain.model.StatutKyc;
import com.njangi.identite.domain.port.out.DossierKycRepositoryPort;
import com.njangi.identite.infrastructure.adapter.out.persistence.entity.DossierKycJpaEntity;
import com.njangi.identite.infrastructure.adapter.out.persistence.repository.DossierKycJpaRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class DossierKycPersistenceAdapter implements DossierKycRepositoryPort {

    private final DossierKycJpaRepository jpaRepository;

    public DossierKycPersistenceAdapter(DossierKycJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public DossierKyc sauvegarder(DossierKyc dossier) {
        return toDomain(jpaRepository.save(toEntity(dossier)));
    }

    @Override
    public Optional<DossierKyc> trouverParId(UUID id) {
        return jpaRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<DossierKyc> trouverDernierParUtilisateurId(UUID utilisateurId) {
        return jpaRepository.findFirstByUtilisateurIdOrderBySoumisLeDesc(utilisateurId).map(this::toDomain);
    }

    @Override
    public List<DossierKyc> trouverParStatut(StatutKyc statut) {
        return jpaRepository.findByStatutOrderBySoumisLeAsc(statut).stream().map(this::toDomain).toList();
    }

    private DossierKyc toDomain(DossierKycJpaEntity e) {
        DossierKyc d = new DossierKyc();
        d.setId(e.getId());
        d.setUtilisateurId(e.getUtilisateurId());
        d.setTypeDocument(e.getTypeDocument());
        d.setNumeroDocumentMasque(e.getNumeroDocumentMasque());
        d.setNomFichier(e.getNomFichier());
        d.setCheminStockage(e.getCheminStockage());
        d.setContentType(e.getContentType());
        d.setTailleOctets(e.getTailleOctets());
        d.setEmpreinteSha256(e.getEmpreinteSha256());
        d.setStatut(e.getStatut());
        d.setMotifRejet(e.getMotifRejet());
        d.setVerifiePar(e.getVerifiePar());
        d.setSoumisLe(e.getSoumisLe());
        d.setVerifieLe(e.getVerifieLe());
        return d;
    }

    private DossierKycJpaEntity toEntity(DossierKyc d) {
        DossierKycJpaEntity e = new DossierKycJpaEntity();
        e.setId(d.getId());
        e.setUtilisateurId(d.getUtilisateurId());
        e.setTypeDocument(d.getTypeDocument());
        e.setNumeroDocumentMasque(d.getNumeroDocumentMasque());
        e.setNomFichier(d.getNomFichier());
        e.setCheminStockage(d.getCheminStockage());
        e.setContentType(d.getContentType());
        e.setTailleOctets(d.getTailleOctets());
        e.setEmpreinteSha256(d.getEmpreinteSha256());
        e.setStatut(d.getStatut());
        e.setMotifRejet(d.getMotifRejet());
        e.setVerifiePar(d.getVerifiePar());
        e.setSoumisLe(d.getSoumisLe());
        e.setVerifieLe(d.getVerifieLe());
        return e;
    }
}
