package app.myliberty.easy_records.locations.business.retail.purchase_session.api.handler

import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionBarcodeLineFolder
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionInMemoryLock
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionLineChangeApplier
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionStore
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.purchase_session.PurchaseSessionValidator
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineAddDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.dto.PurchaseSessionLineRequestDto
import app.myliberty.easy_records.locations.business.retail.purchase_session.purchaseSession
import app.myliberty.easy_records.locations.business.retail.purchase_session.purchaseSessionLine
import app.myliberty.easy_records.platform.business.module.api.ModuleGuard
import app.myliberty.easy_records.platform.business.module.api.ModuleNotGrantedException
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.quantity.PositiveUserProvidedQuantity
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.math.BigDecimal
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionLineHandlerTest {

  private val purchaseSessionStore = mock(PurchaseSessionStore::class.java)
  private val purchaseSessionValidator = mock(PurchaseSessionValidator::class.java)
  private val purchaseSessionUpdateFinalizer = mock(PurchaseSessionUpdateFinalizer::class.java)
  private val purchaseSessionLineChangeApplier = mock(PurchaseSessionLineChangeApplier::class.java)
  private val purchaseSessionBarcodeLineFolder = mock(PurchaseSessionBarcodeLineFolder::class.java)
  private val moduleGuard = mock(ModuleGuard::class.java)
  private val lineHandler = PurchaseSessionLineHandler(
    purchaseSessionStore,
    purchaseSessionValidator,
    purchaseSessionUpdateFinalizer,
    purchaseSessionLineChangeApplier,
    purchaseSessionBarcodeLineFolder,
    PurchaseSessionInMemoryLock(),
    moduleGuard,
  )

  @Test
  fun `a replayed scan batch is still refused before the replay when barcode scanning is not granted`() {
    val scanBatchId = UUID.randomUUID()
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      lastProcessedScanBatchId = scanBatchId,
    )
    `when`(purchaseSessionStore.load(session.sessionId)).thenReturn(session)
    doThrow(ModuleNotGrantedException(listOf(Module.BARCODE_SCANNING)))
      .`when`(moduleGuard).requireGranted(Module.BARCODE_SCANNING)

    assertThrows(ModuleNotGrantedException::class.java) {
      lineHandler.applyLineChanges(
        session.sessionId,
        PurchaseSessionLineRequestDto(
          barcodesToAddOrIncrement = listOf("4006381333931"),
          scanBatchId = scanBatchId,
        ),
      )
    }

    verify(moduleGuard).requireGranted(Module.BARCODE_SCANNING)
    verifyNoInteractions(purchaseSessionBarcodeLineFolder, purchaseSessionLineChangeApplier)
    verifyNoInteractions(purchaseSessionUpdateFinalizer)
  }

  @Test
  fun `a replayed scan batch returns the session unchanged without folding additions or scanning again`() {
    val scanBatchId = UUID.randomUUID()
    val session = purchaseSession(
      locationId = SessionContextProvider.getLocationId(),
      lastProcessedScanBatchId = scanBatchId,
      lines = listOf(purchaseSessionLine()),
    )
    `when`(purchaseSessionStore.load(session.sessionId)).thenReturn(session)

    lineHandler.applyLineChanges(
      session.sessionId,
      PurchaseSessionLineRequestDto(
        additions = listOf(
          PurchaseSessionLineAddDto(
            locationProductId = UUID.randomUUID(),
            userProvidedQuantityOrdered = PositiveUserProvidedQuantity.of(BigDecimal.ONE),
          )
        ),
        barcodesToAddOrIncrement = listOf("4006381333931"),
        scanBatchId = scanBatchId,
      ),
    )

    verify(moduleGuard).requireGranted(Module.BARCODE_SCANNING)
    verifyNoInteractions(purchaseSessionBarcodeLineFolder, purchaseSessionLineChangeApplier)
    verify(purchaseSessionUpdateFinalizer).finalizeReportingRefusals(session, emptyList(), emptyList())
  }
}
