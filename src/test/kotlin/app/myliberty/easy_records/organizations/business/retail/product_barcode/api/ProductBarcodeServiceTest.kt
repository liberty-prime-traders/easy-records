package app.myliberty.easy_records.organizations.business.retail.product_barcode.api

import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeEntity
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeMapperImpl
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeRepository
import app.myliberty.easy_records.organizations.business.retail.product_barcode.ProductBarcodeValidator
import app.myliberty.easy_records.support.anyNonNull
import app.myliberty.easy_records.util.business.mappers.StringQualifier
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import app.myliberty.easy_records.util.exceptions.UpdatingNonExistingRecordException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

class ProductBarcodeServiceTest {

    private lateinit var productBarcodeRepository: ProductBarcodeRepository
    private lateinit var productBarcodeValidator: ProductBarcodeValidator
    private lateinit var productBarcodeService: ProductBarcodeService

    private val milkProductId = UUID.randomUUID()
    private val teaProductId = UUID.randomUUID()
    private val milkBarcodeValue = "4006381333931"
    private val teaBarcodeValue = "036000291452"
    private val firstOfMay = OffsetDateTime.parse("2026-05-01T08:00:00Z")

    @BeforeEach
    fun setUp() {
        SessionContextProvider.setSession(
            SessionContext(organization = OrgSession(id = UUID.randomUUID(), schemaName = "org-a", timezone = "UTC"))
        )
        productBarcodeRepository = mock(ProductBarcodeRepository::class.java)
        productBarcodeValidator = mock(ProductBarcodeValidator::class.java)
        productBarcodeService = ProductBarcodeService(
            productBarcodeRepository, ProductBarcodeMapperImpl(StringQualifier), productBarcodeValidator
        )
        `when`(productBarcodeRepository.saveAll(anyNonNull<List<ProductBarcodeEntity>>())).thenAnswer { invocation ->
            invocation.getArgument<List<ProductBarcodeEntity>>(0).onEach { productBarcodeEntity ->
                productBarcodeEntity.id = UUID.randomUUID()
                productBarcodeEntity.createdOn = firstOfMay
            }
        }
        `when`(productBarcodeRepository.save(anyNonNull<ProductBarcodeEntity>()))
            .thenAnswer { invocation -> invocation.getArgument<ProductBarcodeEntity>(0) }
    }

    @AfterEach
    fun clearSession() {
        SessionContextProvider.clear()
    }

    @Test
    fun `a product's barcodes list active ones before expired ones, each oldest first`() {
        val newerActive = persistedBarcode(milkProductId, "5901234123457", createdOn = firstOfMay.plusDays(2))
        val olderExpired = persistedBarcode(milkProductId, teaBarcodeValue, createdOn = firstOfMay, expired = true)
        val olderActive = persistedBarcode(milkProductId, milkBarcodeValue, createdOn = firstOfMay.plusDays(1))
        `when`(productBarcodeRepository.findAllByOrgProductId(milkProductId))
            .thenReturn(listOf(newerActive, olderExpired, olderActive))

        val productBarcodes = productBarcodeService.findBarcodesByOrgProductId(milkProductId)

        assertEquals(
            listOf(milkBarcodeValue, "5901234123457", teaBarcodeValue),
            productBarcodes.map(ProductBarcodeResponseDto::barcodeValue)
        )
    }

    @Test
    fun `every barcode of the organization comes back in the same order, expired ones included`() {
        val expiredTea = persistedBarcode(teaProductId, teaBarcodeValue, createdOn = firstOfMay, expired = true)
        val activeMilk = persistedBarcode(milkProductId, milkBarcodeValue, createdOn = firstOfMay.plusDays(1))
        `when`(productBarcodeRepository.findAll()).thenReturn(listOf(expiredTea, activeMilk))

        val productBarcodes = productBarcodeService.findAllBarcodes()

        assertEquals(
            listOf(milkBarcodeValue, teaBarcodeValue),
            productBarcodes.map(ProductBarcodeResponseDto::barcodeValue)
        )
    }

    @Test
    fun `an attached barcode is trimmed, validated against its current owner and saved with its type`() {
        `when`(productBarcodeRepository.findActiveByBarcodeValue(milkBarcodeValue)).thenReturn(null)

        val attachedBarcode =
            productBarcodeService.attachBarcode(milkProductId, ProductBarcodeAttachDto(" $milkBarcodeValue "))

        verify(productBarcodeValidator).validateAttach(milkProductId, milkBarcodeValue, null)
        assertEquals(milkProductId, attachedBarcode.orgProductId)
        assertEquals(milkBarcodeValue, attachedBarcode.barcodeValue)
        assertEquals(BarcodeType.EAN_13, attachedBarcode.barcodeType)
    }

