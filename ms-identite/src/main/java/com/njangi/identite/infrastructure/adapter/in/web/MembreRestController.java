package com.njangi.identite.infrastructure.adapter.in.web;

import com.njangi.identite.application.dto.AdhesionGroupeDto;
import com.njangi.identite.application.dto.MembreDto;
import com.njangi.identite.domain.exception.ForbiddenException;
import com.njangi.identite.domain.exception.NotFoundException;
import com.njangi.identite.domain.model.AdhesionGroupe;
import com.njangi.identite.domain.model.Membre;
import com.njangi.identite.domain.model.MembreId;
import com.njangi.identite.domain.model.RoleMembre;
import com.njangi.identite.domain.port.in.ConsulterMembreUseCase;
import com.njangi.identite.domain.port.in.GererAdhesionGroupeUseCase;
import com.njangi.identite.domain.port.in.InscrireMembreUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/membres")
@Tag(name = "Membres & Rôles", description = "Endpoints pour l'inscription, la consultation des profils et la gestion des rôles dynamiques par groupe (Njangi)")
public class MembreRestController {

    private final InscrireMembreUseCase inscrireMembreUseCase;
    private final ConsulterMembreUseCase consulterMembreUseCase;
    private final GererAdhesionGroupeUseCase gererAdhesionGroupeUseCase;

    public MembreRestController(
            InscrireMembreUseCase inscrireMembreUseCase,
            ConsulterMembreUseCase consulterMembreUseCase,
            GererAdhesionGroupeUseCase gererAdhesionGroupeUseCase
    ) {
        this.inscrireMembreUseCase = inscrireMembreUseCase;
        this.consulterMembreUseCase = consulterMembreUseCase;
        this.gererAdhesionGroupeUseCase = gererAdhesionGroupeUseCase;
    }

    public record InscrireMembreHttpRequest(
            @NotNull @Schema(description = "ID unique du compte Auth SSO/OTP", example = "550e8400-e29b-41d4-a716-446655440000")
            UUID authUtilisateurId,

            @NotBlank @Schema(description = "Nom de famille", example = "FOKOU")
            String nom,

            @NotBlank @Schema(description = "Prénom", example = "Jean-Paul")
            String prenom,

            @NotBlank @Schema(description = "Adresse email valide et unique", example = "jp.fokou@njangi.cm")
            String email,

            @NotBlank @Schema(description = "Numéro de téléphone camerounais (+2376XXXXXXXX) ou international E.164", example = "+237699123456")
            String telephone,

            @Schema(description = "Date de naissance", example = "1990-05-15")
            LocalDate dateNaissance,

            @Schema(description = "Adresse de résidence", example = "Quartier Bastos")
            String adresse,

            @Schema(description = "Ville de résidence", example = "Yaoundé")
            String ville
    ) {}

    public record AssignerRoleHttpRequest(
            @NotNull @Schema(description = "ID de l'adhésion au groupe", example = "123e4567-e89b-12d3-a456-426614174000")
            UUID adhesionId,

            @NotNull @Schema(description = "Nouveau rôle attribué dans le groupe", example = "TRESORIER")
            RoleMembre role
    ) {}

    public record AdhererGroupeHttpRequest(
            @NotNull @Schema(description = "ID de l'utilisateur", example = "550e8400-e29b-41d4-a716-446655440000")
            UUID utilisateurId,

            @NotNull @Schema(description = "ID du groupe de tontine", example = "6ba7b810-9dad-11d1-80b4-00c04fd430c8")
            UUID groupeId,

            @Schema(description = "Rôle initial dans le groupe", example = "MEMBRE")
            RoleMembre role
    ) {}

