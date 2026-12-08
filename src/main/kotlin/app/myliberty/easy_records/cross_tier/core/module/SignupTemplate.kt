package app.myliberty.easy_records.cross_tier.core.module

import app.myliberty.easy_records.util.enums.HasCode

enum class SignupTemplate(
    override val code: String,
    val label: String,
    val defaultModules: Set<Module>,
) : HasCode {
    RETAIL_SHOP(
        "RTSH", "Retail shop",
        setOf(Module.ACCOUNTING, Module.INVENTORY_MANAGEMENT, Module.BARCODE_SCANNING)
    ),
    RENTAL_PROPERTY("RNPR", "Rental property", setOf(Module.ACCOUNTING, Module.RENTAL_MANAGEMENT))
}
