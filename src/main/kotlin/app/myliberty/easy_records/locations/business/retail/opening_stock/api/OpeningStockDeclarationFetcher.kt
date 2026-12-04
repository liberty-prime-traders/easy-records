package app.myliberty.easy_records.locations.business.retail.opening_stock.api

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.opening_stock.OpeningStockRepository
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.springframework.stereotype.Component
import java.util.UUID

@Component
@TransactionalOnLocationSchema(readOnly = true)
class OpeningStockDeclarationFetcher(
    private val openingStockRepository: OpeningStockRepository,
) {

    fun getById(openingStockId: UUID): OpeningStockDeclarationDto =
        openingStockRepository.findById(openingStockId)
            .map { OpeningStockDeclarationDto(openingStockId, it.requiredReference(), it.locationProductId) }
            .orElseThrow { LibertyGenericException("Opening stock $openingStockId not found.") }
}
