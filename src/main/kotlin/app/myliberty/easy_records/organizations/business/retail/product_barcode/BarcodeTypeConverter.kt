package app.myliberty.easy_records.organizations.business.retail.product_barcode

import app.myliberty.easy_records.organizations.business.retail.product_barcode.api.BarcodeType
import jakarta.persistence.Converter
import app.myliberty.easy_records.util.enums.EnumConverter

@Converter(autoApply = true)
class BarcodeTypeConverter : EnumConverter<BarcodeType>(BarcodeType::class.java)