    @Test
    fun `attaching a barcode the product already holds returns it without validating or saving`() {
        val heldBarcode = persistedBarcode(milkProductId, milkBarcodeValue, createdOn = firstOfMay)
        `when`(productBarcodeRepository.findActiveByBarcodeValue(milkBarcodeValue)).thenReturn(heldBarcode)

        val attachedBarcode =
            productBarcodeService.attachBarcode(milkProductId, ProductBarcodeAttachDto(milkBarcodeValue))

        assertEquals(heldBarcode.id, attachedBarcode.id)
        verifyNoInteractions(productBarcodeValidator)
        verify(productBarcodeRepository, never()).saveAll(anyNonNull<List<ProductBarcodeEntity>>())
    }

    @Test
    fun `attaching a barcode another product holds is refused and nothing is saved`() {
        val teaHeldBarcode = persistedBarcode(teaProductId, milkBarcodeValue, createdOn = firstOfMay)
        `when`(productBarcodeRepository.findActiveByBarcodeValue(milkBarcodeValue)).thenReturn(teaHeldBarcode)
        doThrow(LibertyGenericException("Already in use: 1 barcode"))
            .`when`(productBarcodeValidator).validateAttach(milkProductId, milkBarcodeValue, teaHeldBarcode)

        val refusal = assertThrows(LibertyGenericException::class.java) {
            productBarcodeService.attachBarcode(milkProductId, ProductBarcodeAttachDto(milkBarcodeValue))
        }

        assertEquals("Already in use: 1 barcode", refusal.message)
        verify(productBarcodeRepository, never()).saveAll(anyNonNull<List<ProductBarcodeEntity>>())
    }

    @Test
    fun `a new product with no barcodes registers none and validates nothing`() {
        val registeredBarcodes = productBarcodeService.registerBarcodesOfNewProduct(milkProductId, emptyList())

        assertTrue(registeredBarcodes.isEmpty())
        verifyNoInteractions(productBarcodeValidator, productBarcodeRepository)
    }

    @Test
    fun `a new product's barcodes are normalized before they are validated, then saved in entry order`() {
        val registeredBarcodes = productBarcodeService.registerBarcodesOfNewProduct(
            milkProductId, listOf(" $teaBarcodeValue", "$milkBarcodeValue ")
        )

        verify(productBarcodeValidator).validateNewProductBarcodes(listOf(teaBarcodeValue, milkBarcodeValue))
        assertEquals(
            listOf(teaBarcodeValue, milkBarcodeValue),
            registeredBarcodes.map(ProductBarcodeResponseDto::barcodeValue)
        )
        assertEquals(
            listOf(BarcodeType.UPC_A, BarcodeType.EAN_13),
            registeredBarcodes.map(ProductBarcodeResponseDto::barcodeType)
        )
    }

    @Test
    fun `expiring an unknown barcode is refused`() {
        val unknownProductBarcodeId = UUID.randomUUID()
        `when`(productBarcodeRepository.findById(unknownProductBarcodeId)).thenReturn(Optional.empty())

        assertThrows(UpdatingNonExistingRecordException::class.java) {
            productBarcodeService.expireBarcode(unknownProductBarcodeId)
        }
        verify(productBarcodeRepository, never()).save(anyNonNull<ProductBarcodeEntity>())
    }

    @Test
    fun `expiring an expired barcode returns it unchanged without saving`() {
        val expiredBarcode = persistedBarcode(milkProductId, milkBarcodeValue, createdOn = firstOfMay, expired = true)
        val endOnBeforeExpiring = expiredBarcode.endOn
        `when`(productBarcodeRepository.findById(expiredBarcode.id!!)).thenReturn(Optional.of(expiredBarcode))

        val returnedBarcode = productBarcodeService.expireBarcode(expiredBarcode.id!!)

        assertEquals(endOnBeforeExpiring, returnedBarcode.endOn)
        verify(productBarcodeRepository, never()).save(anyNonNull<ProductBarcodeEntity>())
    }

    @Test
    fun `expiring an active barcode stamps its end and saves it`() {
        val activeBarcode = persistedBarcode(milkProductId, milkBarcodeValue, createdOn = firstOfMay)
        `when`(productBarcodeRepository.findById(activeBarcode.id!!)).thenReturn(Optional.of(activeBarcode))

        val expiredBarcode = productBarcodeService.expireBarcode(activeBarcode.id!!)

        assertNotNull(expiredBarcode.endOn)
        verify(productBarcodeRepository).save(activeBarcode)
        assertEquals(activeBarcode.endOn, expiredBarcode.endOn)
    }

    private fun persistedBarcode(
        orgProductId: UUID,
        barcodeValue: String,
        createdOn: OffsetDateTime,
        expired: Boolean = false
    ): ProductBarcodeEntity {
        val productBarcodeEntity =
            ProductBarcodeEntity(orgProductId, barcodeValue, BarcodeType.requiredForBarcodeValue(barcodeValue))
        productBarcodeEntity.id = UUID.randomUUID()
        productBarcodeEntity.createdOn = createdOn
        productBarcodeEntity.endOn = if (expired) createdOn.plusDays(10) else null
        return productBarcodeEntity
    }
}
