package com.njangi.gouvernance.controller;

import com.njangi.gouvernance.dto.ApiResponse;
import com.njangi.gouvernance.dto.EnvoyerMessageRequest;
import com.njangi.gouvernance.dto.MessageGroupeDto;
import com.njangi.gouvernance.service.ChatGroupeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/groupes/{groupeId}/chat")
@Tag(name = "Chat de Groupe & Annonces", description = "Messagerie par tontine, annonces épinglées du bureau et partage de documents (F-14)")
public class ChatGroupeController {

    private final ChatGroupeService chatService;

    public ChatGroupeController(ChatGroupeService chatService) {
        this.chatService = chatService;
    }

    @GetMapping("/messages")
    @Operation(summary = "Lister les messages récents d'une tontine (ou uniquement les nouveaux depuis 'apres')")
    public ResponseEntity<ApiResponse<List<MessageGroupeDto>>> listerMessages(
            @PathVariable UUID groupeId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @RequestParam(value = "apres", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime apres
    ) {
        return ResponseEntity.ok(ApiResponse.ok(chatService.listerMessages(groupeId, acteurId, apres)));
    }

    @GetMapping("/annonces")
    @Operation(summary = "Lister les annonces et messages épinglés d'une tontine")
    public ResponseEntity<ApiResponse<List<MessageGroupeDto>>> listerAnnonces(
            @PathVariable UUID groupeId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(chatService.listerAnnoncesEpinglees(groupeId, acteurId)));
    }

    @PostMapping("/messages")
    @Operation(summary = "Publier un message, un document ou une annonce officielle dans la tontine")
    public ResponseEntity<ApiResponse<MessageGroupeDto>> envoyerMessage(
            @PathVariable UUID groupeId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @Valid @RequestBody EnvoyerMessageRequest request
    ) {
        MessageGroupeDto dto = chatService.envoyerMessage(groupeId, acteurId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Message publié", dto));
    }

    @PatchMapping("/messages/{messageId}/epingle")
    @Operation(summary = "Épingler ou désépingler un message (Président / Secrétaire / Créateur)")
    public ResponseEntity<ApiResponse<MessageGroupeDto>> basculerEpingle(
            @PathVariable UUID groupeId,
            @PathVariable UUID messageId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        MessageGroupeDto dto = chatService.basculerEpingle(groupeId, messageId, acteurId);
        return ResponseEntity.ok(ApiResponse.ok("Statut d'épinglage mis à jour", dto));
    }

    @DeleteMapping("/messages/{messageId}")
    @Operation(summary = "Supprimer un message (auteur ou Président / Créateur)")
    public ResponseEntity<ApiResponse<Void>> supprimerMessage(
            @PathVariable UUID groupeId,
            @PathVariable UUID messageId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        chatService.supprimerMessage(groupeId, messageId, acteurId);
        return ResponseEntity.ok(ApiResponse.ok("Message supprimé", null));
    }
}
