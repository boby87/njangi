package com.njangi.finances.paiement.service;

import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.paiement.dto.PreuveUploadResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PreuveStockageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Upload d'une image PNG valide et relecture sécurisée")
    void testUploadEtChargementPngValide() {
        PreuveStockageService service = new PreuveStockageService(tempDir.toString());
        byte[] pngHeader = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0x01, 0x02};
        MockMultipartFile file = new MockMultipartFile("fichier", "recu.png", "image/png", pngHeader);

        PreuveUploadResponse response = service.stocker(file);

        assertThat(response.nomFichier()).startsWith("preuve-").endsWith(".png");
        assertThat(response.url()).isEqualTo("/api/v1/paiements/preuves/" + response.nomFichier());
        assertThat(response.tailleOctets()).isEqualTo(pngHeader.length);

        Resource loaded = service.charger(response.nomFichier());
        assertThat(loaded.exists()).isTrue();
    }

    @Test
    @DisplayName("Rejet d'un fichier falsifié dont la signature magique ne correspond pas au MIME")
    void testRejetSignatureInvalide() {
        PreuveStockageService service = new PreuveStockageService(tempDir.toString());
        MockMultipartFile fakeJpg = new MockMultipartFile("fichier", "evil.jpg", "image/jpeg", "<html>not-a-jpg</html>".getBytes());

        assertThatThrownBy(() -> service.stocker(fakeJpg))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("contenu réel");
    }

    @Test
    @DisplayName("Rejet d'une tentative de path traversal lors de la lecture")
    void testRejetPathTraversal() {
        PreuveStockageService service = new PreuveStockageService(tempDir.toString());

        assertThatThrownBy(() -> service.charger("../secret.txt"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
