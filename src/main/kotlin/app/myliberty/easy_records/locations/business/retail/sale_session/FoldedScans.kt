package app.myliberty.easy_records.locations.business.retail.sale_session

import app.myliberty.easy_records.locations.business.retail.location_product.api.RefusedBarcodeDto
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionLineRequestDto

data class FoldedScans(
    val lineRequestDto: SaleSessionLineRequestDto,
    val refusedScans: List<RefusedScan>,
)

data class RefusedScan(
    val saleFailureCode: SaleFailureCode,
    val refusedBarcodeDto: RefusedBarcodeDto,
)
