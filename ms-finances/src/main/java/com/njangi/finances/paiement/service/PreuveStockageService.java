package com.njangi.finances.paiement.service;

import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.exception.NotFoundException;
import com.njangi.finances.paiement.dto.PreuveUploadResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class PreuveStockageService {

    private static final Logger log = LoggerFactory.getLogger(PreuveStockageService.class);
    private static final long MAX_SIZE_BYTES = 5L * 1024 * 1024; // 5 Mo
    private static final Pattern SAFE_FILENAME_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]+$");
    private static final Map<String, String> MIME_TO_EXT = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp",
            "application/pdf", ".pdf"
    );

    private final Path storageDir;

    public PreuveStockageService(
            @Value("${njangi.storage.preuves-dir:./uploads/preuves}") String preuvesDir
    ) {
        this.storageDir = Paths.get(preuvesDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.storageDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible d'initialiser le dossier de stockage des preuves : " + this.storageDir, ex);
        }
    }

    public PreuveUploadResponse stocker(MultipartFile fichier) {
        if (fichier == null || fichier.isEmpty()) {
            throw new BusinessException("Le fichier de preuve (photo ou PDF du reçu signé) est obligatoire.");
        }
        if (fichier.getSize() > MAX_SIZE_BYTES) {
            throw new BusinessException("La taille de la preuve ne doit pas dépasser 5 Mo.");
        }

        String contentType = fichier.getContentType();
        if (contentType == null || !MIME_TO_EXT.containsKey(contentType.toLowerCase())) {
            throw new BusinessException("Format de fichier non autorisé. Formats acceptés : JPG, PNG, WEBP ou PDF.");
        }

        String normalizedMime = contentType.toLowerCase();
        try {
            byte[] bytes = fichier.getBytes();
            verifierSignatureMagique(bytes, normalizedMime);

            String extension = MIME_TO_EXT.get(normalizedMime);
            String nomFichier = "preuve-" + UUID.randomUUID() + extension;
            Path cible = storageDir.resolve(nomFichier).normalize();
            if (!cible.startsWith(storageDir)) {
                throw new BusinessException("Nom de fichier invalide.");
            }

            Files.write(cible, bytes);
            log.info("Preuve de paiement Cash stockée : fichier={} ({} octets, {})", nomFichier, bytes.length, normalizedMime);
            return new PreuveUploadResponse(
                    nomFichier,
                    "/api/v1/paiements/preuves/" + nomFichier,
                    normalizedMime,
                    bytes.length
            );
        } catch (IOException ex) {
            throw new BusinessException("Erreur lors de l'enregistrement de la preuve sur le serveur : " + ex.getMessage());
        }
    }

    public Resource charger(String nomFichier) {
        Path chemin = resoudreCheminSecurise(nomFichier);
        if (!Files.exists(chemin) || !Files.isRegularFile(chemin)) {
            throw new NotFoundException("Preuve de paiement introuvable : " + nomFichier);
        }
        try {
            return new UrlResource(chemin.toUri());
        } catch (MalformedURLException ex) {
            throw new NotFoundException("Preuve de paiement invalide : " + nomFichier);
        }
    }

    public String determinerContentType(String nomFichier) {
        String lower = nomFichier.toLowerCase();
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        if (lower.endsWith(".pdf")) {
            return "application/pdf";
        }
        return "image/jpeg";
    }

    private Path resoudreCheminSecurise(String nomFichier) {
        if (nomFichier == null || nomFichier.isBlank() || !SAFE_FILENAME_PATTERN.matcher(nomFichier).matches()) {
            throw new IllegalArgumentException("Nom de fichier de preuve invalide.");
        }
        Path chemin = storageDir.resolve(nomFichier).normalize();
        if (!chemin.startsWith(storageDir)) {
            throw new IllegalArgumentException("Accès fichier non autorisé.");
        }
        return chemin;
    }

    private void verifierSignatureMagique(byte[] bytes, String mime) {
        if (bytes.length < 4) {
            throw new BusinessException("Le fichier de preuve semble corrompu ou incomplet.");
        }
        boolean valide = switch (mime) {
            case "image/jpeg" -> (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8;
            case "image/png" -> (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
            case "image/webp" -> bytes.length >= 12
                    && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            case "application/pdf" -> bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F';
            default -> false;
        };
        if (!valide) {
            throw new BusinessException("Le contenu réel du fichier ne correspond pas au format déclaré (" + mime + ").");
        }
    }
}
