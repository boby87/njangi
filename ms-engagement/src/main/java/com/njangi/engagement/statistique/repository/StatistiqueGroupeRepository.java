package com.njangi.engagement.statistique.repository;

import com.njangi.engagement.statistique.entity.StatistiqueGroupe;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface StatistiqueGroupeRepository extends JpaRepository<StatistiqueGroupe, UUID> {

    List<StatistiqueGroupe> findByGroupeIdOrderByCalculeLeDesc(UUID groupeId);

    Optional<StatistiqueGroupe> findByGroupeIdAndSessionId(UUID groupeId, UUID sessionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StatistiqueGroupe s WHERE s.groupeId = :groupeId AND s.sessionId = :sessionId")
    Optional<StatistiqueGroupe> findByGroupeIdAndSessionIdForUpdate(@Param("groupeId") UUID groupeId,
                                                                    @Param("sessionId") UUID sessionId);

    @Modifying
    @Query(value = """
            INSERT INTO engagement.statistique_groupe
                (id, groupe_id, session_id, total_collecte, total_decaisse, solde_caisse,
                 total_penalites, total_cash, total_momo, nb_membres, nb_reunions,
                 taux_participation, taux_presence, calcule_le)
            VALUES
                (gen_random_uuid(), :groupeId, :sessionId, 0, 0, 0, 0, 0, 0, 0, 0, 100, 100, NOW())
            ON CONFLICT (groupe_id, session_id) DO NOTHING
            """, nativeQuery = true)
    void ensureRowExists(@Param("groupeId") UUID groupeId, @Param("sessionId") UUID sessionId);

    Optional<StatistiqueGroupe> findTopByGroupeIdOrderByCalculeLeDesc(UUID groupeId);

    boolean existsByGroupeIdAndSessionId(UUID groupeId, UUID sessionId);
}
