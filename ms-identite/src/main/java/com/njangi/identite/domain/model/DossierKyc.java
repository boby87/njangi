package com.njangi.identite.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Entité métier pure du dossier KYC (zéro dépendance Spring / JPA).
 */
public class DossierKyc {

    private UUID id;
    private UUID utilisateurId;
    private TypeDocumentKyc typeDocument;
    private String numeroDocumentMasque;
    private String nomFichier;
    private String cheminStockage;
    private String contentType;
    private long tailleOctets;
    private String empreinteSha256;
    private StatutKyc statut;
    private String motifRejet;
    private UUID verifiePar;
    private LocalDateTime soumisLe;
    private LocalDateTime verifieLe;

    public DossierKyc() {
    }

    public static String masquerNumeroDocument(String numeroBrut) {
        if (numeroBrut == null || numeroBrut.isBlank()) {
            return null;
        }
        String clean = numeroBrut.trim().replaceAll("\\s+", "");
        if (clean.length() <= 4) {
            return "****";
        }
        return "****" + clean.substring(clean.length() - 4);
    }

    public void approuver(UUID verificateurId) {
        this.statut = StatutKyc.APPROUVE;
        this.motifRejet = null;
        this.verifiePar = verificateurId;
        this.verifieLe = LocalDateTime.now();
    }

    public void rejeter(UUID verificateurId, String motif) {
        this.statut = StatutKyc.REJETE;
        this.motifRejet = motif != null && !motif.isBlank()
                ? motif.trim()
                : "Document illisible ou non conforme — veuillez soumettre une nouvelle copie.";
        this.verifiePar = verificateurId;
        this.verifieLe = LocalDateTime.now();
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
