package app.myliberty.easy_records.locations.product_sales_report

import app.myliberty.easy_records.configuration.session.LocationSession
import app.myliberty.easy_records.configuration.session.OrgSession
import app.myliberty.easy_records.configuration.session.SessionContext
import app.myliberty.easy_records.configuration.session.SessionContextProvider
import app.myliberty.easy_records.locations.business.retail.reports.product_sales.DateSoldRange
import app.myliberty.easy_records.locations.business.retail.reports.product_sales.ProductSalesReportQueryBuilder
import app.myliberty.easy_records.locations.business.retail.reports.product_sales.ProductSalesReportWindow
import app.myliberty.easy_records.util.queries.QueryParameterNames
import app.myliberty.easy_records.util.queries.SqlQuery
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.testcontainers.containers.PostgreSQLContainer
import java.math.BigDecimal
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

// Executes the SQL the builder emits against Postgres. What is left cannot be reached from cucumber, which sells only
// at the real time: exact-second window edges and the calendar day in a given zone (todos/test-clock-seam.md).
class ProductSalesReportQueryBuilderPostgresTest {

    private lateinit var connection: Connection

    private val productId = UUID.randomUUID()
    private val otherProductId = UUID.randomUUID()
    private val cartonUnitId = UUID.randomUUID()
    private val pieceUnitId = UUID.randomUUID()
    private val reasonId = UUID.randomUUID()

    private val rangeFrom = OffsetDateTime.parse("2030-03-01T00:00:00Z")
    private val rangeBefore = OffsetDateTime.parse("2030-04-01T00:00:00Z")
    private val dateRange = DateSoldRange(rangeFrom, rangeBefore)

    private val twoAdjustmentLineId = UUID.randomUUID()
    private val plainLineId = UUID.randomUUID()

    @BeforeEach
    fun createSchemaAndFixtures() {
        connection = DriverManager.getConnection(postgres.jdbcUrl, postgres.username, postgres.password)
        connection.createStatement().use { statement ->
            statement.execute("DROP SCHEMA IF EXISTS product_sales_report_test CASCADE")
            statement.execute("CREATE SCHEMA product_sales_report_test")
            statement.execute("SET search_path TO product_sales_report_test")
            statement.execute(
                """CREATE TABLE sale (id UUID PRIMARY KEY, reference_number VARCHAR(30), status VARCHAR(5),
                   date_sold TIMESTAMP WITH TIME ZONE)"""
            )
            statement.execute(
                """CREATE TABLE sale_line (id UUID PRIMARY KEY, sale_id UUID, location_product_id UUID, unit_id UUID,
                   user_provided_quantity NUMERIC(19,4), storage_units_per_user_provided_unit BIGINT,
                   line_total NUMERIC(19,4))"""
            )
            statement.execute(
                """CREATE TABLE sale_line_cogs (id UUID PRIMARY KEY, sale_line_id UUID, cogs_total NUMERIC(19,4),
                   status VARCHAR(5))"""
            )
            statement.execute(
                """CREATE TABLE sale_adjustment (id UUID PRIMARY KEY, sale_id UUID, sale_line_id UUID, direction VARCHAR(5),
                   calculated_amount NUMERIC(19,4), adjustment_reason_id UUID, created_on TIMESTAMP WITH TIME ZONE)"""
            )
        }

        val twoAdjustmentSaleId = insertSale("SAL1", "CFM", "2030-03-20T10:00:00Z")
        insertLine(twoAdjustmentLineId, twoAdjustmentSaleId, productId, cartonUnitId, "2", 12, "100.00", "60.00")
        insertAdjustment(twoAdjustmentSaleId, twoAdjustmentLineId, "DISC", "10.00", 1)
        insertAdjustment(twoAdjustmentSaleId, twoAdjustmentLineId, "SRCH", "5.00", 2)
        insertAdjustment(twoAdjustmentSaleId, null, "DISC", "7.00", 3)

        val plainSaleId = insertSale("SAL2", "CFM", "2030-03-10T10:00:00Z")
        insertLine(plainLineId, plainSaleId, productId, pieceUnitId, "6", 1, "30.00", null)

        insertLine(UUID.randomUUID(), insertSale("SAL3", "VD", "2030-03-15T10:00:00Z"), productId, pieceUnitId, "1", 1, "999.00", "1.00")
        insertLine(UUID.randomUUID(), insertSale("SAL4", "DFT", "2030-03-16T10:00:00Z"), productId, pieceUnitId, "1", 1, "999.00", null)
        insertLine(UUID.randomUUID(), insertSale("SAL5", "CFM", "2030-04-01T00:00:00Z"), productId, pieceUnitId, "1", 1, "999.00", "1.00")
        insertLine(UUID.randomUUID(), insertSale("SAL6", "CFM", "2030-02-28T23:59:59Z"), productId, pieceUnitId, "1", 1, "999.00", "1.00")
        insertLine(UUID.randomUUID(), insertSale("SAL7", "CFM", "2030-03-12T10:00:00Z"), otherProductId, pieceUnitId, "1", 1, "999.00", "1.00")
    }

