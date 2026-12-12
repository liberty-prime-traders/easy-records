package app.myliberty.easy_records.locations.business.retail.purchase_session

import java.util.UUID

interface PurchaseSessionLock {

  // Held from before the request's transaction opens until after the session is written to the store, so a
  // second request on the same session never loads a state that the first one has committed but not yet stored.
  fun <RESULT> withLock(sessionId: UUID, action: () -> RESULT): RESULT
}
