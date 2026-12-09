package com.njangi.gouvernance.service;

import com.njangi.gouvernance.entity.TypeMediaActivite;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.NotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Stockage sécurisé des photos (JPEG/PNG/WebP, max 5 Mo) et vidéos (MP4/WebM, max 15 Mo)
 * associées aux activités et événements des tontines (F-30).
 */
@Service
public class ActiviteMediaStorageService {

    private static final long MAX_PHOTO_BYTES = 5L * 1024L * 1024L;
    private static final long MAX_VIDEO_BYTES = 15L * 1024L * 1024L;

    private final Path rootDir;

    public ActiviteMediaStorageService(
            @Value("${njangi.gouvernance.activites-dir:/app/uploads/activites}") String dir
    ) {
        this.rootDir = Path.of(dir).toAbsolutePath().normalize();
    }

    public record MediaEnregistre(
            TypeMediaActivite typeMedia,
            String contentType,
            String cheminRelatif,
            long tailleOctets
    ) {
    }

    public record MediaCharge(byte[] contenu, String contentType, String nomFichier) {
        public MediaCharge {
            contenu = contenu != null ? contenu.clone() : new byte[0];
        }

        @Override
        public byte[] contenu() {
            return contenu.clone();
        }
    }

    public MediaEnregistre enregistrer(UUID groupeId, UUID activiteId, byte[] contenu) {
        if (contenu == null || contenu.length == 0) {
            throw new BusinessException("Le fichier envoyé est vide.");
        }

        DetectedMedia detected = detecterFormat(contenu);
        long limit = detected.typeMedia() == TypeMediaActivite.PHOTO ? MAX_PHOTO_BYTES : MAX_VIDEO_BYTES;
        if (contenu.length > limit) {
            String msg = detected.typeMedia() == TypeMediaActivite.PHOTO
                    ? "La photo dépasse la limite autorisée de 5 Mo."
                    : "La vidéo dépasse la limite autorisée de 15 Mo (utilisez un lien YouTube pour les vidéos plus longues).";
            throw new BusinessException(msg);
        }

        String relPath = groupeId + "/" + activiteId + "-" + UUID.randomUUID() + "." + detected.extension();
        Path target = rootDir.resolve(relPath).normalize();
        if (!target.startsWith(rootDir)) {
            throw new BusinessException("Chemin de stockage média invalide.");
        }

        try {
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(target, contenu);
            return new MediaEnregistre(detected.typeMedia(), detected.contentType(), relPath, contenu.length);
        } catch (IOException e) {
            throw new BusinessException("Impossible d'enregistrer le média : " + e.getMessage());
        }
    }

    public MediaCharge charger(String cheminRelatif, String contentType, String nomFichier) {
        Path target = rootDir.resolve(cheminRelatif).normalize();
        if (!target.startsWith(rootDir) || !Files.exists(target)) {
            throw new NotFoundException("Média introuvable : " + nomFichier);
        }
        try {
            return new MediaCharge(Files.readAllBytes(target), contentType, nomFichier);
        } catch (IOException e) {
            throw new BusinessException("Impossible de lire le fichier média.");
        }
    }

    public void supprimerSilencieusement(String cheminRelatif) {
        if (cheminRelatif == null || cheminRelatif.isBlank()) {
            return;
        }
        try {
            Path target = rootDir.resolve(cheminRelatif).normalize();
            if (target.startsWith(rootDir)) {
                Files.deleteIfExists(target);
            }
        } catch (IOException ignored) {
            // Nettoyage best-effort
        }
    }

    private record DetectedMedia(TypeMediaActivite typeMedia, String extension, String contentType) {
    }

    static DetectedMedia detecterFormat(byte[] data) {
        // JPEG
        if (data.length >= 3
                && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xD8
                && (data[2] & 0xFF) == 0xFF) {
            return new DetectedMedia(TypeMediaActivite.PHOTO, "jpg", "image/jpeg");
        }
        // PNG
        if (data.length >= 4
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47) {
            return new DetectedMedia(TypeMediaActivite.PHOTO, "png", "image/png");
        }
        // WebP
        if (data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return new DetectedMedia(TypeMediaActivite.PHOTO, "webp", "image/webp");
        }
        // MP4 / MOV (ISO Base Media File Format : "ftyp" à l'offset 4)
        if (data.length >= 12
                && data[4] == 'f' && data[5] == 't' && data[6] == 'y' && data[7] == 'p') {
            return new DetectedMedia(TypeMediaActivite.VIDEO, "mp4", "video/mp4");
        }
        // WebM / Matroska (EBML header 1A 45 DF A3)
        if (data.length >= 4
                && (data[0] & 0xFF) == 0x1A
                && (data[1] & 0xFF) == 0x45
                && (data[2] & 0xFF) == 0xDF
                && (data[3] & 0xFF) == 0xA3) {
            return new DetectedMedia(TypeMediaActivite.VIDEO, "webm", "video/webm");
        }
        throw new BusinessException(
                "Format non supporté. Utilisez une photo (JPEG, PNG, WebP max 5 Mo) ou une vidéo (MP4, WebM max 15 Mo).");
    }
}