    @AfterEach
    fun closeConnection() {
        connection.close()
    }

    @Test
    fun `a window includes its first day and last day and excludes the day after`() {
        SessionContextProvider.setSession(
            SessionContext(
                organization = OrgSession(id = UUID.randomUUID(), schemaName = "org-a", timezone = "UTC"),
                location = LocationSession(id = UUID.randomUUID(), schemaName = "loc-1")
            )
        )
        try {
            val windowDateRange = ProductSalesReportWindow(LocalDate.of(2030, 3, 12), LocalDate.of(2030, 6, 10)).toDateRange()
            val oldestDayStartProductId = UUID.randomUUID()
            val dayBeforeWindowProductId = UUID.randomUUID()
            val todayEndProductId = UUID.randomUUID()
            val tomorrowStartProductId = UUID.randomUUID()
            insertLine(UUID.randomUUID(), insertSale("W1", "CFM", "2030-03-12T00:00:00Z"), oldestDayStartProductId, pieceUnitId, "1", 1, "10.00", "1.00")
            insertLine(UUID.randomUUID(), insertSale("W2", "CFM", "2030-03-11T23:59:59Z"), dayBeforeWindowProductId, pieceUnitId, "1", 1, "10.00", "1.00")
            insertLine(UUID.randomUUID(), insertSale("W3", "CFM", "2030-06-09T23:59:59Z"), todayEndProductId, pieceUnitId, "1", 1, "10.00", "1.00")
            insertLine(UUID.randomUUID(), insertSale("W4", "CFM", "2030-06-10T00:00:00Z"), tomorrowStartProductId, pieceUnitId, "1", 1, "10.00", "1.00")
            val predicate = ProductSalesReportQueryBuilder.buildAllProductsPredicate(windowDateRange)

            val rows = execute(ProductSalesReportQueryBuilder.buildSummaryQuery(predicate))

            val boundaryProductIds = setOf(oldestDayStartProductId, dayBeforeWindowProductId, todayEndProductId, tomorrowStartProductId)
            assertEquals(
                setOf(oldestDayStartProductId, todayEndProductId),
                rows.map { it.getValue("location_product_id") }.filter { it in boundaryProductIds }.toSet()
            )
        } finally {
            SessionContextProvider.clear()
        }
    }

    @Test
    fun `daily summary groups sales by the calendar day in the given zone`() {
        insertLine(UUID.randomUUID(), insertSale("D1", "CFM", "2030-03-21T03:00:00Z"), productId, pieceUnitId, "1", 1, "7.00", "1.00")
        val predicate = ProductSalesReportQueryBuilder.buildAllProductsPredicate(dateRange)

        fun grossSalesByDay(zone: String) = execute(ProductSalesReportQueryBuilder.buildDailySummaryQuery(predicate, zone))
            .filter { it.getValue("location_product_id") == productId }
            .associate { it.getValue("sold_on") to (it.getValue("gross_sales") as BigDecimal).toInt() }

        assertEquals(mapOf<Any?, Int>("2030-03-10" to 30, "2030-03-20" to 100, "2030-03-21" to 7), grossSalesByDay("UTC"))
        assertEquals(mapOf<Any?, Int>("2030-03-10" to 30, "2030-03-20" to 107), grossSalesByDay("America/Chicago"))
    }

    private fun insertSale(referenceNumber: String, status: String, dateSold: String): UUID {
        val saleId = UUID.randomUUID()
        connection.prepareStatement("INSERT INTO sale (id, reference_number, status, date_sold) VALUES (?, ?, ?, ?)").use { statement ->
            statement.setObject(1, saleId)
            statement.setString(2, referenceNumber)
            statement.setString(3, status)
            statement.setObject(4, OffsetDateTime.parse(dateSold))
            statement.executeUpdate()
        }
        return saleId
    }

