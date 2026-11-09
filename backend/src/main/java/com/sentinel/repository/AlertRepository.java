package com.sentinel.repository;

import com.sentinel.model.entity.AlertEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface AlertRepository extends JpaRepository<AlertEntity, String> {

    List<AlertEntity> findAllByOrderByCreatedAtDesc();

    boolean existsByFingerprint(String fingerprint);

    List<AlertEntity> findByTypeOrderByCreatedAtDesc(String type);

    @Query("SELECT a FROM AlertEntity a WHERE a.createdAt >= :since ORDER BY a.createdAt DESC")
    List<AlertEntity> findRecentAlerts(@Param("since") Instant since);

    long countByCreatedAtAfter(Instant since);
}