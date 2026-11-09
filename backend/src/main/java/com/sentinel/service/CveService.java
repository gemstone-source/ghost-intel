package com.sentinel.service;

import com.sentinel.config.CveFeatureProperties;
import com.sentinel.model.dto.*;
import com.sentinel.model.entity.*;
import com.sentinel.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Orchestrates CVE data for the API layer: filtered/sorted list, detail with
 * linked articles and PoC links, and batch CVE-summary lookups for article
 * cards. Delegates enrichment to the dedicated enrichment services.
 *
 * <p>PoC handling is strictly LINK-ONLY — this service never downloads, stores,
 * or executes PoC code. It only reads exploit URLs already persisted by
 * {@link ExploitDiscoveryService} (which stores URLs + metadata only).
 */
@Service
public class CveService {

    private static final Logger log = LoggerFactory.getLogger(CveService.class);

    private final CveRepository cveRepository;
    private final ArticleCveRepository articleCveRepository;
    private final NewsArticleRepository newsArticleRepository;
    private final ArticleExploitRepository exploitRepository;
    private final NvdEnrichmentService nvdEnrichmentService;
    private final EpssEnrichmentService epssEnrichmentService;
    private final KevEnrichmentService kevEnrichmentService;
    private final CveFeatureProperties props;

    public CveService(CveRepository cveRepository,
                      ArticleCveRepository articleCveRepository,
                      NewsArticleRepository newsArticleRepository,
                      ArticleExploitRepository exploitRepository,
                      NvdEnrichmentService nvdEnrichmentService,
                      EpssEnrichmentService epssEnrichmentService,
                      KevEnrichmentService kevEnrichmentService,
                      CveFeatureProperties props) {
        this.cveRepository = cveRepository;
        this.articleCveRepository = articleCveRepository;
        this.newsArticleRepository = newsArticleRepository;
        this.exploitRepository = exploitRepository;
        this.nvdEnrichmentService = nvdEnrichmentService;
        this.epssEnrichmentService = epssEnrichmentService;
        this.kevEnrichmentService = kevEnrichmentService;
        this.props = props;
    }

    public boolean isFeatureEnabled() {
        return props.isEnabled();
    }

    /**
     * List CVEs with optional filters and sorting. Pagination is in-memory
     * (the CVE set is small enough for Phase 1).
     */
    public PaginatedResponse<CveDto> listCves(String severity, boolean kevOnly,
                                              boolean hasPocOnly, String sort,
                                              int page, int size) {
        List<CveEntity> all = cveRepository.findAll();
        Set<String> articlesWithExploits = getArticleIdsWithExploits();

        List<CveDto> dtos = all.stream()
            .map(cve -> toDto(cve, articlesWithExploits))
            .filter(dto -> severity == null || severity.isBlank()
                || severity.equalsIgnoreCase(dto.cvssSeverity()))
            .filter(dto -> !kevOnly || dto.kevFlag())
            .filter(dto -> !hasPocOnly || dto.hasPoc())
            .sorted(comparator(sort))
            .toList();

        int total = dtos.size();
        int safePage = Math.max(page, 1);
        int safeSize = Math.max(Math.min(size, 100), 1);
        int from = Math.min((safePage - 1) * safeSize, total);
        int to = Math.min(from + safeSize, total);
        List<CveDto> pageItems = total > 0 ? dtos.subList(from, to) : List.of();

        return PaginatedResponse.of(pageItems, total, safePage, safeSize);
    }

