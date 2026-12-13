package com.njangi.identite.domain.exception;

/**
 * Exception domaine pure (zéro dépendance Spring) levée lors d'un accès refusé (RBAC / anti-IDOR).
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
