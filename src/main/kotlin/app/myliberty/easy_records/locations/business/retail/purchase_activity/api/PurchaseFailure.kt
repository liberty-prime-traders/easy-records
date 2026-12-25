package app.myliberty.easy_records.locations.business.retail.purchase_activity.api

import app.myliberty.easy_records.util.exceptions.LibertyGenericException

class PurchaseFailure(
  val code: PurchaseFailureCode,
  message: String,
) : LibertyGenericException(message)
