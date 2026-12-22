package app.myliberty.easy_records.organizations.business.core.org_tax_type_default_category.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate

class DefaultCategoryStatusTest {

    private val today = LocalDate.of(2030, 6, 15)

    @Test
    fun `a row starting after today is in the future`() {
        assertEquals(DefaultCategoryStatus.FUTURE, DefaultCategoryStatus.of(today.plusDays(1), null, today))
    }

    @Test
    fun `a row starting today is current`() {
        assertEquals(DefaultCategoryStatus.CURRENT, DefaultCategoryStatus.of(today, null, today))
    }

    @Test
    fun `a row ending today is still current`() {
        assertEquals(DefaultCategoryStatus.CURRENT, DefaultCategoryStatus.of(today.minusDays(10), today, today))
    }

    @Test
    fun `a row that ended yesterday has ended`() {
        assertEquals(DefaultCategoryStatus.ENDED, DefaultCategoryStatus.of(today.minusDays(10), today.minusDays(1), today))
    }
}
