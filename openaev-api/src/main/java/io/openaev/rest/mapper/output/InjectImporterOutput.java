package io.openaev.rest.mapper.output;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;

public record InjectImporterOutput(
    @JsonProperty("inject_importer_id") String id,
    @JsonProperty("inject_importer_type_value") String importTypeValue,
    @JsonProperty("inject_importer_injector_contract") String injectorContractId,
    @JsonProperty("inject_importer_rule_attributes") List<RuleAttributeOutput> ruleAttributes,
    @JsonProperty("inject_importer_created_at") Instant creationDate,
    @JsonProperty("inject_importer_updated_at") Instant updateDate) {}
