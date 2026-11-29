package app.myliberty.easy_records.cucumber.support

// Parallel cucumber runs start one JVM per worker with -Dcucumber.worker=<id>. Every tenant name a worker creates
// carries the id, so its schemas are named *_w<id> and the cleaner only touches those. Without the property, names are
// the plain ones and the suite behaves as a single run.
object CucumberWorker {

  const val MAX_WORKERS = 15

  private val workerId: String? = System.getProperty("cucumber.worker")?.takeIf { it.isNotBlank() }

  val schemaSuffix: String? = workerId?.let { "_w$it" }

  // Redis has 16 logical databases. Each worker's sale sessions live in its own database, so one worker's cleanup
  // cannot delete another worker's sessions. Without a worker the default database 0 is used, as before.
  val redisDatabase: Int = workerId?.let { id ->
    id.toIntOrNull()?.takeIf { it in 1..MAX_WORKERS }
      ?: error("cucumber.worker must be an integer from 1 to $MAX_WORKERS, got '$id'")
  } ?: 0

  // Topic and consumer-group prefix for this worker. Empty without a worker, which keeps the production names.
  val kafkaNamespace: String = workerId?.let { "w$it." } ?: ""

  fun schemaName(baseSchemaName: String): String = baseSchemaName + (schemaSuffix ?: "")

  fun databaseName(baseDatabaseName: String): String = baseDatabaseName + (schemaSuffix ?: "")

  fun subdomain(baseSubdomain: String): String = workerId?.let { "$baseSubdomain-w$it" } ?: baseSubdomain

  fun displayName(baseDisplayName: String): String = workerId?.let { "$baseDisplayName w$it" } ?: baseDisplayName
}
