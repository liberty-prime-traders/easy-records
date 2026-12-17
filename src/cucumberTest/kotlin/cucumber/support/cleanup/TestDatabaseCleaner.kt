package app.myliberty.easy_records.cucumber.support.cleanup

import app.myliberty.easy_records.configuration.datasource.DataSourceBeanNames
import app.myliberty.easy_records.cucumber.support.CucumberWorker
import app.myliberty.easy_records.util.model.TableNames
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import javax.sql.DataSource

@Component
class TestDatabaseCleaner(
  @Qualifier(DataSourceBeanNames.PLATFORM_SCHEMA_DATA_SOURCE)
  platformDataSource: DataSource,
) {

  private val template = JdbcTemplate(platformDataSource)

  companion object {
    private val PROTECTED_SCHEMAS = setOf("pg_catalog", "information_schema")
    private val PROTECTED_TABLES = setOf(
      "databasechangelog",
      "databasechangeloglock",
      "revinfo",

      TableNames.DB_VERSION,
      TableNames.SYS_USER,
      TableNames.PLATFORM_ROLE_ASSIGNMENT,
      TableNames.RESERVED_SUBDOMAIN,
      TableNames.TABLE_REGISTRY,
      TableNames.ORGANIZATION,
      TableNames.ORGANIZATION_AUDIT,
      TableNames.AUTHORIZATION_PASS,
      TableNames.AUTHORIZATION_PASS_AUDIT,

      TableNames.LOCATION,
      TableNames.LOCATION_AUDIT,

      TableNames.ORGANIZATION_USER,
      TableNames.ORGANIZATION_ADMIN,

      TableNames.MODULE_GRANT,
      TableNames.ORGANIZATION_SIGNUP_TEMPLATE,

      TableNames.JURISDICTION_TYPE,
      TableNames.JURISDICTION_TYPE_AUDIT,
      TableNames.JURISDICTION,
      TableNames.JURISDICTION_AUDIT
    )
  }

  // The first reset of the JVM scans for schemas that already exist. Later schemas arrive through addSchemaToClean.
  private var scannedExistingSchemas = false
  private val schemaNamesToClean = mutableSetOf<String>()
  private var cachedTruncateSql: String? = null

  // Steps that create a schema call this with its name, so the next reset makes it unlogged and includes it.
  fun addSchemaToClean(schemaName: String) {
    schemaNamesToClean.add(schemaName)
  }

  fun clean() {
    if (!scannedExistingSchemas) {
      schemaNamesToClean.addAll(currentSchemaNames())
      scannedExistingSchemas = true
    }
    if (schemaNamesToClean.isNotEmpty()) {
      schemaNamesToClean.forEach { makeSchemaUnlogged(it) }
      schemaNamesToClean.clear()
      cachedTruncateSql = buildTruncateSql()
    }
    cachedTruncateSql?.let { template.execute(it) }
  }

  private fun currentSchemaNames(): List<String> {
    val schemaList = PROTECTED_SCHEMAS.joinToString(",") { "'$it'" }
    val scope = "WHERE schema_name NOT IN ($schemaList) AND LEFT(schema_name, 9) <> 'template_'" +
      workerSchemaScope("schema_name")
    val schemaNames = template.queryForList(
      "SELECT schema_name FROM information_schema.schemata $scope",
      String::class.java
    )
    return schemaNames.sorted()
  }

  // Unlogged tables skip the write-ahead log. A crash empties them, which is acceptable for a throwaway test database.
  private fun makeSchemaUnlogged(schemaName: String) {
    val permanentTables = template.queryForList(
      "SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace " +
        "WHERE n.nspname = ? AND c.relkind = 'r' AND c.relpersistence = 'p'",
      String::class.java,
      schemaName
    )
    // Postgres refuses to unlog a table that a logged table references, so referencing tables are unlogged first.
    val pendingTables = permanentTables.toMutableSet()
    val foreignKeyPairs = template.query(
      "SELECT referencing.relname, referenced.relname FROM pg_constraint con " +
        "JOIN pg_class referencing ON referencing.oid = con.conrelid " +
        "JOIN pg_class referenced ON referenced.oid = con.confrelid " +
        "JOIN pg_namespace n ON n.oid = referencing.relnamespace " +
        "WHERE con.contype = 'f' AND n.nspname = ? AND referenced.relnamespace = referencing.relnamespace",
        { rs, _ -> rs.getString(1) to rs.getString(2) },
      schemaName
    )
    while (pendingTables.isNotEmpty()) {
      val readyTables = pendingTables.filter { tableName ->
        foreignKeyPairs.none { (referencingName, referencedName) ->
          referencedName == tableName && referencingName != tableName && referencingName in pendingTables
        }
      }
      check(readyTables.isNotEmpty()) { "Foreign keys block unlogging in $schemaName: ${pendingTables.sorted()}" }
      readyTables.forEach { tableName ->
        template.execute("ALTER TABLE ${quoteIdentifier(schemaName)}.${quoteIdentifier(tableName)} SET UNLOGGED")
      }
      pendingTables.removeAll(readyTables.toSet())
    }
  }

  // All schemas share one database, so a worker's reset is limited to the schemas named with its suffix. Without a
  // worker the scope stays the whole database, as before.
  private fun buildTruncateSql(): String? {
    val schemaList = PROTECTED_SCHEMAS.joinToString(",") { "'$it'" }
    val tableList = PROTECTED_TABLES.joinToString(",") { "'$it'" }
    val scope = "WHERE table_type = 'BASE TABLE' AND table_schema NOT IN ($schemaList) AND table_name NOT IN ($tableList)" +
      " AND LEFT(table_schema, 9) <> 'template_'" + workerSchemaScope("table_schema")

    val tables = template.query(
      "SELECT table_schema, table_name FROM information_schema.tables $scope ORDER BY table_schema, table_name"
    ) { rs, _ ->
      "${quoteIdentifier(rs.getString("table_schema"))}.${quoteIdentifier(rs.getString("table_name"))}"
    }

    return if (tables.isEmpty()) null
    else "TRUNCATE TABLE ${tables.joinToString(", ")} RESTART IDENTITY CASCADE"
  }

  private fun workerSchemaScope(schemaColumn: String): String {
    val suffix = CucumberWorker.schemaSuffix ?: return ""
    return " AND RIGHT($schemaColumn, ${suffix.length}) = '$suffix'"
  }

  private fun quoteIdentifier(identifier: String): String {
    return "\"${identifier.replace("\"", "\"\"")}\""
  }
}
