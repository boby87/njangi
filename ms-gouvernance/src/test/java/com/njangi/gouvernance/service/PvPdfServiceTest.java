package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.GroupeDto;
import com.njangi.gouvernance.dto.PresenceDto;
import com.njangi.gouvernance.dto.QuorumDto;
import com.njangi.gouvernance.dto.ReunionDto;
import com.njangi.gouvernance.entity.StatutGroupe;
import com.njangi.gouvernance.entity.StatutPresence;
import com.njangi.gouvernance.entity.StatutReunion;
import com.njangi.gouvernance.entity.TypeSiege;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PvPdfServiceTest {

    @Test
    @DisplayName("Génère un Procès-Verbal PDF valide (%PDF-) avec quorum et feuille d'émargement")
    void testGenererPvPdf() {
        PvPdfService service = new PvPdfService();
        UUID grpId = UUID.randomUUID();
        UUID reuId = UUID.randomUUID();

        ReunionDto reunion = new ReunionDto(
                reuId, grpId, UUID.randomUUID(), "Séance Mensuelle Mars 2026",
                LocalDateTime.now(), "Akwa, Douala", TypeSiege.ROTATIF, UUID.randomUUID(),
                StatutReunion.TERMINEE, "1. Appel\n2. Cotisations\n3. Attribution pot",
                "Séance tenue dans le calme. Pot attribué à l'unanimité.",
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                LocalDateTime.now(), LocalDateTime.now()
        );
        GroupeDto groupe = new GroupeDto(
                grpId, "Solidarité Akwa", "Tontine", UUID.randomUUID(),
                TypeSiege.ROTATIF, null, BigDecimal.valueOf(50000),
                "MENSUELLE", 15, "NJG-AKWA-1234", null,
                StatutGroupe.ACTIF, LocalDateTime.now(), LocalDateTime.now()
        );
        QuorumDto quorum = new QuorumDto(reuId, 10, 9, 1, 0, 0, 100.0, true);
        PresenceDto p1 = new PresenceDto(
                UUID.randomUUID(), reuId, UUID.randomUUID(), StatutPresence.PRESENT,
                LocalDateTime.now(), null, false, null, LocalDateTime.now()
        );

        byte[] pdf = service.genererPvPdf(reunion, groupe, quorum, List.of(p1));

        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }
}
