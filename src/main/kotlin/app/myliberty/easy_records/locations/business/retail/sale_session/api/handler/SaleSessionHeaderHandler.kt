package app.myliberty.easy_records.locations.business.retail.sale_session.api.handler

import app.myliberty.easy_records.configuration.datasource.TransactionalOnLocationSchema
import app.myliberty.easy_records.locations.business.retail.sale.api.SaleUpdater
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionUpdateFinalizer
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionStore
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionValidator
import app.myliberty.easy_records.locations.business.retail.sale_session.payment.StagedPaymentPoster
import app.myliberty.easy_records.locations.business.retail.sale_session.activityContextOrNull
import app.myliberty.easy_records.organizations.business.core.contact.api.ContactService
import app.myliberty.easy_records.util.business.StringUtils
import app.myliberty.easy_records.util.enums.SystemContact
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityDetail
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityAction
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleActivityRecorder
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SucceededSaleActivity
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.changeDetails
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailure
import app.myliberty.easy_records.locations.business.retail.sale_activity.api.SaleFailureCode
import org.springframework.stereotype.Service
import java.util.UUID
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionHeaderUpdateDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.dto.SaleSessionResponseDto
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSession
import app.myliberty.easy_records.locations.business.retail.sale_session.api.model.SaleSessionHeader
import app.myliberty.easy_records.locations.business.retail.sale_session.api.rules.SaleSessionAction

@Service
class SaleSessionHeaderHandler(
    private val saleSessionStore: SaleSessionStore,
    private val saleSessionValidator: SaleSessionValidator,
    private val contactService: ContactService,
    private val saleSessionUpdateFinalizer: SaleSessionUpdateFinalizer,
    private val saleUpdater: SaleUpdater,
    private val stagedPaymentPoster: StagedPaymentPoster,
    private val saleActivityRecorder: SaleActivityRecorder,
) {

    // A request that changes nothing is held to the notes rule, which every sale allows.
    private fun headerActions(headerUpdateDto: SaleSessionHeaderUpdateDto): List<SaleSessionAction> =
        listOfNotNull(
            SaleSessionAction.UPDATE_CONTACT.takeIf { headerUpdateDto.contactId != null },
            SaleSessionAction.UPDATE_SOLD_BY.takeIf { headerUpdateDto.soldById != null },
            SaleSessionAction.UPDATE_DATE_SOLD.takeIf { headerUpdateDto.dateSold != null },
            SaleSessionAction.UPDATE_NOTES.takeIf { headerUpdateDto.notes != null },
        ).ifEmpty { listOf(SaleSessionAction.UPDATE_NOTES) }

    // Dates are stored as UTC instants; the screen renders them in the viewer's zone.
    private fun recordHeaderChanges(saleSession: SaleSession, updatedHeader: SaleSessionHeader) {
        val saleActivityContext = saleSession.activityContextOrNull() ?: return
        val previousHeader = saleSession.header
        val activities = buildList<Pair<SaleActivityAction, Map<SaleActivityDetail, Any?>>> {
            if (previousHeader.contactId != updatedHeader.contactId) {
                add(SaleActivityAction.CONTACT_CHANGED to changeDetails(previousHeader.contactId, updatedHeader.contactId))
            }
            if (previousHeader.soldById != updatedHeader.soldById) {
                add(SaleActivityAction.SOLD_BY_CHANGED to changeDetails(previousHeader.soldById, updatedHeader.soldById))
            }
            if (previousHeader.dateSold != updatedHeader.dateSold) {
                add(
                    SaleActivityAction.DATE_SOLD_CHANGED to
                        changeDetails(previousHeader.dateSold?.toInstant(), updatedHeader.dateSold?.toInstant())
                )
            }
            if (previousHeader.notes != updatedHeader.notes) {
                add(SaleActivityAction.NOTES_CHANGED to changeDetails(previousHeader.notes, updatedHeader.notes))
            }
        }
        if (activities.isEmpty()) {
            saleActivityRecorder.recordSucceeded(
                saleActivityContext,
                SaleActivityAction.NOTES_CHANGED,
                mapOf(SaleActivityDetail.CHANGED to false),
            )
        }
        saleActivityRecorder.recordSucceededAll(
            activities.map { (saleActivityAction, details) ->
                SucceededSaleActivity(saleActivityContext, saleActivityAction, details)
            }
        )
    }

    @TransactionalOnLocationSchema
    fun update(sessionId: UUID, headerUpdateDto: SaleSessionHeaderUpdateDto): SaleSessionResponseDto {
        val saleSession = saleSessionStore.load(sessionId)
        headerActions(headerUpdateDto).forEach { saleSessionValidator.guardAllowed(saleSession, it) }
        val updatedHeader = saleSession.header.copy(
            contactId = resolveContactId(headerUpdateDto, saleSession),
            soldById = headerUpdateDto.soldById?.orElse(null) ?: saleSession.header.soldById,
            dateSold = headerUpdateDto.dateSold?.orElse(null) ?: saleSession.header.dateSold,
            notes = StringUtils.useMultilineIfProvided(headerUpdateDto.notes, saleSession.header.notes),
        )
        saleSessionValidator.guardContactUnchangedWhilePaid(saleSession, updatedHeader.contactId)
        if (updatedHeader.contactId != SystemContact.WALK_IN.id) {
            contactService.requireActiveCustomer(updatedHeader.contactId)
        }
        val updatedSaleVersion = persistNotesOfSavedSale(saleSession, headerUpdateDto, updatedHeader.notes)
        recordHeaderChanges(saleSession, updatedHeader)
        return saleSessionUpdateFinalizer.finalize(
            stagedPaymentPoster.postStagedPayments(
                saleSession.copy(header = updatedHeader, saleVersion = updatedSaleVersion ?: saleSession.saleVersion)
            )
        )
    }

    private fun resolveContactId(headerUpdateDto: SaleSessionHeaderUpdateDto, saleSession: SaleSession): UUID {
        val contactId = headerUpdateDto.contactId ?: return saleSession.header.contactId

        return contactId.orElseThrow {
            SaleFailure(
                SaleFailureCode.Header.CONTACT_CANNOT_BE_CLEARED,
                "Customer is required."
            )
        }
    }

    private fun persistNotesOfSavedSale(
        saleSession: SaleSession,
        headerUpdateDto: SaleSessionHeaderUpdateDto,
        notes: String?,
    ): Long? {
        val saleId = saleSession.saleId ?: return null
        if (headerUpdateDto.notes == null) return null
        return saleUpdater.updateNotesAtVersion(saleId, notes, saleSession.saleVersion)
    }
}
