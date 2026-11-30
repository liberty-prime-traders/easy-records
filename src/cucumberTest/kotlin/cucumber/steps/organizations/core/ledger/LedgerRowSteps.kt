package app.myliberty.easy_records.cucumber.steps.organizations.core.ledger

import app.myliberty.easy_records.cucumber.support.AccountBalanceReader
import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.AsyncPosting
import app.myliberty.easy_records.cucumber.support.LedgerEntryRow
import app.myliberty.easy_records.cucumber.support.LedgerRowReader
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.organizations.business.core.account.api.EntryType
import app.myliberty.easy_records.organizations.business.core.ledger.api.LedgerSourceType
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LedgerRowSteps(
  private val ledgerRowReader: LedgerRowReader,
  private val accountBalanceReader: AccountBalanceReader,
  private val apiClient: ApiClient,
  private val injectContext: InjectContext
) {

  private val objectMapper = jacksonObjectMapper()

  @Then("the ledger group for {string} should have source type {string}")
  fun verifyLedgerGroupSourceType(sourceReference: String, expectedSourceType: String) {
    val resolvedReference = injectContext.inject(sourceReference)
    AsyncPosting.untilAsserted("ledger group for $resolvedReference with source type $expectedSourceType") {
      val groupRows = ledgerRowReader.groupsFor(resolvedReference)
      assertEquals(1, groupRows.size, "ledger groups for $resolvedReference: $groupRows")
      assertEquals(expectedSourceType, groupRows.single().sourceType.name)
    }
  }

  @Then("the ledger entries for {string} should be exactly:")
  fun verifyLedgerEntries(sourceReference: String, expectedTable: DataTable) =
    verifyLedgerEntries(sourceReference, null, expectedTable)

  @Then("the ledger entries of source type {string} for {string} should be exactly:")
  fun verifyLedgerEntriesOfSourceType(sourceType: String, sourceReference: String, expectedTable: DataTable) =
    verifyLedgerEntries(sourceReference, LedgerSourceType.valueOf(sourceType), expectedTable)

  // A revision posts under its own stock revision reference, which no response shows, so the group is found by type.
  @Then("the ledger entries of the only {string} group should be exactly:")
  fun verifyEntriesOfOnlyGroupOfType(sourceType: String, expectedTable: DataTable) {
    val ledgerSourceType = LedgerSourceType.valueOf(sourceType)
    AsyncPosting.untilAsserted("exactly one $sourceType ledger group") {
      assertEquals(1, ledgerRowReader.countGroupsOfType(ledgerSourceType), "$sourceType ledger groups")
    }
    verifyLedgerEntries(ledgerRowReader.onlySourceReferenceOfType(ledgerSourceType), ledgerSourceType, expectedTable)
  }

  // The posting follows the revision through Kafka, so a read of a report right after the save may still see the old figures.
  @Then("exactly {int} {string} ledger group(s) should have been posted")
  fun verifyGroupsOfTypePosted(expectedCount: Int, sourceType: String) {
    val ledgerSourceType = LedgerSourceType.valueOf(sourceType)
    AsyncPosting.untilAsserted("$expectedCount $sourceType ledger groups") {
      assertEquals(expectedCount, ledgerRowReader.countGroupsOfType(ledgerSourceType), "$sourceType ledger groups")
    }
  }

  @Then("no {string} ledger group should exist")
  fun verifyNoGroupOfType(sourceType: String) {
    val ledgerSourceType = LedgerSourceType.valueOf(sourceType)
    AsyncPosting.staysTrue("no $sourceType ledger group") { ledgerRowReader.countGroupsOfType(ledgerSourceType) == 0 }
  }

  private fun verifyLedgerEntries(sourceReference: String, sourceType: LedgerSourceType?, expectedTable: DataTable) {
    val resolvedReference = injectContext.inject(sourceReference)
    val expectedLines = expectedTable.asMaps().map { row ->
      entryLine(
        injectContext.inject(row.getValue("account")),
        EntryType.valueOf(row.getValue("type").uppercase()),
        BigDecimal(row.getValue("amount"))
      )
    }.sorted()
    val expectedNameByCode = expectedTable.asMaps()
      .filter { row -> row.containsKey("name") }
      .associate { row -> injectContext.inject(row.getValue("account")) to row.getValue("name") }
    AsyncPosting.untilAsserted("ledger entries for $resolvedReference") {
      val accountNameByCode = accountBalanceReader.allAccounts().associate { it.code to it.name }
      expectedNameByCode.forEach { (accountCode, expectedName) ->
        assertEquals(expectedName, accountNameByCode.getValue(accountCode), "name of account $accountCode")
      }
      val actualLines = ledgerRowReader.entriesFor(resolvedReference, sourceType).map(::entryLine).sorted()
      assertEquals(expectedLines, actualLines, "ledger entries for $resolvedReference (account|type|amount)")
    }
  }

  @Then("the ledger entries for {string} should balance")
  fun verifyLedgerEntriesBalance(sourceReference: String) {
    val resolvedReference = injectContext.inject(sourceReference)
    AsyncPosting.untilAsserted("ledger entries for $resolvedReference balance") {
      val entryRows = ledgerRowReader.entriesFor(resolvedReference)
      assertTrue(entryRows.isNotEmpty(), "no ledger entries for $resolvedReference")
      val debitTotal = totalOf(entryRows, EntryType.DEBIT)
      val creditTotal = totalOf(entryRows, EntryType.CREDIT)
      assertEquals(0, debitTotal.compareTo(creditTotal), "debits $debitTotal differ from credits $creditTotal")
    }
  }

  @Then("the ledger group for {string} should be posted in the fiscal period named {string}")
  fun verifyLedgerGroupFiscalPeriod(sourceReference: String, expectedPeriodName: String) {
    val resolvedReference = injectContext.inject(sourceReference)
    AsyncPosting.untilAsserted("ledger group for $resolvedReference in period $expectedPeriodName") {
      assertTrue(ledgerRowReader.groupsFor(resolvedReference).isNotEmpty(), "no ledger group for $resolvedReference")
      val periods = objectMapper.readTree(apiClient.get("/secured/fiscal-periods").asString())
      val expectedPeriod = periods.single { period -> period.path("name").asText() == expectedPeriodName }
      val postedPeriodId = ledgerRowReader.fiscalPeriodIdFor(resolvedReference).toString()
      val postedPeriodName = periods.firstOrNull { period -> period.path("id").asText() == postedPeriodId }
        ?.path("name")?.asText()
      assertEquals(expectedPeriod.path("id").asText(), postedPeriodId, "posted in period $postedPeriodName")
    }
  }

  private fun totalOf(entryRows: List<LedgerEntryRow>, entryType: EntryType): BigDecimal =
    entryRows.filter { it.entryType == entryType }.fold(BigDecimal.ZERO) { total, row -> total + row.amount }

  private fun entryLine(entryRow: LedgerEntryRow): String =
    entryLine(entryRow.accountCode, entryRow.entryType, entryRow.amount)

  private fun entryLine(accountCode: String, entryType: EntryType, amount: BigDecimal): String =
    "$accountCode|${entryType.name}|${amount.stripTrailingZeros().toPlainString()}"
}
