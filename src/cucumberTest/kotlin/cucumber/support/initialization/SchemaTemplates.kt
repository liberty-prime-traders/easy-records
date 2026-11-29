package app.myliberty.easy_records.cucumber.support.initialization

import app.myliberty.easy_records.configuration.datasource.DataSourceBeanNames
import app.myliberty.easy_records.cucumber.support.CucumberWorker
import app.myliberty.easy_records.util.business.SchemaCreator
import app.myliberty.easy_records.util.business.SchemaNameGenerator
import app.myliberty.easy_records.util.model.TableNames
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.containers.PostgreSQLContainer
import java.sql.Connection
import javax.sql.DataSource

// Each worker gets its own database, created from a template database. The template is migrated once per Postgres
// container and never booted, so it holds migrations and changelog-seeded rows only. CREATE DATABASE ... TEMPLATE copies
// the files, and the copy's schemas are renamed to the names this worker's tenants use.
object SchemaTemplates {

  private const val TEMPLATE_DATABASE_SUFFIX = "_template"
  private const val TEMPLATE_PLATFORM = "template_platform"
  private const val TEMPLATE_ORGANIZATION = "template_org"
  private const val TEMPLATE_LOCATION = "template_loc"

  // Plain paths, the same form application.yml gives the organization and location changelogs. The classpath: prefix
  // is only understood by Spring's resource loader, not by the Liquibase command SchemaCreator runs.
  private const val PLATFORM_CHANGELOG = "db/changelog/platform/db-changelog-master.yml"
  private const val ORGANIZATION_CHANGELOG = "db/changelog/organizations/db-changelog-master.yml"
  private const val LOCATION_CHANGELOG = "db/changelog/locations/db-changelog-master.yml"

  // Workers start concurrently. The lock covers only template creation and migration, so two workers never migrate the
  // same template. Each worker's CREATE DATABASE and renames run outside it.
  private const val TEMPLATE_BUILD_LOCK_KEY = 4711

  fun jdbcUrl(postgres: PostgreSQLContainer<*>, databaseName: String): String =
    "jdbc:postgresql://${postgres.host}:${postgres.getMappedPort(5432)}/$databaseName"

  fun prepareWorkerDatabase(postgres: PostgreSQLContainer<*>) {
    if (CucumberWorker.schemaSuffix == null) return
    val templateDatabaseName = postgres.databaseName + TEMPLATE_DATABASE_SUFFIX
    val workerDatabaseName = CucumberWorker.databaseName(postgres.databaseName)
    postgres.createConnection("").use { adminConnection ->
      adminConnection.createStatement().use { statement ->
        statement.execute("SELECT pg_advisory_lock($TEMPLATE_BUILD_LOCK_KEY)")
      }
      ensureDatabase(adminConnection, templateDatabaseName, templateDatabaseName = null)
      ensureTemplates(dataSource(postgres, templateDatabaseName))
      adminConnection.createStatement().use { statement ->
        statement.execute("SELECT pg_advisory_unlock($TEMPLATE_BUILD_LOCK_KEY)")
      }
      ensureDatabase(adminConnection, workerDatabaseName, templateDatabaseName = templateDatabaseName)
    }
    renameTemplateSchemas(dataSource(postgres, workerDatabaseName))
  }

  private fun ensureDatabase(adminConnection: Connection, databaseName: String, templateDatabaseName: String?) {
    if (databaseExists(adminConnection, databaseName)) return
    val fromTemplate = templateDatabaseName?.let { " TEMPLATE \"$it\"" } ?: ""
    adminConnection.createStatement().use { statement ->
      statement.execute("CREATE DATABASE \"$databaseName\"$fromTemplate")
    }
  }

  private fun ensureTemplates(templateDataSource: DataSource) {
    ensureTemplate(templateDataSource, TEMPLATE_PLATFORM, PLATFORM_CHANGELOG)
    releaseLiquibaseLock(templateDataSource, TEMPLATE_PLATFORM)
    markTableRegistryValidated(templateDataSource)
    ensureTemplate(templateDataSource, TEMPLATE_ORGANIZATION, ORGANIZATION_CHANGELOG)
    releaseLiquibaseLock(templateDataSource, TEMPLATE_ORGANIZATION)
    ensureTemplate(templateDataSource, TEMPLATE_LOCATION, LOCATION_CHANGELOG)
    releaseLiquibaseLock(templateDataSource, TEMPLATE_LOCATION)
  }

  // BoilerPlateDataInitializer marks every registry row validated on each worker's first boot, one save per row. Setting
  // the flag once here means the template already carries it, so no worker has rows left to save.
  private fun markTableRegistryValidated(templateDataSource: DataSource) {
    templateDataSource.connection.use { connection ->
      connection.createStatement().use { statement ->
        statement.executeUpdate(
          "UPDATE \"$TEMPLATE_PLATFORM\".${TableNames.TABLE_REGISTRY} SET validated = TRUE WHERE validated = FALSE"
        )
      }
    }
  }

  private fun ensureTemplate(dataSource: DataSource, templateSchemaName: String, changelog: String) {
    if (schemaExists(dataSource, templateSchemaName)) return
    SchemaCreator.createSchema(templateSchemaName, dataSource, changelog)
  }

  private fun renameTemplateSchemas(workerDataSource: DataSource) {
    renameSchema(
      workerDataSource,
      TEMPLATE_PLATFORM,
      CucumberWorker.schemaName(DataSourceBeanNames.PLATFORM_SCHEMA_NAME)
    )
    renameSchema(
      workerDataSource,
      TEMPLATE_ORGANIZATION,
      SchemaNameGenerator.convertTrustedSubdomainToSchema(BoilerPlateDataInitializer.SUBDOMAIN, "org")
    )
    renameSchema(
      workerDataSource,
      TEMPLATE_LOCATION,
      SchemaNameGenerator.generateSchemaName(CucumberWorker.displayName("Test Location"), "loc")
    )
  }

  private fun renameSchema(dataSource: DataSource, templateSchemaName: String, targetSchemaName: String) {
    if (!schemaExists(dataSource, templateSchemaName)) return
    dataSource.connection.use { connection ->
      connection.createStatement().use { statement ->
        statement.execute("ALTER SCHEMA \"$templateSchemaName\" RENAME TO \"$targetSchemaName\"")
      }
    }
  }

  private fun dataSource(postgres: PostgreSQLContainer<*>, databaseName: String): DataSource =
    DriverManagerDataSource(jdbcUrl(postgres, databaseName), postgres.username, postgres.password)

  private fun releaseLiquibaseLock(dataSource: DataSource, schemaName: String) {
    dataSource.connection.use { connection ->
      connection.createStatement().use { statement ->
        statement.executeUpdate(
          "UPDATE \"$schemaName\".databasechangeloglock SET locked = FALSE, lockgranted = NULL, lockedby = NULL"
        )
      }
    }
  }

  private fun databaseExists(adminConnection: Connection, databaseName: String): Boolean =
    adminConnection.prepareStatement("SELECT 1 FROM pg_database WHERE datname = ?").use { statement ->
      statement.setString(1, databaseName)
      statement.executeQuery().use { resultSet -> resultSet.next() }
    }

  private fun schemaExists(dataSource: DataSource, schemaName: String): Boolean =
    dataSource.connection.use { connection ->
      connection.prepareStatement("SELECT 1 FROM information_schema.schemata WHERE schema_name = ?").use { statement ->
        statement.setString(1, schemaName)
        statement.executeQuery().use { resultSet -> resultSet.next() }
      }
    }
}
