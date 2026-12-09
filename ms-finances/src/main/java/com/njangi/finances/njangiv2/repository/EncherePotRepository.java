package com.njangi.finances.njangiv2.repository;

import com.njangi.finances.njangiv2.entity.EncherePot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EncherePotRepository extends JpaRepository<EncherePot, UUID> {
    List<EncherePot> findByGroupeIdOrderByOuverteLeDesc(UUID groupeId);
}
