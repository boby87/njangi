package com.njangi.gouvernance.service;

import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GroupeDocumentStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void enregistreEtChargeUnPdfValidePourStatutsEtReglement() {
        GroupeDocumentStorageService service = new GroupeDocumentStorageService(tempDir.toString());
        UUID groupeId = UUID.randomUUID();
        byte[] pdfBytes = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.UTF_8);

        String urlStatuts = service.enregistrerPdf(groupeId, "statuts", pdfBytes);
        assertEquals("/api/v1/groupes/" + groupeId + "/documents/statuts", urlStatuts);

        GroupeDocumentStorageService.DocumentCharge charge = service.chargerPdf(groupeId, "statuts");
        assertEquals("application/pdf", charge.contentType());
        assertEquals("statuts-tontine.pdf", charge.nomFichier());
        assertArrayEquals(pdfBytes, charge.contenu());

        String urlReglement = service.enregistrerPdf(groupeId, "reglement", pdfBytes);
        assertEquals("/api/v1/groupes/" + groupeId + "/documents/reglement", urlReglement);
    }

    @Test
    void rejetteFichierNonPdfEtTypeInconnu() {
        GroupeDocumentStorageService service = new GroupeDocumentStorageService(tempDir.toString());
        UUID groupeId = UUID.randomUUID();
        byte[] notPdf = "Ceci n'est pas un PDF".getBytes(StandardCharsets.UTF_8);

        assertThrows(BusinessException.class, () -> service.enregistrerPdf(groupeId, "statuts", notPdf));
        assertThrows(BusinessException.class, () -> service.enregistrerPdf(groupeId, "autre", "%PDF-1.4".getBytes(StandardCharsets.UTF_8)));
        assertThrows(NotFoundException.class, () -> service.chargerPdf(groupeId, "reglement"));
    }
}
