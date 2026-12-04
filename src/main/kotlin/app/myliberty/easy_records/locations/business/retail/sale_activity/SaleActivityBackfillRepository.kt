package app.myliberty.easy_records.locations.business.retail.sale_activity

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.util.UUID

// Short-lived: deleted with the sale activity backfill once every organization has run it.
// Native, because the audit tables and sale_payment belong to other domains; nothing here imports their classes.
@Repository
interface SaleActivityBackfillRepository : JpaRepository<SaleActivityEntity, UUID> {

    @Query(
        """
        SELECT sale.id
        FROM sale
        WHERE sale.id > :afterSaleId
          AND NOT EXISTS (SELECT 1 FROM sale_activity existing WHERE existing.sale_id = sale.id)
        ORDER BY sale.id
        LIMIT :batchSize
        """,
        nativeQuery = true
    )
    fun findSaleIdsWithoutActivityAfter(
        @Param("afterSaleId") afterSaleId: UUID,
        @Param("batchSize") batchSize: Int,
    ): List<UUID>

    // Sold by and date sold are filled in by confirming a draft that had none, which is not a change anyone made, so
    // only a change from a recorded value counts. Discarding a draft appends "Discarded: <reason>" to its notes; that
    // text is the discard reason, not a notes change.
    // A line or adjustment delete revision carries no column data, so sale and product are read from its first
    // revision. Rows sharing a revision are ordered sale, line, adjustment, payment so the history reads in the order
    // a live save would have recorded it.
    @Query(
        """
        WITH sale_revisions AS (
            SELECT aud.id AS sale_id, aud.rev, aud.revtype, aud.status, aud.contact_id, aud.sold_by_id,
                   aud.date_sold, aud.notes,
                   LAG(aud.rev) OVER revision_order AS previous_rev,
                   LAG(aud.status) OVER revision_order AS previous_status,
                   LAG(aud.contact_id) OVER revision_order AS previous_contact_id,
                   LAG(aud.sold_by_id) OVER revision_order AS previous_sold_by_id,
                   LAG(aud.date_sold) OVER revision_order AS previous_date_sold,
                   LAG(aud.notes) OVER revision_order AS previous_notes
            FROM sale_aud aud
            WHERE aud.id IN (:saleIds)
            WINDOW revision_order AS (PARTITION BY aud.id ORDER BY aud.rev)
        ),
        line_revisions AS (
            SELECT aud.id AS line_id, aud.rev, aud.revtype, aud.user_provided_quantity, aud.unit_id,
                   FIRST_VALUE(aud.sale_id) OVER line_order AS sale_id,
                   FIRST_VALUE(aud.location_product_id) OVER line_order AS location_product_id,
                   LAG(aud.rev) OVER line_order AS previous_rev,
                   LAG(aud.user_provided_quantity) OVER line_order AS previous_quantity,
                   LAG(aud.unit_id) OVER line_order AS previous_unit_id
            FROM sale_line_aud aud
            WHERE aud.id IN (SELECT line.id FROM sale_line_aud line WHERE line.sale_id IN (:saleIds))
            WINDOW line_order AS (PARTITION BY aud.id ORDER BY aud.rev)
        ),
        adjustment_revisions AS (
            SELECT aud.id AS adjustment_id, aud.rev, aud.revtype,
                   FIRST_VALUE(aud.sale_id) OVER adjustment_order AS sale_id,
                   FIRST_VALUE(aud.sale_line_id) OVER adjustment_order AS sale_line_id,
                   FIRST_VALUE(aud.adjustment_reason_id) OVER adjustment_order AS adjustment_reason_id
            FROM sale_adjustment_aud aud
            WHERE aud.id IN (
                SELECT adjustment.id FROM sale_adjustment_aud adjustment WHERE adjustment.sale_id IN (:saleIds)
            )
            WINDOW adjustment_order AS (PARTITION BY aud.id ORDER BY aud.rev)
        ),
        events AS (
            SELECT sr.sale_id, sr.rev, 1 AS source_order, sr.sale_id AS entity_id,
                   CASE sr.status WHEN 'DFT' THEN 'DRFT' ELSE 'CNFM' END AS action,
                   CAST(NULL AS text) AS before_value, CAST(NULL AS text) AS after_value,
                   CAST(NULL AS uuid) AS location_product_id, CAST(NULL AS uuid) AS payment_method_id,
                   CAST(NULL AS numeric) AS amount, CAST(NULL AS text) AS reason,
                   CAST(NULL AS uuid) AS adjustment_reason_id, CAST(NULL AS boolean) AS line_scoped,
                   CAST(NULL AS timestamptz) AS own_occurred_on, CAST(NULL AS uuid) AS own_created_by_id,
                   CAST(NULL AS uuid) AS unit_id, CAST(NULL AS uuid) AS previous_unit_id
            FROM sale_revisions sr
            WHERE sr.revtype = 0 AND sr.status IN ('DFT', 'CFM')

            UNION ALL

            SELECT sr.sale_id, sr.rev, 1, sr.sale_id,
                   CASE sr.status WHEN 'CFM' THEN 'CNFM' WHEN 'VD' THEN 'SVOD' ELSE 'SDSC' END,
                   NULL, NULL, NULL, NULL, NULL,
                   CASE sr.status
                       WHEN 'DSC' THEN (REGEXP_MATCH(sr.notes, 'Discarded: ([^\n]*)$'))[1]
                       ELSE sale_void.reason
                   END,
                   NULL, NULL, NULL, NULL, NULL, NULL
            FROM sale_revisions sr
            LEFT JOIN sale_void ON sale_void.sale_id = sr.sale_id AND sr.status = 'VD'
            WHERE sr.revtype = 1 AND sr.status IN ('CFM', 'VD', 'DSC')
              AND sr.status IS DISTINCT FROM sr.previous_status

            UNION ALL

            SELECT sr.sale_id, sr.rev, 1, sr.sale_id, change.action, change.before_value, change.after_value,
                   NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL
            FROM sale_revisions sr
            CROSS JOIN LATERAL (VALUES
                ('CCHG', CAST(sr.previous_contact_id AS text), CAST(sr.contact_id AS text),
                    sr.previous_contact_id IS DISTINCT FROM sr.contact_id),
                ('SBCH', CAST(sr.previous_sold_by_id AS text), CAST(sr.sold_by_id AS text),
                    sr.previous_sold_by_id IS NOT NULL AND sr.previous_sold_by_id IS DISTINCT FROM sr.sold_by_id),
                ('DSCH',
                    REPLACE(CAST(sr.previous_date_sold AT TIME ZONE 'UTC' AS text), ' ', 'T') || 'Z',
                    REPLACE(CAST(sr.date_sold AT TIME ZONE 'UTC' AS text), ' ', 'T') || 'Z',
                    sr.previous_date_sold IS NOT NULL AND sr.previous_date_sold IS DISTINCT FROM sr.date_sold),
                ('NCHG', sr.previous_notes, sr.notes,
                    sr.previous_notes IS DISTINCT FROM sr.notes
                        AND NOT (sr.status = 'DSC' AND sr.previous_status IS DISTINCT FROM 'DSC'))
            ) AS change(action, before_value, after_value, changed)
            WHERE sr.revtype = 1 AND sr.previous_rev IS NOT NULL AND change.changed

            UNION ALL

            SELECT lr.sale_id, lr.rev, 2, lr.line_id, change.action, change.before_value, change.after_value,
                   lr.location_product_id, NULL, NULL, NULL, NULL, NULL, NULL, NULL, lr.unit_id, lr.previous_unit_id
            FROM line_revisions lr
            CROSS JOIN LATERAL (VALUES
                ('LADD', CAST(NULL AS text), CAST(lr.user_provided_quantity AS text), lr.revtype = 0),
                ('LQTY', CAST(lr.previous_quantity AS text), CAST(lr.user_provided_quantity AS text),
                    lr.revtype = 1 AND lr.previous_rev IS NOT NULL
                        AND lr.previous_quantity IS DISTINCT FROM lr.user_provided_quantity),
                ('LUNT', CAST(lr.previous_unit_id AS text), CAST(lr.unit_id AS text),
                    lr.revtype = 1 AND lr.previous_rev IS NOT NULL AND lr.previous_unit_id IS DISTINCT FROM lr.unit_id),
                ('LRMV', CAST(NULL AS text), CAST(NULL AS text), lr.revtype = 2)
            ) AS change(action, before_value, after_value, changed)
            WHERE change.changed

            UNION ALL

            SELECT ar.sale_id, ar.rev, 3, ar.adjustment_id, CASE ar.revtype WHEN 0 THEN 'AADD' ELSE 'AREM' END,
                   NULL, NULL, NULL, NULL, NULL, NULL, ar.adjustment_reason_id, ar.sale_line_id IS NOT NULL,
                   NULL, NULL, NULL, NULL
            FROM adjustment_revisions ar
            WHERE ar.revtype IN (0, 2)

            UNION ALL

            SELECT payment.sale_id, NULL, 4, payment.id, 'PADD', NULL, NULL, NULL, payment.payment_method_id,
                   payment.amount, NULL, NULL, NULL, payment.created_on, payment.created_by_id, NULL, NULL
            FROM sale_payment payment
            WHERE payment.sale_id IN (:saleIds)

            UNION ALL

            SELECT payment.sale_id, NULL, 5, payment_void.id, 'PVOD', NULL, NULL, NULL, payment.payment_method_id,
                   payment.amount, payment_void.reason, NULL, NULL, payment_void.created_on,
                   payment_void.created_by_id, NULL, NULL
            FROM sale_payment_void payment_void
            JOIN sale_payment payment ON payment.id = payment_void.sale_payment_id
            WHERE payment.sale_id IN (:saleIds)
        ),
        timed_events AS (
            SELECT events.*,
                   COALESCE(events.own_occurred_on, TO_TIMESTAMP(revinfo.created_on / 1000.0), sale.created_on)
                       AS occurred_on,
                   COALESCE(events.own_created_by_id, revinfo.created_by_id, sale.created_by_id) AS created_by_id
            FROM events
            JOIN sale ON sale.id = events.sale_id
            LEFT JOIN revinfo ON revinfo.rev = events.rev
        )
        SELECT timed_events.sale_id AS "saleId",
               CAST(EXTRACT(EPOCH FROM timed_events.occurred_on) * 1000 AS bigint) AS "occurredOnEpochMillis",
               timed_events.created_by_id AS "createdById",
               timed_events.action AS "actionCode",
               timed_events.before_value AS "beforeValue",
               timed_events.after_value AS "afterValue",
               timed_events.location_product_id AS "locationProductId",
               timed_events.payment_method_id AS "paymentMethodId",
               timed_events.amount AS "amount",
               timed_events.reason AS "reason",
               timed_events.adjustment_reason_id AS "adjustmentReasonId",
               timed_events.line_scoped AS "lineScoped",
               timed_events.unit_id AS "unitId",
               timed_events.previous_unit_id AS "previousUnitId"
        FROM timed_events
        ORDER BY timed_events.occurred_on, timed_events.rev NULLS LAST, timed_events.source_order,
                 timed_events.entity_id, timed_events.action
        """,
        nativeQuery = true
    )
    fun findAuditedEvents(@Param("saleIds") saleIds: Collection<UUID>): List<SaleActivityBackfillRow>

