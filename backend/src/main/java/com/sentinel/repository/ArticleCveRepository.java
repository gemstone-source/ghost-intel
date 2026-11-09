package com.sentinel.repository;

import com.sentinel.model.entity.ArticleCveEntity;
import com.sentinel.model.entity.ArticleCveId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface ArticleCveRepository extends JpaRepository<ArticleCveEntity, ArticleCveId> {

    List<ArticleCveEntity> findByIdArticleId(String articleId);

    List<ArticleCveEntity> findByIdCveId(String cveId);

    boolean existsByIdArticleId(String articleId);

    @Query("SELECT DISTINCT ac.id.cveId FROM ArticleCveEntity ac WHERE ac.id.articleId = :articleId")
    List<String> findCveIdsByArticleId(@Param("articleId") String articleId);

    @Query("SELECT DISTINCT ac.id.articleId FROM ArticleCveEntity ac WHERE ac.id.cveId = :cveId")
    List<String> findArticleIdsByCveId(@Param("cveId") String cveId);

    @Query("SELECT ac.id.cveId FROM ArticleCveEntity ac WHERE ac.id.articleId IN :articleIds")
    List<String> findCveIdsByArticleIds(@Param("articleIds") List<String> articleIds);

    @Query("SELECT MIN(ac.firstSeen) FROM ArticleCveEntity ac WHERE ac.id.cveId = :cveId")
    Instant findFirstSeenByCveId(@Param("cveId") String cveId);

    @Query("SELECT ac.id.articleId, COUNT(ac) FROM ArticleCveEntity ac " +
           "WHERE ac.id.articleId IN :articleIds GROUP BY ac.id.articleId")
    List<Object[]> countByArticleIds(@Param("articleIds") List<String> articleIds);
}