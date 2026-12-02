package app.myliberty.easy_records.locations.business.core.reports.payments

import app.myliberty.easy_records.cross_tier.core.module.Module
import app.myliberty.easy_records.locations.business.core.reports.payments.api.PaymentType
import app.myliberty.easy_records.util.model.ColumnNames
import app.myliberty.easy_records.util.model.TableNames
import app.myliberty.easy_records.util.ui_models.BalanceEffect

enum class PaymentSource(
  val type: PaymentType,
  val module: Module,
  val balanceEffect: BalanceEffect,
  val paymentTable: String,
  val voidTable: String,
  val voidPaymentColumn: String,
  val parentTable: String,
  val parentLinkColumn: String,
  val parentContactColumn: String
) {
  SALE(
    type = PaymentType.SALE,
    module = Module.SALES,
    balanceEffect = BalanceEffect.ADDS,
    paymentTable = TableNames.SALE_PAYMENT,
    voidTable = TableNames.SALE_PAYMENT_VOID,
    voidPaymentColumn = ColumnNames.SalePaymentVoid.SALE_PAYMENT_ID,
    parentTable = TableNames.SALE,
    parentLinkColumn = ColumnNames.SalePayment.SALE_ID,
    parentContactColumn = ColumnNames.Sale.CONTACT_ID
  ),
  PURCHASE(
    type = PaymentType.PURCHASE,
    module = Module.INVENTORY_MANAGEMENT,
    balanceEffect = BalanceEffect.SUBTRACTS,
    paymentTable = TableNames.SUPPLIER_PAYMENT,
    voidTable = TableNames.SUPPLIER_PAYMENT_VOID,
    voidPaymentColumn = ColumnNames.SupplierPaymentVoid.SUPPLIER_PAYMENT_ID,
    parentTable = TableNames.PURCHASE,
    parentLinkColumn = ColumnNames.SupplierPayment.PURCHASE_ID,
    parentContactColumn = ColumnNames.Purchase.SUPPLIER_ID
  );

  companion object {

    fun forType(type: PaymentType): PaymentSource = entries.single { it.type == type }
  }
}
