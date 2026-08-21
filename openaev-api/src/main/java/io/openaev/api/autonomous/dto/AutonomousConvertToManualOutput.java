package io.openaev.api.autonomous.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The scenario the conversion landed on: the run's own scenario for IN_PLACE, the fresh copy for
 * DUPLICATE. Only the id, so the caller refetches through the scenario read endpoint.
 */
@Schema(description = "Identifier of the manual scenario resulting from the conversion")
public record AutonomousConvertToManualOutput(
    @JsonProperty("scenario_id") @Schema(description = "Id of the resulting manual scenario.")
        String scenarioId) {}
