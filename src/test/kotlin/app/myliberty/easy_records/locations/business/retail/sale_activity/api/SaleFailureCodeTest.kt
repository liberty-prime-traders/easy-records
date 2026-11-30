package app.myliberty.easy_records.locations.business.retail.sale_activity.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SaleFailureCodeTest {

    private val allCodes: List<SaleFailureCode> = SaleFailureCode::class.sealedSubclasses
        .flatMap { section -> section.java.enumConstants.map { it as SaleFailureCode } }

    @Test
    fun `every failure code fits the failure_code column of five characters`() {
        val tooLong = allCodes.filter { it.code.length > 5 }

        assertTrue(tooLong.isEmpty(), "Codes longer than 5 characters: $tooLong")
    }

    @Test
    fun `no two failure codes share a value across sections`() {
        val duplicated = allCodes.groupBy { it.code }.filterValues { it.size > 1 }.keys

        assertEquals(emptySet<String>(), duplicated)
    }
}
