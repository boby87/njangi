package com.njangi.gouvernance.service;

import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.NotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Stockage sécurisé des blasons / logos personnalisés par tontine.
 * Valide les magic-bytes (JPEG, PNG, WebP) et limite la taille à 2 Mo.
 */
@Service
public class BlasonStorageService {

    private static final long MAX_SIZE_BYTES = 2L * 1024L * 1024L;
    private final Path rootDir;

    public BlasonStorageService(@Value("${njangi.gouvernance.blasons-dir:/app/uploads/blasons}") String dir) {
        this.rootDir = Path.of(dir).toAbsolutePath().normalize();
    }

    public record BlasonCharge(byte[] contenu, String contentType) {
        public BlasonCharge {
            contenu = contenu != null ? contenu.clone() : new byte[0];
        }

        @Override
        public byte[] contenu() {
            return contenu.clone();
        }
    }

    public String enregistrer(UUID groupeId, byte[] contenu) {
        if (contenu == null || contenu.length == 0) {
            throw new BusinessException("Le fichier blason est vide.");
        }
        if (contenu.length > MAX_SIZE_BYTES) {
            throw new BusinessException("Le blason de la tontine ne doit pas dépasser 2 Mo.");
        }

        String ext = detecterExtension(contenu);
        try {
            Files.createDirectories(rootDir);
            // Nettoyer les anciennes extensions pour ce groupe
            for (String candidate : new String[]{"jpg", "png", "webp"}) {
                Path old = rootDir.resolve(groupeId + "." + candidate).normalize();
                if (old.startsWith(rootDir)) {
                    Files.deleteIfExists(old);
                }
            }
            Path target = rootDir.resolve(groupeId + "." + ext).normalize();
            if (!target.startsWith(rootDir)) {
                throw new BusinessException("Chemin de stockage blason invalide.");
            }
            Files.write(target, contenu);
            return "/api/v1/groupes/" + groupeId + "/blason";
        } catch (IOException e) {
            throw new BusinessException("Impossible d'enregistrer le blason : " + e.getMessage());
        }
    }

    public BlasonCharge charger(UUID groupeId) {
        String[][] candidates = {
                {"png", "image/png"},
                {"jpg", "image/jpeg"},
                {"webp", "image/webp"}
        };
        for (String[] c : candidates) {
            Path p = rootDir.resolve(groupeId + "." + c[0]).normalize();
            if (p.startsWith(rootDir) && Files.exists(p)) {
                try {
                    return new BlasonCharge(Files.readAllBytes(p), c[1]);
                } catch (IOException e) {
                    throw new BusinessException("Erreur lors de la lecture du blason.");
                }
            }
        }
        throw new NotFoundException("Blason du groupe", groupeId);
    }

    static String detecterExtension(byte[] data) {
        if (data.length >= 3
                && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xD8
                && (data[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (data.length >= 4
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47) {
            return "png";
        }
        if (data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return "webp";
        }
        throw new BusinessException("Format d'image non supporté pour le blason. Utilisez JPEG, PNG ou WebP.");
    }
}
