package io.openaev.orm;

import static io.openaev.aop.LoggingAspect.EXECUTION_TIME_THRESHOLD;
import static org.assertj.core.api.Assertions.assertThat;

import io.openaev.IntegrationTest;
import io.openaev.utils.mockUser.WithMockUser;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceUnit;
import java.util.List;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reusable abstract base for ORM performance and regression tests.
 *
 * <p>Subclasses only need to implement the seed/load contract. Two tests are provided
 * automatically:
 *
 * <ol>
 *   <li><b>Regression</b> — listing entities must NOT trigger collection loading (stays LAZY).
 *   <li><b>Performance</b> — loading a single entity with its full graph must stay within bounded
 *       query count and wall-clock time.
 * </ol>
 */
@SpringBootTest
@TestInstance(Lifecycle.PER_CLASS)
@Transactional
public abstract class OrmPerformanceTest extends IntegrationTest {

  @PersistenceUnit private EntityManagerFactory emf;

  // --- Infrastructure: Hibernate Statistics ---

  /** Enables Hibernate statistics, clears counters, and returns the fresh {@link Statistics}. */
  protected Statistics freshStatistics() {
    Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
    stats.setStatisticsEnabled(true);
    stats.clear();
    return stats;
  }

  /** Returns the number of prepared statements executed since the statistics were cleared. */
  protected long queryCount(Statistics stats) {
    return stats.getPrepareStatementCount();
  }

  /** Flushes pending writes and clears the first-level (L1) cache. */
  protected void clearCache() {
    entityManager.flush();
    entityManager.clear();
  }

  // --- Contract to implement per entity ---

  /** Name of the entity under test (used in assertion messages). */
  protected abstract String entityName();

  /** JPA entity class of the root entity. */
  protected abstract Class<?> entityClass();

  /** Number of entities created by {@link #seed()}. */
  protected abstract int seedCount();

  /**
   * Seeds entities with nested collections, flushes + clears the L1 cache, and returns the
   * persisted IDs.
   */
  protected abstract List<UUID> seed();

  /**
   * Loads a single entity by ID and forces a full traversal of the object graph (triggering any
   * lazy loading). Returns the total number of nodes loaded (for data-integrity assertions).
   */
  protected abstract int loadFullGraph(UUID id);

  /** Maximum number of SQL queries allowed for a full graph load. Override to tighten/relax. */
  protected int queryBudget() {
    return 20;
  }

  /** Maximum wall-clock milliseconds allowed for a full graph load. Override to tighten/relax. */
  protected long timeBudgetMs() {
    return EXECUTION_TIME_THRESHOLD;
  }

  // --- Provided tests ---

  @Test
  @WithMockUser(isAdmin = true)
  @DisplayName("Regression: listing entities does not trigger collection loading")
  void regression_listQuery_should_notLoadCollections() {
    seed();
    Statistics stats = freshStatistics();

    List<?> results =
        entityManager
            .createQuery("SELECT e FROM " + entityClass().getSimpleName() + " e", entityClass())
            .getResultList();
    long sqlCount = queryCount(stats);

    assertThat(results).hasSize(seedCount());
    assertThat(sqlCount)
        .as(
            "LAZY guard: listing %d %s entities must not trigger collection loading (got %d"
                + " queries)",
            seedCount(), entityName(), sqlCount)
        .isLessThanOrEqualTo(seedCount());
  }

  @Test
  @WithMockUser(isAdmin = true)
  @DisplayName("Performance: full graph load stays within query and time budgets")
  void performance_fullGraphLoad_should_stayWithinBudgets() {
    List<UUID> ids = seed();
    Statistics stats = freshStatistics();

    long startNs = System.nanoTime();

    int nodeCount = loadFullGraph(ids.get(0));
    long sqlCount = queryCount(stats);
    long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;

    assertThat(nodeCount)
        .as("%s full graph should contain at least one node", entityName())
        .isGreaterThan(0);

    assertThat(sqlCount)
        .as(
            "Query budget: %s full graph load must stay bounded (got %d queries)",
            entityName(), sqlCount)
        .isLessThanOrEqualTo(queryBudget());

    assertThat(elapsedMs)
        .as("Time budget: %s full graph load took %d ms", entityName(), elapsedMs)
        .isLessThan(timeBudgetMs());
  }
}
