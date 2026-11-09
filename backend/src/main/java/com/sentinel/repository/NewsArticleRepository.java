package com.sentinel.repository;

import com.sentinel.model.entity.NewsArticleEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface NewsArticleRepository extends JpaRepository<NewsArticleEntity, String> {

    // --- Sorting queries ---

    List<NewsArticleEntity> findAllByOrderByPublishedAtDesc();

    // --- Filtering by source ---

    List<NewsArticleEntity> findBySourceOrderByPublishedAtDesc(String source);

    long countBySource(String source);

    // --- Pagination support ---

    Page<NewsArticleEntity> findAllByOrderByPublishedAtDesc(Pageable pageable);

    Page<NewsArticleEntity> findBySourceOrderByPublishedAtDesc(String source, Pageable pageable);

    // --- Single article lookup ---

    Optional<NewsArticleEntity> findByIdAndSource(String id, String source);

    // --- Time-based queries ---

    List<NewsArticleEntity> findByPublishedAtAfterOrderByPublishedAtDesc(Instant cutoff);

    List<NewsArticleEntity> findByPublishedAtBetweenOrderByPublishedAtDesc(Instant start, Instant end);

    long countByPublishedAtAfter(Instant cutoff);

    long countByPublishedAtBetween(Instant start, Instant end);

    // --- Search queries ---

    @Query("SELECT n FROM NewsArticleEntity n WHERE " +
           "LOWER(n.title) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
           "LOWER(n.description) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "ORDER BY n.publishedAt DESC")
    List<NewsArticleEntity> searchByKeyword(@Param("query") String query, Pageable pageable);

    // --- Cleanup ---

    @Modifying
    @Query("DELETE FROM NewsArticleEntity n WHERE n.publishedAt < :cutoff")
    int deleteOlderThan(Instant cutoff);

    @Modifying
    @Query("DELETE FROM NewsArticleEntity n WHERE n.source = :source AND n.publishedAt < :cutoff")
    int deleteOlderThanBySource(@Param("source") String source, @Param("cutoff") Instant cutoff);
}