    @Operation(summary = "Lister tous les membres", description = "Retourne l'annuaire complet des membres inscrits sur la plateforme.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste récupérée avec succès")
    })
    @GetMapping
    public ResponseEntity<List<MembreDto>> getAll() {
        List<MembreDto> membres = consulterMembreUseCase.listerTous().stream()
                .map(MembreDto::fromDomain)
                .toList();
        return ResponseEntity.ok(membres);
    }

    @Operation(summary = "Consulter un membre par ID", description = "Retourne le profil détaillé d'un membre avec ses adhésions de groupe.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profil trouvé"),
            @ApiResponse(responseCode = "404", description = "Membre introuvable", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/{id}")
    public ResponseEntity<MembreDto> getById(
            @Parameter(description = "UUID du membre", required = true) @PathVariable UUID id
    ) {
        return consulterMembreUseCase.trouverParId(new MembreId(id))
                .map(m -> ResponseEntity.ok(MembreDto.fromDomain(m)))
                .orElseThrow(() -> new NotFoundException("Membre introuvable avec l'identifiant : " + id));
    }

    @Operation(summary = "Consulter un membre par son compte Auth", description = "Recherche un membre à partir de son identifiant d'authentification SSO/OTP.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profil trouvé"),
            @ApiResponse(responseCode = "404", description = "Membre introuvable pour ce compte", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/auth/{authUtilisateurId}")
    public ResponseEntity<MembreDto> getByAuthId(
            @Parameter(description = "UUID du compte Auth", required = true) @PathVariable UUID authUtilisateurId
    ) {
        return consulterMembreUseCase.trouverParAuthId(authUtilisateurId)
                .map(m -> ResponseEntity.ok(MembreDto.fromDomain(m)))
                .orElseThrow(() -> new NotFoundException("Membre introuvable pour le compte utilisateur : " + authUtilisateurId));
    }

    @Operation(summary = "Inscrire un nouveau membre", description = "Crée un membre en validant l'unicité du téléphone (+237... ou E.164) et de l'email.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Membre créé et événement Kafka publié sur identite.events"),
            @ApiResponse(responseCode = "400", description = "Validation échouée ou règle métier enfreinte", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping
    public ResponseEntity<MembreDto> create(@Valid @RequestBody InscrireMembreHttpRequest request) {
        Membre nouveau = inscrireMembreUseCase.inscrire(
                request.authUtilisateurId(),
                request.nom(),
                request.prenom(),
                request.email(),
                request.telephone(),
                request.dateNaissance(),
                request.adresse(),
                request.ville()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(MembreDto.fromDomain(nouveau));
    }

    @Operation(summary = "Adhérer à un groupe", description = "Inscrit un membre dans un groupe de tontine (RBAC : Bureau pour ajouter autrui ou rôle privilégié).")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Adhésion enregistrée"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (élévation de privilèges bloquée)")
    })
    @PostMapping("/adhesions")
    public ResponseEntity<AdhesionGroupeDto> adherer(
            @Valid @RequestBody AdhererGroupeHttpRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        RoleMembre roleDemande = request.role() != null ? request.role() : RoleMembre.MEMBRE;
        if (acteurId != null) {
            boolean acteurEstBureau = estBureauDansGroupe(acteurId, request.groupeId());
            boolean autoAdhesionSimpleMembre = acteurId.equals(request.utilisateurId())
                    && roleDemande == RoleMembre.MEMBRE;
            if (!acteurEstBureau && !autoAdhesionSimpleMembre) {
                throw new ForbiddenException(
                        "Accès refusé : seul le Président ou le Créateur du groupe peut ajouter un membre ou attribuer un rôle privilégié.");
            }
        }
        AdhesionGroupe adhesion = gererAdhesionGroupeUseCase.adhererAuGroupe(
                request.utilisateurId(),
                request.groupeId(),
                roleDemande
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(AdhesionGroupeDto.fromDomain(adhesion));
    }

    @Operation(summary = "Modifier le rôle dans un groupe", description = "Change le rôle d'un membre (Président / Créateur uniquement) et émet un événement Kafka sur identite.events.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rôle mis à jour et diffusé via Kafka"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (Président ou Créateur requis)"),
            @ApiResponse(responseCode = "404", description = "Adhésion introuvable", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PutMapping("/adhesions/role")
    public ResponseEntity<AdhesionGroupeDto> changerRole(
            @Valid @RequestBody AssignerRoleHttpRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        if (acteurId != null && !peutModifierAdhesion(acteurId, request.adhesionId())) {
            throw new ForbiddenException(
                    "Accès refusé : seul le Président ou le Créateur de la tontine peut modifier les rôles des membres.");
        }
        AdhesionGroupe maj = gererAdhesionGroupeUseCase.changerRole(request.adhesionId(), request.role());
        return ResponseEntity.ok(AdhesionGroupeDto.fromDomain(maj));
    }

    @Operation(summary = "Lister les membres d'un groupe", description = "Retourne la liste des adhésions et rôles associés à un groupe de tontine.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste des adhésions du groupe"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (non membre du groupe)")
    })
    @GetMapping("/groupes/{groupeId}/adhesions")
    public ResponseEntity<List<AdhesionGroupeDto>> getAdhesionsGroupe(
            @Parameter(description = "UUID du groupe", required = true) @PathVariable UUID groupeId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        List<AdhesionGroupe> membresGroupe = gererAdhesionGroupeUseCase.listerMembresGroupe(groupeId);
        if (acteurId != null && !membresGroupe.isEmpty()
                && membresGroupe.stream().noneMatch(a -> acteurId.equals(a.getUtilisateurId()))) {
            throw new ForbiddenException("Accès refusé : vous n'êtes pas membre de cette tontine.");
        }
        List<AdhesionGroupeDto> adhesions = membresGroupe.stream()
                .map(AdhesionGroupeDto::fromDomain)
                .toList();
        return ResponseEntity.ok(adhesions);
    }

    @Operation(summary = "Lister les groupes d'un utilisateur", description = "Retourne toutes les adhésions et rôles d'un utilisateur à travers ses tontines.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste des adhésions de l'utilisateur"),
            @ApiResponse(responseCode = "403", description = "Accès refusé (anti-IDOR)")
    })
    @GetMapping("/utilisateurs/{utilisateurId}/adhesions")
    public ResponseEntity<List<AdhesionGroupeDto>> getAdhesionsUtilisateur(
            @Parameter(description = "UUID de l'utilisateur", required = true) @PathVariable UUID utilisateurId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        if (acteurId != null && !acteurId.equals(utilisateurId)) {
            throw new ForbiddenException("Accès refusé : vous ne pouvez consulter que vos propres adhésions.");
        }
        List<AdhesionGroupeDto> adhesions = gererAdhesionGroupeUseCase.listerGroupesUtilisateur(utilisateurId).stream()
                .map(AdhesionGroupeDto::fromDomain)
                .toList();
        return ResponseEntity.ok(adhesions);
    }

    private boolean estBureauDansGroupe(UUID acteurId, UUID groupeId) {
        return gererAdhesionGroupeUseCase.listerMembresGroupe(groupeId).stream()
                .anyMatch(a -> acteurId.equals(a.getUtilisateurId())
                        && (a.getRole() == RoleMembre.PRESIDENT || a.getRole() == RoleMembre.CREATEUR));
    }

    private boolean peutModifierAdhesion(UUID acteurId, UUID adhesionId) {
        return gererAdhesionGroupeUseCase.listerGroupesUtilisateur(acteurId).stream()
                .filter(a -> a.getRole() == RoleMembre.PRESIDENT || a.getRole() == RoleMembre.CREATEUR)
                .map(AdhesionGroupe::getGroupeId)
                .distinct()
                .anyMatch(gid -> gererAdhesionGroupeUseCase.listerMembresGroupe(gid).stream()
                        .anyMatch(m -> adhesionId.equals(m.getId())));
    }
}
