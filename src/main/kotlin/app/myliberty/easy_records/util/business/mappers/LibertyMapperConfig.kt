package app.myliberty.easy_records.util.business.mappers

import org.mapstruct.InjectionStrategy
import org.mapstruct.MapperConfig
import org.mapstruct.MappingConstants
import org.mapstruct.ReportingPolicy

@MapperConfig(
    unmappedTargetPolicy = ReportingPolicy.ERROR,
    unmappedSourcePolicy = ReportingPolicy.IGNORE,
    injectionStrategy = InjectionStrategy.CONSTRUCTOR,
    componentModel = MappingConstants.ComponentModel.SPRING,
    uses = [
        UserQualifier::class,
        OptionalQualifier::class,
        StringQualifier::class,
        DateQualifier::class,
        MoneyQualifier::class,
        CollectionQualifier::class
    ]
)
interface LibertyMapperConfig
