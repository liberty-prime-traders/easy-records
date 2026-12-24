package app.myliberty.easy_records.locations.business.retail.purchase_session

import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseDraftSnapshotFetcher
import app.myliberty.easy_records.locations.business.retail.purchase.api.PurchaseStatus
import app.myliberty.easy_records.locations.business.retail.purchase_session.api.model.PurchaseDraftSignature
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import app.myliberty.easy_records.support.WithDefaultLocationSession
import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.UUID

@WithDefaultLocationSession
class PurchaseSessionLoaderTest {

  private val purchaseDraftSnapshotFetcher = mock(PurchaseDraftSnapshotFetcher::class.java)
  private val contactService = mock(ContactService::class.java)
  private val loader = PurchaseSessionLoader(purchaseDraftSnapshotFetcher, contactService)

  @Test
  fun `loading a draft records the persisted draft signature`() {
    val purchaseId = UUID.randomUUID()
    val snapshot = purchaseDraftSnapshot(
      purchaseId = purchaseId,
      lines = listOf(purchaseDraftLineSnapshot()),
    )
    `when`(purchaseDraftSnapshotFetcher.getDraftSnapshot(purchaseId)).thenReturn(snapshot)

    val session = loader.loadFromDraft(UUID.randomUUID(), purchaseId)

    assertEquals(purchaseId, session.purchaseId)
    assertEquals(PurchaseDraftSignature.of(snapshot), session.purchaseSignature)
  }

  @Test
  fun `loading a purchase that is no longer a draft is refused`() {
    val purchaseId = UUID.randomUUID()
    val snapshot = purchaseDraftSnapshot(purchaseId = purchaseId, status = PurchaseStatus.ORDERED)
    `when`(purchaseDraftSnapshotFetcher.getDraftSnapshot(purchaseId)).thenReturn(snapshot)

    val refusal = assertThrows(LibertyGenericException::class.java) {
      loader.loadFromDraft(UUID.randomUUID(), purchaseId)
    }

    assertEquals(
      "Purchase PO-1 is no longer a draft. Open it from the Purchases list to view it.",
      refusal.message,
    )
  }
}
