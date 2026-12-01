package com.njangi.gouvernance.service;

import com.njangi.gouvernance.entity.GroupeMembre;
import com.njangi.gouvernance.entity.RoleMembre;
import com.njangi.gouvernance.entity.StatutMembreGroupe;
import com.njangi.gouvernance.exception.ForbiddenException;
import com.njangi.gouvernance.repository.GroupeMembreRepository;
import com.njangi.gouvernance.repository.ReunionRepository;
import com.njangi.gouvernance.repository.SessionTontineRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RbacGouvernanceServiceTest {

    @Mock
    private GroupeMembreRepository groupeMembreRepository;
    @Mock
    private SessionTontineRepository sessionRepository;
    @Mock
    private ReunionRepository reunionRepository;

    private RbacGouvernanceService rbacService;

    @BeforeEach
    void setUp() {
        rbacService = new RbacGouvernanceService(groupeMembreRepository, sessionRepository, reunionRepository);
    }

    @Test
    @DisplayName("Autorise un Président actif sur une action réservée au bureau")
    void testAutorisePresidentActif() {
        UUID groupeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        GroupeMembre gm = new GroupeMembre();
        gm.setGroupeId(groupeId);
        gm.setMembreId(userId);
        gm.setRole(RoleMembre.PRESIDENT);
        gm.setStatut(StatutMembreGroupe.ACTIF);

        when(groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, userId)).thenReturn(Optional.of(gm));

        assertThatCode(() -> rbacService.verifierRole(groupeId, userId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Refuse (403) un simple Membre sur une action réservée au Président/Trésorier")
    void testRefuseMembreSimple() {
        UUID groupeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        GroupeMembre gm = new GroupeMembre();
        gm.setGroupeId(groupeId);
        gm.setMembreId(userId);
        gm.setRole(RoleMembre.MEMBRE);
        gm.setStatut(StatutMembreGroupe.ACTIF);

        when(groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, userId)).thenReturn(Optional.of(gm));

        assertThatThrownBy(() -> rbacService.verifierRole(groupeId, userId, RoleMembre.PRESIDENT, RoleMembre.TRESORIER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("MEMBRE");
    }

    @Test
    @DisplayName("Refuse (403) un utilisateur extérieur au groupe")
    void testRefuseNonMembre() {
        UUID groupeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> rbacService.verifierRole(groupeId, userId, RoleMembre.PRESIDENT))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("pas membre");
    }
}
