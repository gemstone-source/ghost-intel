package com.sentinel.repository;

import com.sentinel.model.entity.PoCEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface PoCRepository extends JpaRepository<PoCEntity, String> {

    List<PoCEntity> findByCveIdOrderByFirstSeenDesc(String cveId);

    long countByCveId(String cveId);

    boolean existsByCveId(String cveId);

    @Query("SELECT p FROM PoCEntity p ORDER BY p.firstSeen DESC")
    List<PoCEntity> findAllOrderByFirstSeenDesc();

    @Query("SELECT p FROM PoCEntity p WHERE p.source = :source ORDER BY p.firstSeen DESC")
    List<PoCEntity> findBySourceOrderByFirstSeenDesc(@Param("source") String source);

    @Query("SELECT DISTINCT p.cveId FROM PoCEntity p WHERE p.cveId IN :cveIds")
    List<String> findCveIdsWithPocs(@Param("cveIds") List<String> cveIds);

    @Query("SELECT COUNT(p) FROM PoCEntity p WHERE p.firstSeen >= :since")
    long countByFirstSeenAfter(@Param("since") Instant since);
}