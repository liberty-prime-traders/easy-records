package app.myliberty.easy_records.platform.business

interface PlatformDataSeeder {
    fun seed()

    companion object Order {
        const val SERVICE_ACCOUNT = -10
        const val JURISDICTION_TYPE = 10
        const val TAX_TYPE = 15
        const val JURISDICTION = 20
        const val JURISDICTION_TAX_TYPE = 30
    }
}
