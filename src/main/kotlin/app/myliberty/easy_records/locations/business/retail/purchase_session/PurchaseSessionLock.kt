package app.myliberty.easy_records.locations.business.retail.purchase_session

import java.util.UUID

interface PurchaseSessionLock {

  // Held until after the session store write so another request never loads committed state that is not stored yet.
  fun <RESULT> withLock(sessionId: UUID, action: () -> RESULT): RESULT
}
