package app.myliberty.easy_records.cucumber.support.initialization

import app.myliberty.easy_records.configuration.datasource.DataSourceBeanNames
import app.myliberty.easy_records.cucumber.support.CucumberWorker
import org.springframework.context.ApplicationContextInitializer
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.test.context.support.TestPropertySourceUtils
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.kafka.ConfluentKafkaContainer
import java.io.File
import java.io.RandomAccessFile
import java.sql.DriverManager

class ContainerInitializer : ApplicationContextInitializer<ConfigurableApplicationContext> {

  companion object {
    private const val REDIS_INTERNAL_PORT = 6379

    private val postgres by lazy {
      startSharedContainer(
        PostgreSQLContainer<Nothing>("postgres:16").apply {
          withCommand(
            "postgres",
            "-c", "max_connections=200",
            "-c", "fsync=off",
            "-c", "synchronous_commit=off",
            "-c", "full_page_writes=off",
            "-c", "autovacuum=off",
          )
          withDatabaseName("esr_e2e_test")
          withUsername("esr_test_user")
          withPassword("esr_test_password")
          withReuse(true)
        }
      )
    }

    private val kafka by lazy {
      startSharedContainer(
        ConfluentKafkaContainer("confluentinc/cp-kafka:7.6.0").apply {
          withEnv("KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS", "0")
          withReuse(true)
        }
      )
    }

    // Workers share this Redis container; CucumberWorker.redisDatabase keeps each worker's keys in its own logical database.
    private val redisContainer by lazy {
      startSharedContainer(
        GenericContainer<Nothing>("redis:7-alpine").apply {
          withExposedPorts(REDIS_INTERNAL_PORT)
          withReuse(true)
        }
      )
    }

    // Testcontainers' reuse lookup is not atomic: worker JVMs that start together each find nothing and create their own
    // container. A file lock across JVMs makes the first start finish before the next one looks for a reusable container.
    private fun <C : GenericContainer<*>> startSharedContainer(container: C): C {
      val lockFile = File(System.getProperty("java.io.tmpdir"), "esr-cucumber-container-start.lock")
      RandomAccessFile(lockFile, "rw").use { file ->
        val lock = file.channel.lock()
        try {
          container.start()
        } finally {
          lock.release()
        }
      }
      return container
    }
  }

  override fun initialize(context: ConfigurableApplicationContext) {
    // Docker Desktop 29 reports a minimum supported API version of 1.44.
    // Testcontainers 1.x / docker-java can fail Docker environment discovery if this is pinned lower.
    System.setProperty("api.version", "1.44")
    val databaseName = CucumberWorker.databaseName(postgres.databaseName)
    val jdbcUrl = SchemaTemplates.jdbcUrl(postgres, databaseName)
    SchemaTemplates.prepareWorkerDatabase(postgres)
    val platformSchemaName = CucumberWorker.schemaName(DataSourceBeanNames.PLATFORM_SCHEMA_NAME)
    DriverManager.getConnection(jdbcUrl, postgres.username, postgres.password).use { connection ->
      connection.createStatement().use { statement ->
        statement.execute("CREATE SCHEMA IF NOT EXISTS $platformSchemaName")
      }
    }
    TestPropertySourceUtils.addInlinedPropertiesToEnvironment(
      context,
      "spring.datasource.location.jdbc-url=$jdbcUrl",
      "spring.datasource.location.username=${postgres.username}",
      "spring.datasource.location.password=${postgres.password}",
      "spring.datasource.location.maximum-pool-size=4",
      "spring.datasource.platform.jdbc-url=$jdbcUrl?currentSchema=$platformSchemaName",
      "spring.datasource.platform.username=${postgres.username}",
      "spring.datasource.platform.password=${postgres.password}",
      "spring.datasource.platform.maximum-pool-size=4",
      "spring.datasource.organization.jdbc-url=$jdbcUrl",
      "spring.datasource.organization.username=${postgres.username}",
      "spring.datasource.organization.password=${postgres.password}",
      "spring.datasource.organization.maximum-pool-size=4",
      "spring.data.redis.host=${redisContainer.host}",
      "spring.data.redis.port=${redisContainer.getMappedPort(REDIS_INTERNAL_PORT)}",
      "spring.data.redis.database=${CucumberWorker.redisDatabase}",
      "spring.data.redis.timeout=10s",
      "esr.kafka.namespace=${CucumberWorker.kafkaNamespace}",
      "spring.kafka.bootstrap-servers=${kafka.bootstrapServers}",
      "esr.kafka.enabled=true",
      "spring.kafka.admin.auto-create=true",
      "spring.kafka.listener.auto-startup=false",
      "esr.platform-liquibase.enabled=${CucumberWorker.schemaSuffix == null}",
      "spring.jpa.hibernate.ddl-auto=none",
      "esr.product-search.client-side-filter-threshold=0"
    )
  }
}
