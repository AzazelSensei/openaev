package io.openaev.rest.kill_chain_phase;

import io.openaev.database.model.AttackPattern;
import io.openaev.database.model.Inject;
import io.openaev.database.model.InjectorContract;
import java.util.Collection;
import org.hibernate.Hibernate;

/**
 * Forces the LAZY {@code AttackPattern#killChainPhases} association to load while the tenant scope
 * is still set.
 *
 * <p>{@code kill_chain_phases} is tenant-active, so its reads go through {@code can_access_tenant},
 * which is fail-closed and reads the transaction-local {@code app.current_tenants} setting. With
 * open-in-view the JSON rendering happens after the commit, when that setting is gone: a lazy load
 * there returns zero rows and silently serializes an EMPTY phase list. Endpoints that serialize an
 * entity exposing {@code *_kill_chain_phases} must therefore hydrate the association inside their
 * own scoped transaction (the #7025 blind spot, applied to this table).
 */
public final class KillChainPhaseInitializer {

  private KillChainPhaseInitializer() {}

  public static void initialize(AttackPattern attackPattern) {
    Hibernate.initialize(attackPattern.getKillChainPhases());
  }

  public static void initializeFromContract(InjectorContract injectorContract) {
    injectorContract.getAttackPatterns().forEach(KillChainPhaseInitializer::initialize);
  }

  /**
   * Hydrates every phase reachable from a set of injects (the {@code *_kill_chain_phases} path).
   */
  public static void initializeFromInjects(Collection<Inject> injects) {
    injects.stream()
        .map(Inject::getInjectorContract)
        .flatMap(java.util.Optional::stream)
        .forEach(KillChainPhaseInitializer::initializeFromContract);
  }
}