    // created_on and created_by_id are the revision's, which the entity route cannot carry: the auditing listener
    // overwrites created_by_id on persist.
    @Modifying
    @Query(
        """
        INSERT INTO sale_activity (reference_number, sale_id, session_id, session_ref, action, outcome,
                                   created_by_id, created_on, details)
        VALUES (:referenceNumber, :saleId, :sessionId, :sessionRef, :actionCode, :outcomeCode,
                :createdById, TO_TIMESTAMP(:occurredOnEpochMillis / 1000.0), CAST(:detailsJson AS jsonb))
        """,
        nativeQuery = true
    )
    fun insertBackfilledRow(
        @Param("referenceNumber") referenceNumber: String,
        @Param("saleId") saleId: UUID,
        @Param("sessionId") sessionId: UUID,
        @Param("sessionRef") sessionRef: Long,
        @Param("actionCode") actionCode: String,
        @Param("outcomeCode") outcomeCode: String,
        @Param("createdById") createdById: UUID,
        @Param("occurredOnEpochMillis") occurredOnEpochMillis: Long,
        @Param("detailsJson") detailsJson: String,
    )

    @Query(value = "select nextval('seq_sale_activity_session_ref')", nativeQuery = true)
    fun nextSessionRef(): Long
}

interface SaleActivityBackfillRow {
    val saleId: UUID
    val occurredOnEpochMillis: Long
    val createdById: UUID
    val actionCode: String
    val beforeValue: String?
    val afterValue: String?
    val locationProductId: UUID?
    val paymentMethodId: UUID?
    val amount: BigDecimal?
    val reason: String?
    val adjustmentReasonId: UUID?
    val lineScoped: Boolean?
    val unitId: UUID?
    val previousUnitId: UUID?
}