    private fun insertLine(
        saleLineId: UUID,
        saleId: UUID,
        locationProductId: UUID,
        unitId: UUID,
        userProvidedQuantity: String,
        storageUnitsPerUserProvidedUnit: Long,
        lineTotal: String,
        cogsTotal: String?
    ) {
        connection.prepareStatement(
            """INSERT INTO sale_line (id, sale_id, location_product_id, unit_id, user_provided_quantity,
               storage_units_per_user_provided_unit, line_total) VALUES (?, ?, ?, ?, ?, ?, ?)"""
        ).use { statement ->
            statement.setObject(1, saleLineId)
            statement.setObject(2, saleId)
            statement.setObject(3, locationProductId)
            statement.setObject(4, unitId)
            statement.setBigDecimal(5, BigDecimal(userProvidedQuantity))
            statement.setLong(6, storageUnitsPerUserProvidedUnit)
            statement.setBigDecimal(7, BigDecimal(lineTotal))
            statement.executeUpdate()
        }
        if (cogsTotal != null) insertCogs(saleLineId, cogsTotal, "ACT")
    }

    private fun insertCogs(saleLineId: UUID, cogsTotal: String, status: String) {
        connection.prepareStatement(
            "INSERT INTO sale_line_cogs (id, sale_line_id, cogs_total, status) VALUES (?, ?, ?, ?)"
        ).use { statement ->
            statement.setObject(1, UUID.randomUUID())
            statement.setObject(2, saleLineId)
            statement.setBigDecimal(3, BigDecimal(cogsTotal))
            statement.setString(4, status)
            statement.executeUpdate()
        }
    }

    private fun insertAdjustment(saleId: UUID, saleLineId: UUID?, direction: String, calculatedAmount: String, createdOnSecond: Int) {
        connection.prepareStatement(
            """INSERT INTO sale_adjustment (id, sale_id, sale_line_id, direction, calculated_amount, adjustment_reason_id, created_on)
               VALUES (?, ?, ?, ?, ?, ?, ?)"""
        ).use { statement ->
            statement.setObject(1, UUID.randomUUID())
            statement.setObject(2, saleId)
            statement.setObject(3, saleLineId)
            statement.setString(4, direction)
            statement.setBigDecimal(5, BigDecimal(calculatedAmount))
            statement.setObject(6, reasonId)
            statement.setObject(7, OffsetDateTime.parse("2030-03-01T00:00:0${createdOnSecond}Z"))
            statement.executeUpdate()
        }
    }

    private fun execute(sqlQuery: SqlQuery, pageSize: Int? = null): List<Map<String, Any?>> {
        val parameterNames = mutableListOf<String>()
        val positionalSql = NAMED_PARAMETER.replace(sqlQuery.sql) { match ->
            parameterNames.add(match.groupValues[1])
            "?"
        }
        val parameters = if (pageSize == null) sqlQuery.params else sqlQuery.params + (QueryParameterNames.PAGE_SIZE to pageSize)
        connection.prepareStatement(positionalSql).use { statement ->
            parameterNames.forEachIndexed { index, name -> bind(statement, index + 1, parameters.getValue(name)) }
            statement.executeQuery().use { resultSet ->
                val columnLabels = (1..resultSet.metaData.columnCount).map { resultSet.metaData.getColumnLabel(it).lowercase() }
                val rows = mutableListOf<Map<String, Any?>>()
                while (resultSet.next()) {
                    rows.add(columnLabels.mapIndexed { index, label -> label to resultSet.getObject(index + 1) }.toMap())
                }
                return rows
            }
        }
    }

    private fun bind(statement: PreparedStatement, index: Int, value: Any) {
        when (value) {
            is Array<*> -> statement.setArray(index, connection.createArrayOf("uuid", value))
            else -> statement.setObject(index, value)
        }
    }

    private companion object {
        private val postgres = PostgreSQLContainer<Nothing>("postgres:16")

        @BeforeAll
        @JvmStatic
        fun startPostgres() {
            // Docker Desktop 29 reports a minimum supported API version of 1.44; see ContainerInitializer
            System.setProperty("api.version", "1.44")
            postgres.start()
        }

        @AfterAll
        @JvmStatic
        fun stopPostgres() {
            postgres.stop()
        }

        val NAMED_PARAMETER = Regex("(?<!:):([A-Za-z][A-Za-z0-9_]*)")
    }
}
