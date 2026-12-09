package com.njangi.gouvernance.service;

import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.NotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;

/**
 * Stockage sécurisé des documents officiels de gouvernance par tontine (Statuts PDF et Règlement intérieur PDF).
 * Valide la signature PDF (%PDF-), protège contre le path traversal et limite chaque fichier à 5 Mo.
 */
@Service
public class GroupeDocumentStorageService {

    public static final String TYPE_STATUTS = "statuts";
    public static final String TYPE_REGLEMENT = "reglement";
    private static final long MAX_SIZE_BYTES = 5L * 1024L * 1024L;

    private final Path rootDir;

    public GroupeDocumentStorageService(
            @Value("${njangi.gouvernance.documents-dir:/app/uploads/documents}") String dir
    ) {
        this.rootDir = Path.of(dir).toAbsolutePath().normalize();
    }

    public record DocumentCharge(byte[] contenu, String contentType, String nomFichier) {
        public DocumentCharge {
            contenu = contenu != null ? contenu.clone() : new byte[0];
        }

        @Override
        public byte[] contenu() {
            return contenu.clone();
        }
    }

    public String normaliserType(String type) {
        if (type == null) {
            throw new BusinessException("Type de document obligatoire ('statuts' ou 'reglement').");
        }
        String clean = type.trim().toLowerCase(Locale.ROOT);
        if (!TYPE_STATUTS.equals(clean) && !TYPE_REGLEMENT.equals(clean)) {
            throw new BusinessException("Type de document invalide : utilisez 'statuts' ou 'reglement'.");
        }
        return clean;
    }

    public String enregistrerPdf(UUID groupeId, String type, byte[] contenu) {
        String cleanType = normaliserType(type);
        if (contenu == null || contenu.length == 0) {
            throw new BusinessException("Le document PDF envoyé est vide.");
        }
        if (contenu.length > MAX_SIZE_BYTES) {
            throw new BusinessException("Le document PDF ne doit pas dépasser 5 Mo.");
        }
        verifierSignaturePdf(contenu);

        try {
            Files.createDirectories(rootDir);
            Path target = rootDir.resolve(groupeId + "-" + cleanType + ".pdf").normalize();
            if (!target.startsWith(rootDir)) {
                throw new BusinessException("Chemin de stockage de document invalide.");
            }
            Files.write(target, contenu);
            return "/api/v1/groupes/" + groupeId + "/documents/" + cleanType;
        } catch (IOException e) {
            throw new BusinessException("Impossible d'enregistrer le document PDF : " + e.getMessage());
        }
    }

    public DocumentCharge chargerPdf(UUID groupeId, String type) {
        String cleanType = normaliserType(type);
        Path target = rootDir.resolve(groupeId + "-" + cleanType + ".pdf").normalize();
        if (!target.startsWith(rootDir) || !Files.exists(target)) {
            throw new NotFoundException("Document " + cleanType + " du groupe", groupeId);
        }
        try {
            String filename = TYPE_STATUTS.equals(cleanType)
                    ? "statuts-tontine.pdf"
                    : "reglement-interieur-tontine.pdf";
            return new DocumentCharge(Files.readAllBytes(target), "application/pdf", filename);
        } catch (IOException e) {
            throw new BusinessException("Impossible de lire le document PDF.");
        }
    }

    static void verifierSignaturePdf(byte[] data) {
        if (data.length < 5
                || data[0] != '%'
                || data[1] != 'P'
                || data[2] != 'D'
                || data[3] != 'F'
                || data[4] != '-') {
            throw new BusinessException("Format de fichier non supporté. Seuls les fichiers PDF (.pdf) sont acceptés.");
        }
    }
}
