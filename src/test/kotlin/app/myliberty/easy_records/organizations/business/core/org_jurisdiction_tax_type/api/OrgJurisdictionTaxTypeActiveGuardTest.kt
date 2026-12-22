package app.myliberty.easy_records.organizations.business.core.org_jurisdiction_tax_type.api

import app.myliberty.easy_records.platform.business.jurisdiction_tax_type.api.JurisdictionTaxTypeFetcher
import app.myliberty.easy_records.platform.business.tax_type.api.PlatformTaxTypeDto
import app.myliberty.easy_records.util.MessageParts
import app.myliberty.easy_records.util.business.DateTimes
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.UUID

class OrgJurisdictionTaxTypeActiveGuardTest {

    private val orgJurisdictionTaxTypeFetcher = mock(OrgJurisdictionTaxTypeFetcher::class.java)
    private val jurisdictionTaxTypeFetcher = mock(JurisdictionTaxTypeFetcher::class.java)
    private val orgJurisdictionTaxTypeActiveGuard =
        OrgJurisdictionTaxTypeActiveGuard(orgJurisdictionTaxTypeFetcher, jurisdictionTaxTypeFetcher)

    private val orgJurisdictionTaxTypeId = UUID.randomUUID()
    private val jurisdictionTaxTypeId = UUID.randomUUID()

    @Test
    fun `an active tax type passes`() {
        stubOrgTaxType(OrgJurisdictionTaxTypeStatus.ACTIVE)

        assertDoesNotThrow { orgJurisdictionTaxTypeActiveGuard.requireActive(orgJurisdictionTaxTypeId) }
    }

    @Test
    fun `an inactive tax type is refused with its name and the next step`() {
        stubOrgTaxType(OrgJurisdictionTaxTypeStatus.INACTIVE)
        val platformTaxType = mock(PlatformTaxTypeDto::class.java)
        `when`(platformTaxType.label).thenReturn("Kenya - VAT")
        `when`(jurisdictionTaxTypeFetcher.buildIndex()).thenReturn(mapOf(jurisdictionTaxTypeId to platformTaxType))

        val refusal = assertThrows(LibertyGenericException::class.java) {
            orgJurisdictionTaxTypeActiveGuard.requireActive(orgJurisdictionTaxTypeId)
        }

        assertEquals("This tax is not active.", refusal.message)
        assertEquals(
            "Kenya - VAT is not active, so its rates and default tax categories can't be changed. " +
                "Activate it first, then try again.",
            (refusal.payload as MessageParts).flattenToText()
        )
    }

    private fun stubOrgTaxType(status: OrgJurisdictionTaxTypeStatus) {
        `when`(orgJurisdictionTaxTypeFetcher.getDto(orgJurisdictionTaxTypeId)).thenReturn(
            OrgJurisdictionTaxTypeDto(
                id = orgJurisdictionTaxTypeId,
                createdById = UUID.randomUUID(),
                createdOn = DateTimes.Offset.Now.organization(),
                referenceNumber = "OJT000001",
                jurisdictionTaxTypeId = jurisdictionTaxTypeId,
                status = status,
                payableAccountCode = "002.002.001"
            )
        )
    }
}