    /**
     * CVE detail with linked articles and PoC links (URLs only).
     */
    @Transactional
    public CveDetailDto getCveDetail(String cveId) {
        CveEntity cve = cveRepository.findById(cveId.toUpperCase()).orElse(null);
        if (cve == null) return null;

        List<String> articleIds = articleCveRepository.findArticleIdsByCveId(cve.getId());

        List<CveDetailDto.LinkedArticleDto> linkedArticles = articleIds.stream()
            .map(newsArticleRepository::findById)
            .filter(Optional::isPresent)
            .map(Optional::get)
            .map(e -> new CveDetailDto.LinkedArticleDto(
                e.getId(), e.getTitle(), e.getLink(), e.getSource(), e.getPublishedAt()))
            .toList();

        List<CveDetailDto.PocLinkDto> pocLinks = articleIds.stream()
            .flatMap(aid -> exploitRepository.findByArticleIdOrderByRatingDesc(aid).stream())
            .map(e -> new CveDetailDto.PocLinkDto(
                e.getId(), e.getExploitTitle(), e.getExploitUrl(), e.getSource(), e.getType()))
            .distinct()
            .limit(50)
            .toList();

        Instant firstSeen = articleCveRepository.findFirstSeenByCveId(cve.getId());

        return new CveDetailDto(
            cve.getId(), cve.getCvssScore(), cve.getCvssSeverity(),
            cve.getEpssScore(), cve.getEpssPercentile(),
            cve.isKevFlag(), cve.getKevDateAdded(), cve.getKevDueDate(),
            cve.getDescription(), cve.getPublished(), cve.getLastEnriched(),
            firstSeen, linkedArticles, pocLinks
        );
    }

    /**
     * Batch CVE-summary lookup for a set of article IDs — used by the frontend
     * to render severity/KEV/EPSS badges on article cards.
     */
    public Map<String, List<CveSummaryDto>> getCveSummariesForArticles(List<String> articleIds) {
        if (articleIds == null || articleIds.isEmpty()) return Map.of();
        Map<String, List<CveSummaryDto>> result = new HashMap<>();
        for (String articleId : articleIds) {
            List<String> cveIds = articleCveRepository.findCveIdsByArticleId(articleId);
            if (cveIds.isEmpty()) continue;
            List<CveSummaryDto> summaries = cveIds.stream()
                .map(cveRepository::findById)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .map(this::toSummary)
                .toList();
            if (!summaries.isEmpty()) {
                result.put(articleId, summaries);
            }
        }
        return result;
    }

    public int triggerNvdEnrich(int limit) {
        return nvdEnrichmentService.batchEnrich(limit);
    }

    public int triggerEpssRefresh() {
        return epssEnrichmentService.refreshAll();
    }

    public int triggerKevRefresh() {
        return kevEnrichmentService.refreshKev();
    }

    @Transactional
    public void enrichOnDemand(String cveId) {
        nvdEnrichmentService.enrichCve(cveId);
        epssEnrichmentService.enrichSingle(cveId);
    }

    // --- helpers ---

    private Set<String> getArticleIdsWithExploits() {
        try {
            List<ArticleExploitEntity> all = exploitRepository.findAll();
            return all.stream()
                .map(ArticleExploitEntity::getArticleId)
                .collect(Collectors.toSet());
        } catch (Exception e) {
            return Set.of();
        }
    }

    private CveDto toDto(CveEntity cve, Set<String> articlesWithExploits) {
        List<String> articleIds = articleCveRepository.findArticleIdsByCveId(cve.getId());
        int articleCount = articleIds.size();
        boolean hasPoc = articleIds.stream().anyMatch(articlesWithExploits::contains);
        Instant firstSeen = articleCveRepository.findFirstSeenByCveId(cve.getId());
        return new CveDto(
            cve.getId(), cve.getCvssScore(), cve.getCvssSeverity(),
            cve.getEpssScore(), cve.getEpssPercentile(),
            cve.isKevFlag(), cve.getKevDateAdded(), cve.getKevDueDate(),
            cve.getDescription(), cve.getPublished(), cve.getLastEnriched(),
            firstSeen, articleCount, hasPoc
        );
    }

    private CveSummaryDto toSummary(CveEntity cve) {
        return new CveSummaryDto(
            cve.getId(), cve.getCvssSeverity(), cve.getCvssScore(),
            cve.getEpssPercentile(), cve.isKevFlag()
        );
    }

    private Comparator<CveDto> comparator(String sort) {
        if (sort == null) sort = "cvss";
        return switch (sort) {
            case "epss" -> Comparator.comparing(CveDto::epssPercentile,
                    Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(CveDto::id);
            case "kev" -> Comparator.comparing(CveDto::kevFlag, Comparator.reverseOrder())
                .thenComparing(CveDto::id);
            case "firstSeen" -> Comparator.comparing(CveDto::firstSeen,
                    Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(CveDto::id);
            case "id" -> Comparator.comparing(CveDto::id);
            default -> Comparator.comparing(CveDto::cvssScore,
                    Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(CveDto::id);
        };
    }
}