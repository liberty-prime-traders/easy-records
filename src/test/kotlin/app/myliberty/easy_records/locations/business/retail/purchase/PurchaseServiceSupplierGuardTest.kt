package app.myliberty.easy_records.locations.business.retail.purchase

import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductDataFetcher
import app.myliberty.easy_records.locations.business.retail.location_product.api.LocationProductService
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseCreateDto
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDataFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseService
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseUpdateDto
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import java.util.UUID

class PurchaseServiceSupplierGuardTest {

    private val notASupplierId = UUID.randomUUID()
    private val purchaseRepository = mock(PurchaseRepository::class.java)
    private val purchaseLineRepository = mock(PurchaseLineRepository::class.java)
    private val purchaseDataFetcher = mock(PurchaseDataFetcher::class.java)
    private val contactService = mock(ContactService::class.java).also {
        doThrow(LibertyGenericException("Contact Ada is not a supplier"))
            .`when`(it).requireActiveSupplier(notASupplierId)
    }

    private val purchaseService = PurchaseService(
        purchaseRepository,
        purchaseLineRepository,
        mock(LocationProductService::class.java),
        mock(LocationProductDataFetcher::class.java),
        mock(PurchaseAssembler::class.java),
        mock(PurchaseLinesResolver::class.java),
        purchaseDataFetcher,
        contactService
    )

    @Test
    fun `a draft cannot be created for a contact that is not a supplier`() {
        val exception = assertThrows<LibertyGenericException> {
            purchaseService.createDraft(PurchaseCreateDto(supplierId = notASupplierId, linesToAdd = emptyList()))
        }

        assertEquals("Contact Ada is not a supplier", exception.message)
        verifyNoInteractions(purchaseRepository, purchaseLineRepository)
    }

    @Test
    fun `an order cannot be created for a contact that is not a supplier`() {
        assertThrows<LibertyGenericException> {
            purchaseService.createOrder(PurchaseCreateDto(supplierId = notASupplierId, linesToAdd = emptyList()))
        }

        verifyNoInteractions(purchaseRepository, purchaseLineRepository)
    }

    @Test
    fun `a draft cannot be moved to a contact that is not a supplier`() {
        assertThrows<LibertyGenericException> {
            purchaseService.updateDraft(PurchaseUpdateDto(id = UUID.randomUUID(), supplierId = notASupplierId))
        }

        verifyNoInteractions(purchaseDataFetcher, purchaseRepository)
    }

    @Test
    fun `a draft cannot be converted to an order for a contact that is not a supplier`() {
        assertThrows<LibertyGenericException> {
            purchaseService.convertDraftToOrder(PurchaseUpdateDto(id = UUID.randomUUID(), supplierId = notASupplierId))
        }

        verifyNoInteractions(purchaseDataFetcher, purchaseRepository)
    }

    @Test
    fun `an update that leaves the supplier alone does not look the supplier up`() {
        val purchaseId = UUID.randomUUID()

        assertThrows<Exception> { purchaseService.updateDraft(PurchaseUpdateDto(id = purchaseId)) }

        verify(purchaseDataFetcher).lockAndGetPurchase(purchaseId)
        verifyNoInteractions(contactService)
    }
}
