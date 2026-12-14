package app.myliberty.easy_records.organizations.business.retail.unitconversion

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.ConversionTargetDto
import app.myliberty.easy_records.organizations.business.retail.unitconversion.api.UnitConversionGraph
import app.myliberty.easy_records.organizations.business.retail.unitgroup.api.UnitGroupDataFetcher
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitChainNode
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitChainResolver
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueFetcher
import app.myliberty.easy_records.organizations.business.retail.unitvalue.api.UnitValueResponseDto
import app.myliberty.easy_records.util.business.ConversionRatio
import app.myliberty.easy_records.util.quantity.BreakdownUnit
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

@Component
class UnitConversionGraphBuilder(
    private val unitValueFetcher: UnitValueFetcher,
    private val unitGroupDataFetcher: UnitGroupDataFetcher
) {

    private val cache: Cache<String, UnitConversionGraph> = Caffeine.newBuilder().build()

    fun getOrLoad(): UnitConversionGraph {
        val orgSchema = SessionContextProvider.getOrganizationSchema()
        return cache.get(orgSchema) { buildGraph() }
    }

    // Evicts immediately so reads in the writing transaction see their own changes,
    // and again after completion: a concurrent request can rebuild from the old committed rows in between,
    // and a rolled-back transaction would cache rows that never existed
    fun invalidate() {
        val orgSchema = SessionContextProvider.getOrganizationSchema()
        cache.invalidate(orgSchema)
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
                override fun afterCompletion(status: Int) {
                    cache.invalidate(orgSchema)
                }
            })
        }
    }

    private fun buildGraph(): UnitConversionGraph {
        val allUnits = unitValueFetcher.getAllUnitValues().toList()
        val placementByUnitId = UnitChainResolver.resolvePlacements(
            allUnits.map { UnitChainNode(it.id, it.baseUnit, it.unitsOfBasePerUnit) }
        )
        val targetsByUnitId = allUnits.groupBy { it.unitGroupId }.values.flatMap { unitsOfGroup ->
            unitsOfGroup.map { fromUnit ->
                val fromSizeInRoot = placementByUnitId.getValue(fromUnit.id).sizeInRoot
                // Miscellaneous units stand alone: sharing a group does not make them convertible to each other
                val reachableUnits = if (unitGroupDataFetcher.isMiscellaneous(fromUnit.unitGroupId)) listOf(fromUnit) else unitsOfGroup
                fromUnit.id to reachableUnits.associate { toUnit ->
                    toUnit.id to conversionTarget(toUnit, fromSizeInRoot, placementByUnitId.getValue(toUnit.id).sizeInRoot)
                }
            }
        }.toMap()
        val breakdownUnits = allUnits.map { unit ->
            val placement = placementByUnitId.getValue(unit.id)
            BreakdownUnit(unit.id, unit.name, placement.sizeInRoot, placement.rootUnitId, unit.createdOn)
        }
        return UnitConversionGraph(
            targetsByUnitId,
            allUnits.associate { it.id to it.name },
            placementByUnitId,
            breakdownUnits
        )
    }

    private fun conversionTarget(
        toUnit: UnitValueResponseDto,
        fromSizeInRoot: Long,
        toSizeInRoot: Long
    ): ConversionTargetDto {
        val ratio = ConversionRatio(fromSizeInRoot, toSizeInRoot).reduced()
        return ratio.buildFromParts { numerator, denominator -> ConversionTargetDto(toUnit.id, toUnit.name, toUnit.code, numerator, denominator) }
    }
}
