package io.openaev.database.repository;

import io.openaev.database.model.KillChainPhase;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface KillChainPhaseRepository
    extends CrudRepository<KillChainPhase, String>, JpaSpecificationExecutor<KillChainPhase> {

  // Every unique key carries tenant_id, so a bare business key matches one row per in-scope tenant:
  // each finder takes the tenant the caller resolved; only the globally unique id needs none.
  List<KillChainPhase> findAllByExternalIdInIgnoreCaseAndTenantId(
      List<String> externalIds, @NotNull String tenantId);

  @NotNull
  Optional<KillChainPhase> findById(@NotNull String id);

  Optional<KillChainPhase> findByKillChainNameAndShortNameAndTenantId(
      @NotNull String killChainName, @NotNull String shortName, @NotNull String tenantId);

  // The database unique key is (phase_stix_id, tenant_id): upserts must match on the STIX id
  // first, otherwise a renamed phase (same STIX id, new short name) is treated as a new row and
  // violates the constraint.
  Optional<KillChainPhase> findByStixIdAndTenantId(
      @NotNull String stixId, @NotNull String tenantId);

  // attack_patterns_kill_chain_phases has no tenant column: the correlation below is what keeps a
  // multi-tenant scope from surfacing another tenant's copy of a phase.
  // TODO v2: once attack_patterns get v2 activated, re-check it - the inspector will scope the
  // attack pattern join itself and the join table may gain its own tenant column.
  @Query(
      "SELECT DISTINCT kcp FROM Inject i JOIN i.injectorContract ic"
          + " JOIN ic.attackPatterns ap JOIN ap.killChainPhases kcp"
          + " WHERE i.exercise.id = :exerciseId AND kcp.tenant.id = i.exercise.tenant.id")
  List<KillChainPhase> findDistinctByExerciseId(@Param("exerciseId") String exerciseId);
}
