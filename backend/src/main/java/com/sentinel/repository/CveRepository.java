package com.sentinel.repository;

import com.sentinel.model.entity.CveEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface CveRepository extends JpaRepository<CveEntity, String> {

    List<CveEntity> findByKevFlagTrue();

    long countByKevFlagTrue();

    @Query("SELECT c FROM CveEntity c WHERE c.lastEnriched IS NULL " +
           "OR c.lastEnriched < :cutoff ORDER BY c.id")
    List<CveEntity> findStaleCves(@Param("cutoff") Instant cutoff,
                                  org.springframework.data.domain.Pageable pageable);

    @Query("SELECT c.id FROM CveEntity c WHERE c.kevFlag = true")
    List<String> findKevCveIds();
}