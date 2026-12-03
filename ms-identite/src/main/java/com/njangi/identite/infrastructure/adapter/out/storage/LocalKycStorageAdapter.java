package com.njangi.identite.infrastructure.adapter.out.storage;

import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.port.out.KycStoragePort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Component
public class LocalKycStorageAdapter implements KycStoragePort {

    private final Path rootDir;

    public LocalKycStorageAdapter(@Value("${njangi.kyc.upload-dir:/app/uploads/kyc}") String uploadDir) {
        this.rootDir = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    @Override
    public String stocker(UUID utilisateurId, byte[] contenu, String extension) {
        try {
            String safeExt = extension.replaceAll("[^a-zA-Z0-9]", "");
            String filename = "kyc-" + UUID.randomUUID() + "." + safeExt;
            Path userDir = rootDir.resolve(utilisateurId.toString()).normalize();
            if (!userDir.startsWith(rootDir)) {
                throw new BusinessException("Chemin de stockage KYC invalide.");
            }
            Files.createDirectories(userDir);
            Path target = userDir.resolve(filename).normalize();
            if (!target.startsWith(userDir)) {
                throw new BusinessException("Nom de fichier KYC invalide.");
            }
            Files.write(target, contenu);
            return utilisateurId + "/" + filename;
        } catch (IOException e) {
            throw new BusinessException("Erreur d'enregistrement sécurisé du document KYC : " + e.getMessage());
        }
    }

    @Override
    public byte[] lire(String cheminRelatif) {
        try {
            Path target = rootDir.resolve(cheminRelatif).normalize();
            if (!target.startsWith(rootDir) || !Files.exists(target)) {
                throw new BusinessException("Document KYC introuvable sur le stockage sécurisé.");
            }
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw new BusinessException("Impossible de lire le document KYC : " + e.getMessage());
        }
    }
}
