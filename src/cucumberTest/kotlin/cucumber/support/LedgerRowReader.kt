package app.myliberty.easy_records.cucumber.support

import app.myliberty.easy_records.cucumber.support.database.SchemaScopedRunner
import app.myliberty.easy_records.organizations.business.core.account.api.EntryType
import app.myliberty.easy_records.organizations.business.core.ledger.LedgerEntryGroupEntity
import app.myliberty.easy_records.organizations.business.core.ledger.LedgerEntryGroupRepository
import app.myliberty.easy_records.organizations.business.core.ledger.LedgerEntryRepository
import app.myliberty.easy_records.organizations.business.core.ledger.SubledgerEntryRepository
import app.myliberty.easy_records.organizations.business.core.ledger.api.LedgerSourceType
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.util.UUID

data class LedgerGroupRow(val referenceNumber: String, val sourceType: LedgerSourceType)

data class LedgerEntryRow(val accountCode: String, val entryType: EntryType, val amount: BigDecimal)

data class SubledgerEntryRow(
  val contactReferenceNumber: String,
  val payableAmount: BigDecimal,
  val receivableAmount: BigDecimal,
  val runningPayable: BigDecimal,
  val runningReceivable: BigDecimal
)

@Component
class LedgerRowReader(
  private val ledgerEntryGroupRepository: LedgerEntryGroupRepository,
  private val ledgerEntryRepository: LedgerEntryRepository,
  private val subledgerEntryRepository: SubledgerEntryRepository,
  private val schemaScopedRunner: SchemaScopedRunner
) {

  fun groupsFor(sourceReferenceNumber: String): List<LedgerGroupRow> =
    schemaScopedRunner.run(LedgerEntryGroupEntity::class.java) {
      groupEntitiesFor(sourceReferenceNumber).map { LedgerGroupRow(it.requiredReference(), it.sourceType) }
    }

  fun countGroupsOfType(sourceType: LedgerSourceType): Int =
    schemaScopedRunner.run(LedgerEntryGroupEntity::class.java) {
      ledgerEntryGroupRepository.findAll().count { it.sourceType == sourceType }
    }

  fun onlySourceReferenceOfType(sourceType: LedgerSourceType): String =
    schemaScopedRunner.run(LedgerEntryGroupEntity::class.java) {
      ledgerEntryGroupRepository.findAll().filter { it.sourceType == sourceType }.single().sourceReferenceNumber
    }

  fun fiscalPeriodIdFor(sourceReferenceNumber: String): UUID =
    schemaScopedRunner.run(LedgerEntryGroupEntity::class.java) {
      groupEntitiesFor(sourceReferenceNumber).single().fiscalPeriodId
    }

  fun entriesFor(sourceReferenceNumber: String, sourceType: LedgerSourceType? = null): List<LedgerEntryRow> =
    schemaScopedRunner.run(LedgerEntryGroupEntity::class.java) {
      val groupReferences = groupReferencesFor(sourceReferenceNumber, sourceType)
      ledgerEntryRepository.findByGroupReferenceNumberIn(groupReferences).map { entry ->
        LedgerEntryRow(entry.accountCode, entry.entryType, entry.amount)
      }
    }

  fun subledgerEntriesFor(sourceReferenceNumber: String, sourceType: LedgerSourceType? = null): List<SubledgerEntryRow> =
    schemaScopedRunner.run(LedgerEntryGroupEntity::class.java) {
      val groupReferences = groupReferencesFor(sourceReferenceNumber, sourceType).toSet()
      subledgerEntryRepository.findAll()
        .filter { it.groupReferenceNumber in groupReferences }
        .map { entry ->
          SubledgerEntryRow(
            entry.contactReferenceNumber,
            entry.payableAmount,
            entry.receivableAmount,
            entry.runningPayable,
            entry.runningReceivable
          )
        }
    }

  // A voided payment's reversal shares the payment's reference, so a source type picks one of the two groups.
  private fun groupReferencesFor(sourceReferenceNumber: String, sourceType: LedgerSourceType?): List<String> =
    groupEntitiesFor(sourceReferenceNumber)
      .filter { sourceType == null || it.sourceType == sourceType }
      .map { it.requiredReference() }

  private fun groupEntitiesFor(sourceReferenceNumber: String): List<LedgerEntryGroupEntity> =
    ledgerEntryGroupRepository.findAll().filter { it.sourceReferenceNumber == sourceReferenceNumber }
}
