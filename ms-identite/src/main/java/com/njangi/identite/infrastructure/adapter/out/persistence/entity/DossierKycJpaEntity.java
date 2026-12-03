package com.njangi.identite.infrastructure.adapter.out.persistence.entity;

import com.njangi.identite.domain.model.StatutKyc;
import com.njangi.identite.domain.model.TypeDocumentKyc;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "dossier_kyc", schema = "identite")
public class DossierKycJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "utilisateur_id", nullable = false)
    private UUID utilisateurId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_document", nullable = false, length = 30)
    private TypeDocumentKyc typeDocument;

    @Column(name = "numero_document_masque", length = 50)
    private String numeroDocumentMasque;

    @Column(name = "nom_fichier", nullable = false, length = 255)
    private String nomFichier;

    @Column(name = "chemin_stockage", nullable = false, length = 500)
    private String cheminStockage;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "taille_octets", nullable = false)
    private long tailleOctets;

    @Column(name = "empreinte_sha256", nullable = false, length = 64)
    private String empreinteSha256;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 30)
    private StatutKyc statut = StatutKyc.EN_ATTENTE;

    @Column(name = "motif_rejet", columnDefinition = "TEXT")
    private String motifRejet;

    @Column(name = "verifie_par")
    private UUID verifiePar;

    @Column(name = "soumis_le", nullable = false, updatable = false)
    private LocalDateTime soumisLe;

    @Column(name = "verifie_le")
    private LocalDateTime verifieLe;

    @PrePersist
    protected void onCreate() {
        if (this.soumisLe == null) {
            this.soumisLe = LocalDateTime.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getUtilisateurId() {
        return utilisateurId;
    }

    public void setUtilisateurId(UUID utilisateurId) {
        this.utilisateurId = utilisateurId;
    }

    public TypeDocumentKyc getTypeDocument() {
        return typeDocument;
    }

    public void setTypeDocument(TypeDocumentKyc typeDocument) {
        this.typeDocument = typeDocument;
    }

    public String getNumeroDocumentMasque() {
        return numeroDocumentMasque;
    }

    public void setNumeroDocumentMasque(String numeroDocumentMasque) {
        this.numeroDocumentMasque = numeroDocumentMasque;
    }

    public String getNomFichier() {
        return nomFichier;
    }

    public void setNomFichier(String nomFichier) {
        this.nomFichier = nomFichier;
    }

    public String getCheminStockage() {
        return cheminStockage;
    }

    public void setCheminStockage(String cheminStockage) {
        this.cheminStockage = cheminStockage;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public long getTailleOctets() {
        return tailleOctets;
    }

    public void setTailleOctets(long tailleOctets) {
        this.tailleOctets = tailleOctets;
    }

    public String getEmpreinteSha256() {
        return empreinteSha256;
    }

    public void setEmpreinteSha256(String empreinteSha256) {
        this.empreinteSha256 = empreinteSha256;
    }

    public StatutKyc getStatut() {
        return statut;
    }

    public void setStatut(StatutKyc statut) {
        this.statut = statut;
    }

    public String getMotifRejet() {
        return motifRejet;
    }

    public void setMotifRejet(String motifRejet) {
        this.motifRejet = motifRejet;
    }

    public UUID getVerifiePar() {
        return verifiePar;
    }

    public void setVerifiePar(UUID verifiePar) {
        this.verifiePar = verifiePar;
    }

    public LocalDateTime getSoumisLe() {
        return soumisLe;
    }

    public void setSoumisLe(LocalDateTime soumisLe) {
        this.soumisLe = soumisLe;
    }

    public LocalDateTime getVerifieLe() {
        return verifieLe;
    }

    public void setVerifieLe(LocalDateTime verifieLe) {
        this.verifieLe = verifieLe;
    }
}
