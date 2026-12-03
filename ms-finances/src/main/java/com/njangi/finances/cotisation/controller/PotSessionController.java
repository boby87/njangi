package com.njangi.finances.cotisation.controller;

import com.njangi.finances.common.ApiResponse;
import com.njangi.finances.cotisation.dto.AttribuerPotRequest;
import com.njangi.finances.cotisation.dto.ConfirmerReceptionPotRequest;
import com.njangi.finances.cotisation.dto.DecaisserPotRequest;
import com.njangi.finances.cotisation.dto.EchangerToursPotRequest;
import com.njangi.finances.cotisation.dto.PlanifierTourPotRequest;
import com.njangi.finances.cotisation.dto.PotSessionDto;
import com.njangi.finances.cotisation.service.PotSessionService;
import com.njangi.finances.security.FinancesRbacService;
import com.njangi.finances.security.FinancesTwoFactorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cotisations/pots")
@Tag(name = "Tours de Pot & Cagnottes", description = "Gestion du cycle de pot rotatif, ordre de passage, attribution et décaissement")
public class PotSessionController {

    private final PotSessionService potSessionService;
    private final FinancesRbacService rbacService;
    private final FinancesTwoFactorService twoFactorService;

    public PotSessionController(PotSessionService potSessionService,
                                FinancesRbacService rbacService,
                                FinancesTwoFactorService twoFactorService) {
        this.potSessionService = potSessionService;
        this.rbacService = rbacService;
        this.twoFactorService = twoFactorService;
    }

    @PostMapping("/planifier")
    @Operation(summary = "Planifier le tour de passage du pot pour une session complète (Président / Trésorier / Créateur)")
    public ResponseEntity<ApiResponse<List<PotSessionDto>>> planifierTourPot(
            @Valid @RequestBody PlanifierTourPotRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRole(request.groupeId(), acteurId, "PRESIDENT", "TRESORIER", "CREATEUR");
        List<PotSessionDto> dtos = potSessionService.planifierTourPot(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dtos, dtos.size() + " tours de pot planifiés avec succès"));
    }

    @PutMapping("/{id}/attribuer")
    @Operation(summary = "Attribuer le pot rotatif à un bénéficiaire lors d'une réunion (Président / Trésorier / Créateur)")
    public ResponseEntity<ApiResponse<PotSessionDto>> attribuerPot(
            @PathVariable UUID id,
            @Valid @RequestBody AttribuerPotRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        PotSessionDto pot = potSessionService.obtenirParId(id);
        rbacService.verifierRole(pot.groupeId(), acteurId, "PRESIDENT", "TRESORIER", "CREATEUR");
        PotSessionDto dto = potSessionService.attribuerPot(id, request);
        return ResponseEntity.ok(ApiResponse.success(dto, "Pot attribué avec succès"));
    }

    @PutMapping("/{id}/decaisser")
    @Operation(summary = "Enregistrer le décaissement du pot par le Trésorier avec validation 2FA OTP (F-23b)")
    public ResponseEntity<ApiResponse<PotSessionDto>> decaisserPot(
            @PathVariable UUID id,
            @Valid @RequestBody DecaisserPotRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        PotSessionDto pot = potSessionService.obtenirParId(id);
        rbacService.verifierRole(pot.groupeId(), acteurId, "TRESORIER", "PRESIDENT", "CREATEUR");
        twoFactorService.verifierOtpDecaissement(acteurId, authHeader, request.codeOtp2fa());
        PotSessionDto dto = potSessionService.decaisserPot(id, request);
        return ResponseEntity.ok(ApiResponse.success(dto, "Décaissement du pot enregistré avec succès"));
    }

    @PutMapping("/{id}/accuse-reception")
    @Operation(summary = "Confirmer l'accusé de réception d'un pot décaissé par le bénéficiaire (F-10)")
    public ResponseEntity<ApiResponse<PotSessionDto>> confirmerReceptionPot(
            @PathVariable UUID id,
            @RequestBody(required = false) ConfirmerReceptionPotRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        PotSessionDto dto = potSessionService.confirmerReceptionPot(id, acteurId, request);
        return ResponseEntity.ok(ApiResponse.success(dto, "Accusé de réception du pot confirmé avec succès"));
    }

    @PostMapping("/session/{sessionTontineId}/tirage-au-sort")
    @Operation(summary = "Exécuter un tirage au sort cryptographique SecureRandom sur les tours planifiés (F-06)")
    public ResponseEntity<ApiResponse<List<PotSessionDto>>> tirerAuSortTours(
            @PathVariable UUID sessionTontineId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        List<PotSessionDto> existants = potSessionService.obtenirPotsParSession(sessionTontineId);
        if (!existants.isEmpty()) {
            rbacService.verifierRole(existants.get(0).groupeId(), acteurId, "PRESIDENT", "TRESORIER", "CREATEUR");
        }
        List<PotSessionDto> dtos = potSessionService.tirerAuSortTours(sessionTontineId, acteurId);
        return ResponseEntity.ok(ApiResponse.success(dtos, "Tirage au sort cryptographique exécuté avec succès"));
    }

    @PostMapping("/echanger")
    @Operation(summary = "Échanger l'ordre de passage de deux tours planifiés (urgence / accord mutuel — F-06)")
    public ResponseEntity<ApiResponse<List<PotSessionDto>>> echangerTours(
            @Valid @RequestBody EchangerToursPotRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        PotSessionDto potA = potSessionService.obtenirParId(request.potSessionIdA());
        rbacService.verifierRole(potA.groupeId(), acteurId, "PRESIDENT", "TRESORIER", "CREATEUR");
        List<PotSessionDto> dtos = potSessionService.echangerTours(request, acteurId);
        return ResponseEntity.ok(ApiResponse.success(dtos, "Échange de tours enregistré avec succès"));
    }

    @GetMapping("/session/{sessionTontineId}")
    @Operation(summary = "Obtenir les tours de pot d'une session ordonnés par tour de passage")
    public ResponseEntity<ApiResponse<List<PotSessionDto>>> obtenirPotsParSession(
            @PathVariable UUID sessionTontineId) {
        List<PotSessionDto> dtos = potSessionService.obtenirPotsParSession(sessionTontineId);
        return ResponseEntity.ok(ApiResponse.success(dtos));
    }

    @GetMapping("/groupe/{groupeId}")
    @Operation(summary = "Obtenir tous les pots d'un groupe")
    public ResponseEntity<ApiResponse<List<PotSessionDto>>> obtenirPotsParGroupe(
            @PathVariable UUID groupeId) {
        List<PotSessionDto> dtos = potSessionService.obtenirPotsParGroupe(groupeId);
        return ResponseEntity.ok(ApiResponse.success(dtos));
    }

    @GetMapping("/membre/{membreId}")
    @Operation(summary = "Obtenir les pots bénéficiés par un membre")
    public ResponseEntity<ApiResponse<List<PotSessionDto>>> obtenirPotsParMembre(
            @PathVariable UUID membreId) {
        List<PotSessionDto> dtos = potSessionService.obtenirPotsParMembre(membreId);
        return ResponseEntity.ok(ApiResponse.success(dtos));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtenir le détail d'un tour de pot par ID")
    public ResponseEntity<ApiResponse<PotSessionDto>> obtenirParId(@PathVariable UUID id) {
        PotSessionDto dto = potSessionService.obtenirParId(id);
        return ResponseEntity.ok(ApiResponse.success(dto));
    }
}
