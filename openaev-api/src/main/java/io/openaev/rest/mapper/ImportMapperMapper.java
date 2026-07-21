package io.openaev.rest.mapper;

import io.openaev.database.model.ImportMapper;
import io.openaev.database.model.InjectImporter;
import io.openaev.database.model.RuleAttribute;
import io.openaev.rest.mapper.output.ImportMapperOutput;
import io.openaev.rest.mapper.output.InjectImporterOutput;
import io.openaev.rest.mapper.output.RuleAttributeOutput;
import org.springframework.stereotype.Component;

@Component
public class ImportMapperMapper {

  public static ImportMapperOutput toOutput(ImportMapper mapper) {
    return new ImportMapperOutput(
        mapper.getId(),
        mapper.getName(),
        mapper.getInjectTypeColumn(),
        mapper.getInjectImporters().stream()
            .map(ImportMapperMapper::toInjectImporterOutput)
            .toList(),
        mapper.getCreationDate(),
        mapper.getUpdateDate());
  }

  public static InjectImporterOutput toInjectImporterOutput(InjectImporter importer) {
    return new InjectImporterOutput(
        importer.getId(),
        importer.getImportTypeValue(),
        importer.getInjectorContract().getId(),
        importer.getRuleAttributes().stream()
            .map(ImportMapperMapper::toRuleAttributeOutput)
            .toList(),
        importer.getCreationDate(),
        importer.getUpdateDate());
  }

  public static RuleAttributeOutput toRuleAttributeOutput(RuleAttribute attribute) {
    return new RuleAttributeOutput(
        attribute.getId(),
        attribute.getName(),
        attribute.getColumns(),
        attribute.getDefaultValue(),
        attribute.getAdditionalConfig(),
        attribute.getCreationDate(),
        attribute.getUpdateDate());
  }
}
