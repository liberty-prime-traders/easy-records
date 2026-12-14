package app.myliberty.easy_records.organizations.business.retail.product_barcode

import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Table
import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.BarcodeType
import app.myliberty.easy_records.util.annotations.HasReference
import app.myliberty.easy_records.util.model.ExpirableAssignmentEntity
import app.myliberty.easy_records.util.model.TableName
import app.myliberty.easy_records.util.model.TableNames
import java.util.UUID

@Entity
@Table(name = TableNames.PRODUCT_BARCODE)
@HasReference(tableName = TableName.PRODUCT_BARCODE)
class ProductBarcodeEntity(

    @Column(name = "product_id", nullable = false, updatable = false)
    var orgProductId: UUID,

    @Column(name = "barcode_value", nullable = false, updatable = false)
    var barcodeValue: String,

    @Convert(converter = BarcodeTypeConverter::class)
    @Column(name = "barcode_type", nullable = false, updatable = false)
    var barcodeType: BarcodeType

): ExpirableAssignmentEntity()
