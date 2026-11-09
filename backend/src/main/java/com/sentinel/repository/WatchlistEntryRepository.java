package com.sentinel.repository;

import com.sentinel.model.entity.WatchlistEntryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WatchlistEntryRepository extends JpaRepository<WatchlistEntryEntity, String> {

    List<WatchlistEntryEntity> findAllByOrderByCreatedAtAsc();

    boolean existsByKeywordIgnoreCase(String keyword);
}