package io.openaev.rest.mapper.output;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;

public record ImportMapperOutput(
    @JsonProperty("import_mapper_id") String id,
    @JsonProperty("import_mapper_name") String name,
    @JsonProperty("import_mapper_inject_type_column") String injectTypeColumn,
    @JsonProperty("import_mapper_inject_importers") List<InjectImporterOutput> injectImporters,
    @JsonProperty("import_mapper_created_at") Instant creationDate,
    @JsonProperty("import_mapper_updated_at") Instant updateDate) {}
