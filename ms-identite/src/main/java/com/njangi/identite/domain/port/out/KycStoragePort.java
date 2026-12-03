package com.njangi.identite.domain.port.out;

import java.util.UUID;

public interface KycStoragePort {

    String stocker(UUID utilisateurId, byte[] contenu, String extension);

    byte[] lire(String cheminRelatif);
}
