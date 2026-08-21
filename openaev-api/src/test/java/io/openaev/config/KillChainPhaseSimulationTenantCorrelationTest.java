package io.openaev.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.openaev.database.model.KillChainPhase;
import io.openaev.database.repository.KillChainPhaseRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * The simulation-detail query reaches phases through {@code attack_patterns_kill_chain_phases},
 * which carries no tenant column: {@code can_access_tenant} only caps them at the request scope,
 * wider than the simulation's tenant for a multi-tenant caller. The query correlates the two
 * explicitly, and this pins it — with the scope filtering it composes with, never replaces.
 */
@SpringBootTest(properties = "openaev.tenant.active-tables=kill_chain_phases")
@DisplayName("simulation kill chain phases stay in the simulation's tenant")
class KillChainPhaseSimulationTenantCorrelationTest extends TenantIsolationIntegrationTest {

  private static final String OTHER_TENANT = "kcp-sim-other-tenant";
  private static final String EXERCISE = "kcp-sim-exercise";
  private static final String INJECT = "kcp-sim-inject";
  private static final String CONTRACT = "kcp-sim-contract";
  private static final String PATTERN = "kcp-sim-pattern";
  private static final String OWN_PHASE = "kcp-sim-phase-own";
  private static final String OTHER_PHASE = "kcp-sim-phase-other";

  @Autowired private KillChainPhaseRepository killChainPhaseRepository;

  private String simulationTenant;

  /**
   * The simulation and its whole inject chain stay on the default tenant, so the v1 filters still
   * covering them are satisfied and only the phases vary. Its single attack pattern links a phase
   * of that tenant AND one of another — the cross-tenant link the join table cannot prevent.
   */
  @BeforeEach
  void seedOneSimulationWhoseAttackPatternLinksTwoTenantsPhases() {
    seedTenant(OTHER_TENANT);
    insertExercise();
    simulationTenant = readSimulationTenant();
    insertPhase(OWN_PHASE, simulationTenant);
    insertPhase(OTHER_PHASE, OTHER_TENANT);
    insertAttackPattern();
    insertContract();
    insertContractPatternLink();
    insertPatternPhaseLink(OWN_PHASE);
    insertPatternPhaseLink(OTHER_PHASE);
    insertInject();
  }

  @Test
  @DisplayName("a scope holding both tenants returns the simulation's phase only")
  void multiTenantScopeStaysOnTheSimulationTenant() {
    setScope(simulationTenant + "," + OTHER_TENANT);
    assertEquals(
        List.of(OWN_PHASE),
        visiblePhaseIds(),
        "the other tenant's phase is in scope and linked to the same attack pattern; only the"
            + " correlation with the simulation's tenant keeps it out");
  }

  @Test
  @DisplayName("the correlation composes with the scope: an unscoped read stays fail-closed")
  void unscopedReadReturnsNothing() {
    setScope("");
    assertTrue(visiblePhaseIds().isEmpty());
  }

  private List<String> visiblePhaseIds() {
    return killChainPhaseRepository.findDistinctByExerciseId(EXERCISE).stream()
        .map(KillChainPhase::getId)
        .sorted()
        .toList();
  }

  /** The tenant the inject chain landed on, read back rather than assumed. */
  private String readSimulationTenant() {
    return (String)
        entityManager
            .createNativeQuery("SELECT tenant_id FROM exercises WHERE exercise_id = :id")
            .setParameter("id", EXERCISE)
            .getSingleResult();
  }

  private void insertPhase(String id, String tenantId) {
    entityManager
        .createNativeQuery(
            "INSERT INTO kill_chain_phases"
                + " (phase_id, phase_name, phase_shortname, phase_kill_chain_name,"
                + "  phase_external_id, phase_order, tenant_id)"
                + " VALUES (:id, :id, :id, 'mitre-attack', :id, 1, :tenant)")
        .setParameter("id", id)
        .setParameter("tenant", tenantId)
        .executeUpdate();
  }

  private void insertAttackPattern() {
    entityManager
        .createNativeQuery(
            "INSERT INTO attack_patterns"
                + " (attack_pattern_id, attack_pattern_name, attack_pattern_external_id)"
                + " VALUES (:id, :id, :id)")
        .setParameter("id", PATTERN)
        .executeUpdate();
  }

  private void insertContract() {
    entityManager
        .createNativeQuery(
            "INSERT INTO injectors_contracts"
                + " (injector_contract_id, injector_contract_content) VALUES (:id, '{}')")
        .setParameter("id", CONTRACT)
        .executeUpdate();
  }

  private void insertContractPatternLink() {
    entityManager
        .createNativeQuery(
            "INSERT INTO injectors_contracts_attack_patterns"
                + " (injector_contract_id, attack_pattern_id) VALUES (:contract, :pattern)")
        .setParameter("contract", CONTRACT)
        .setParameter("pattern", PATTERN)
        .executeUpdate();
  }

  private void insertPatternPhaseLink(String phaseId) {
    entityManager
        .createNativeQuery(
            "INSERT INTO attack_patterns_kill_chain_phases (attack_pattern_id, phase_id)"
                + " VALUES (:pattern, :phase)")
        .setParameter("pattern", PATTERN)
        .setParameter("phase", phaseId)
        .executeUpdate();
  }

  private void insertExercise() {
    entityManager
        .createNativeQuery(
            "INSERT INTO exercises (exercise_id, exercise_name, exercise_mail_from)"
                + " VALUES (:id, :id, 'test@openaev.io')")
        .setParameter("id", EXERCISE)
        .executeUpdate();
  }

  private void insertInject() {
    entityManager
        .createNativeQuery(
            "INSERT INTO injects"
                + " (inject_id, inject_title, inject_all_teams, inject_enabled,"
                + "  inject_depends_duration, inject_exercise, inject_injector_contract)"
                + " VALUES (:id, :id, false, true, 0, :exercise, :contract)")
        .setParameter("id", INJECT)
        .setParameter("exercise", EXERCISE)
        .setParameter("contract", CONTRACT)
        .executeUpdate();
  }
}
