package app.myliberty.easy_records.cross_tier.core.module

import app.myliberty.easy_records.util.enums.HasCode

enum class Module(
    override val code: String,
    val label: String,
    val description: String,
    val scope: ModuleScope,
    val requires: Set<Module>,
    val removal: RemovalPolicy,
) : HasCode {
    ACCOUNTING(
        "ACCT", "Accounting", "Accounts, journals and ledgers",
        ModuleScope.ORGANIZATION, emptySet(), RemovalPolicy.LOCKED
    ),
    TAXES(
        "TAX", "Taxes", "Tax rates, jurisdictions and tax entries",
        ModuleScope.ORGANIZATION, setOf(ACCOUNTING), RemovalPolicy.GUARDED
    ),
    LOANS(
        "LOAN", "Loans", "Loans taken, repayments and balances",
        ModuleScope.ORGANIZATION, setOf(ACCOUNTING), RemovalPolicy.GUARDED
    ),
    INVENTORY_MANAGEMENT(
        "INVMG", "Inventory Management", "Products, purchases, deliveries and stock",
        ModuleScope.ORGANIZATION, setOf(ACCOUNTING), RemovalPolicy.FREE
    ),
    RENTAL_MANAGEMENT(
        "RENTL", "Rental Management", "Units, leases and rent collection",
        ModuleScope.ORGANIZATION, setOf(ACCOUNTING), RemovalPolicy.FREE
    ),
    BARCODE_SCANNING(
        "BARCD", "Barcode Scanning", "Barcode registration, scanning and lookup on products, purchases and sales",
        ModuleScope.ORGANIZATION, setOf(INVENTORY_MANAGEMENT), RemovalPolicy.FREE
    ),
    SALES(
        "SALE", "Sales", "Sales, sale sessions and receipts",
        ModuleScope.LOCATION, setOf(INVENTORY_MANAGEMENT, ACCOUNTING), RemovalPolicy.FREE
    );
}
