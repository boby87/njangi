package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.VitrineDtos.*;
import com.njangi.gouvernance.entity.*;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.repository.ActiviteGroupeRepository;
import com.njangi.gouvernance.repository.GroupeMembreRepository;
import com.njangi.gouvernance.repository.GroupeRepository;
import com.njangi.gouvernance.repository.MediaActiviteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VitrineActiviteServiceTest {

    @TempDir
    Path tempDir;

    @Mock private GroupeRepository groupeRepository;
    @Mock private GroupeMembreRepository groupeMembreRepository;
    @Mock private ActiviteGroupeRepository activiteRepository;
    @Mock private MediaActiviteRepository mediaRepository;
    @Mock private RbacGouvernanceService rbacService;

    @Test
    void filtreActivitesPubliquesPourVisiteurEtAutorisePublicationBureauAvecPhotoEtVideo() {
        ActiviteMediaStorageService storage = new ActiviteMediaStorageService(tempDir.toString());
        VitrineActiviteService service = new VitrineActiviteService(
                groupeRepository, groupeMembreRepository, activiteRepository, mediaRepository, storage, rbacService
        );

        UUID groupeId = UUID.randomUUID();
        UUID presidentId = UUID.randomUUID();
        Groupe g = new Groupe();
        g.setId(groupeId);
        g.setSlug("solidarite-douala-a1b2");
        g.setNom("Solidarité Douala");
        g.setTypeSiege(TypeSiege.ROTATIF);
        g.setFrequenceReunion("MENSUELLE");
        g.setCodeInvitation("NJG-SOLIDA-A1B2");

        ActiviteGroupe pub = new ActiviteGroupe();
        pub.setId(UUID.randomUUID());
        pub.setGroupeId(groupeId);
        pub.setTitre("Sortie plage de Kribi");
        pub.setCategorie(CategorieActivite.SORTIE);
        pub.setVisibilite(VisibiliteActivite.PUBLIC);
        pub.setDateEvenement(LocalDate.now());
        pub.setAuteurNom("Jean-Paul Mbarga");

        when(groupeRepository.findBySlugIgnoreCase("solidarite-douala-a1b2")).thenReturn(Optional.of(g));
        when(groupeMembreRepository.countByGroupeIdAndStatut(groupeId, StatutMembreGroupe.ACTIF)).thenReturn(12L);
        when(activiteRepository.findByGroupeIdAndVisibiliteOrderByDateEvenementDescCreatedAtDesc(
                groupeId, VisibiliteActivite.PUBLIC)).thenReturn(List.of(pub));
        when(mediaRepository.findByActiviteIdOrderByCreatedAtAsc(pub.getId())).thenReturn(List.of());

        // Visiteur anonyme -> voit uniquement PUBLIC, peutPublier=false
        VitrineGroupeDto vitrinePublique = service.obtenirVitrine("solidarite-douala-a1b2", null);
        assertFalse(vitrinePublique.estMembre());
        assertFalse(vitrinePublique.peutPublier());
        assertEquals(1, vitrinePublique.activites().size());

        // Stockage JPEG valide & MP4 valide, rejet d'un fichier texte
        byte[] fakeJpg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 0x10};
        byte[] fakeMp4 = new byte[]{0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
        when(activiteRepository.findById(pub.getId())).thenReturn(Optional.of(pub));
        when(mediaRepository.save(any(MediaActivite.class))).thenAnswer(inv -> {
            MediaActivite m = inv.getArgument(0);
            m.setId(UUID.randomUUID());
            return m;
        });

        MediaActiviteDto photoDto = service.ajouterMedia(pub.getId(), "kribi.jpg", fakeJpg, "Photo de groupe", presidentId);
        assertEquals("PHOTO", photoDto.typeMedia());

        MediaActiviteDto videoDto = service.ajouterMedia(pub.getId(), "ambiance.mp4", fakeMp4, "Vidéo sortie", presidentId);
        assertEquals("VIDEO", videoDto.typeMedia());

        assertThrows(BusinessException.class, () ->
                service.ajouterMedia(pub.getId(), "hack.exe",
                        "MZ-not-media".getBytes(java.nio.charset.StandardCharsets.UTF_8), null, presidentId));
    }
}
