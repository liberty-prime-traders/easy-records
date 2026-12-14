plugins {
    id("easyrecords.kotlin-library")
}

val catalog = the<VersionCatalogsExtension>().named("libs")

val cucumberTestSourceSet: SourceSet = sourceSets.create("cucumberTest") {
    compileClasspath += sourceSets.main.get().output + sourceSets.test.get().output
    runtimeClasspath += sourceSets.main.get().output + sourceSets.test.get().output
}

configurations.named("cucumberTestImplementation") {
    extendsFrom(configurations.testImplementation.get())
}
configurations.named("cucumberTestRuntimeOnly") {
    extendsFrom(configurations.testRuntimeOnly.get())
}

val cucumberRuntimeOnlyLibraries = listOf("junit-platform-suite-engine", "junit-platform-launcher")
val cucumberImplementationLibraries = listOf(
    "cucumber-java",
    "cucumber-spring",
    "cucumber-junit-platform-engine",
    "rest-assured",
    "rest-assured-kotlin-extensions",
    "junit-platform-suite-api",
    "testcontainers-postgresql",
    "testcontainers-kafka",
    "awaitility-kotlin"
)

dependencies {
    cucumberRuntimeOnlyLibraries.forEach { libraryAlias ->
        add("cucumberTestRuntimeOnly", catalog.findLibrary(libraryAlias).get())
    }
    cucumberImplementationLibraries.forEach { libraryAlias ->
        add("cucumberTestImplementation", catalog.findLibrary(libraryAlias).get())
    }
}

// The default applies to every Test task; a lane that sets its own tag expression keeps it.
tasks.withType<Test>().configureEach {
    systemProperty("cucumber.junit-platform.naming-strategy", "long")
    if (!systemProperties.containsKey("cucumber.filter.tags")) {
        systemProperty("cucumber.filter.tags", System.getProperty("cucumber.filter.tags") ?: "not @ignore")
    }
    System.getProperty("cucumber.worker")?.let { systemProperty("cucumber.worker", it) }
    // Netty (used by Testcontainers) calls sun.misc.Unsafe, which JDK 24+ warns about unless this flag allows it.
    jvmArgs("--sun-misc-unsafe-memory-access=allow")
}

fun registerCucumberLaneTask(
    taskName: String,
    tagExpression: String,
    descriptionText: String,
    taskGroup: String = "verification",
    configureLane: Test.() -> Unit = {}
) {
    tasks.register<Test>(taskName) {
        group = taskGroup
        description = descriptionText
        testClassesDirs = cucumberTestSourceSet.output.classesDirs
        classpath = cucumberTestSourceSet.runtimeClasspath
        // One fork per worker, each its own Spring context. Serial GC and C1-only JIT cut startup cost per fork.
        maxHeapSize = "1536m"
        jvmArgs("-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1")
        // Only the @Suite runner: the Postgres query tests in the same source set start their own containers and must not run on every lane.
        useJUnitPlatform { includeEngines("junit-platform-suite") }
        systemProperty("cucumber.filter.tags", tagExpression)
        configureLane()
    }
}

registerCucumberLaneTask(
    "cucumberSmokeTest",
    "@smoke and not @ignore",
    "Runs only cucumber smoke scenarios."
)

registerCucumberLaneTask(
    "cucumberKafkaProducerTest",
    "@publishes-to-kafka and not @consumes-from-kafka and not @ignore",
    "Runs cucumber kafka producer scenarios."
)

registerCucumberLaneTask(
    "cucumberKafkaConsumerTest",
    "@consumes-from-kafka and not @ignore",
    "Runs cucumber kafka consumer scenarios."
)

// A separate task from the parallel workers so coverage runs never overwrite their results, and so the coverage data
// lands in its own build/jacoco/cucumberCoverageTest.exec.
registerCucumberLaneTask(
    "cucumberCoverageTest",
    System.getProperty("cucumber.filter.tags") ?: "not @ignore",
    "Runs the cucumber suite for coverage; honors -Dcucumber.filter.tags, -Dcucumber.features and -PcoveragePackage."
) {
    val selectedFeaturePaths: String? = System.getProperty("cucumber.features")
    if (selectedFeaturePaths != null) {
        systemProperty("cucumber.features", selectedFeaturePaths)
    }
}

// Parallel runs: one Test task per worker, each in its own JVM with its own Redis database, schema set and Kafka
// topic/consumer-group namespace. Use -Pcucumber.workers=N (1 to 15, default 4). The workers only run at the same time
// because gradle.properties sets org.gradle.parallel.
val CUCUMBER_PARALLEL_GROUP = "cucumber parallel"

val cucumberWorkerCount: Int = (findProperty("cucumber.workers") as String?)?.toInt() ?: 4
check(cucumberWorkerCount in 1..15) {
    "cucumber.workers must be between 1 and 15 (one Redis database per worker), got $cucumberWorkerCount"
}

val cucumberFeaturesRoot = file("src/cucumberTest/resources/features")

// -Pcucumber.folder=<path,path> limits the parallel run to those folders, each given relative to the features root
// (locations/retail/stock_revision) or to the project. The selected files are still split among the workers.
val cucumberFolderFilters: List<String> = (findProperty("cucumber.folder") as String?)
    ?.split(',')?.map { it.trim().trim('/') }?.filter { it.isNotEmpty() }.orEmpty()
val cucumberFolderRoots: List<File> = cucumberFolderFilters.map { folderPath ->
    listOf(File(cucumberFeaturesRoot, folderPath), File(projectDir, folderPath)).firstOrNull { it.isDirectory }
        ?: throw GradleException("cucumber.folder '$folderPath' is not a folder under $cucumberFeaturesRoot or the project")
}

// -Pcucumber.featurePaths=<path,path> limits the parallel run to those files (project-relative), used by verify.sh.
val cucumberFeatureListFilter: List<String>? = (findProperty("cucumber.featurePaths") as String?)
    ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }

val cucumberFeaturePaths: List<String> = cucumberFolderRoots.ifEmpty { listOf(cucumberFeaturesRoot) }
    .flatMap { folderRoot -> folderRoot.walkTopDown().toList() }
    .filter { it.isFile && it.name.endsWith(".feature") }
    .map { it.relativeTo(projectDir).path }
    .distinct()
    .filter { cucumberFeatureListFilter == null || it in cucumberFeatureListFilter }
    .sorted()
    .also { selectedPaths ->
        check(selectedPaths.isNotEmpty()) {
            "No .feature files selected by cucumber.folder '${cucumberFolderFilters.joinToString(",")}' " +
                "and cucumber.featurePaths '${cucumberFeatureListFilter?.joinToString(",").orEmpty()}'"
        }
    }

// Seconds per feature file, written by the cucumberDurations task from the latest test results. Without the file,
// every feature counts the same and the split is by count.
val cucumberDurationsFile = file("cucumber-durations.properties")
val cucumberDurations: Map<String, Double> = if (cucumberDurationsFile.exists()) {
    cucumberDurationsFile.readLines()
        .filter { it.contains('=') }
        .associate { it.substringBefore('=') to it.substringAfter('=').toDouble() }
} else {
    emptyMap()
}
val averageDuration: Double = cucumberDurations.values.average().takeIf { !it.isNaN() } ?: 1.0

// Longest-first: each feature goes to the worker with the least total time so far, so slow features spread out.
val cucumberFeaturesByWorker: List<List<String>> = run {
    val weights = cucumberFeaturePaths.associateWith { cucumberDurations[it] ?: averageDuration }
    val buckets = List(cucumberWorkerCount) { mutableListOf<String>() }
    val loads = DoubleArray(cucumberWorkerCount)
    weights.entries.sortedByDescending { it.value }.forEach { (path, weight) ->
        val lightest = loads.indices.minBy { loads[it] }
        buckets[lightest].add(path)
        loads[lightest] += weight
    }
    buckets.map { it.sorted() }
}

val cucumberWorkerTaskNames: List<String> = cucumberFeaturesByWorker.mapIndexedNotNull { index, featuresForWorker ->
    val worker = index + 1
    if (featuresForWorker.isEmpty()) {
        null
    } else {
        val taskName = "cucumberWorker$worker"
        registerCucumberLaneTask(
            taskName,
            "not @ignore",
            "Runs worker $worker of the parallel cucumber suite.",
            taskGroup = CUCUMBER_PARALLEL_GROUP
        ) {
            systemProperty("cucumber.worker", worker.toString())
            systemProperty("cucumber.features", featuresForWorker.joinToString(","))
            val workerReport = "build/reports/cucumber-worker-$worker"
            systemProperty("cucumber.plugin", "pretty, html:$workerReport.html, json:$workerReport.json")
        }
        taskName
    }
}

// Run after a full parallel run. Rewrites cucumber-durations.properties from the newest result of each feature.
tasks.register("cucumberDurations") {
    group = CUCUMBER_PARALLEL_GROUP
    description = "Writes cucumber-durations.properties from the latest test results, to balance workers by duration."
    val featurePaths = cucumberFeaturePaths
    val durationsFile = cucumberDurationsFile
    val resultsDirectory = layout.buildDirectory.dir("test-results").get().asFile
    val rootDirectory = projectDir
    doLast {
        val newestByTitle = mutableMapOf<String, Pair<Long, Double>>()
        val builder = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
        resultsDirectory.walkTopDown().filter { it.isFile && it.extension == "xml" }.forEach { resultFile ->
            val modified = resultFile.lastModified()
            val suites = builder.parse(resultFile).getElementsByTagName("testsuite")
            for (index in 0 until suites.length) {
                val suite = suites.item(index) as org.w3c.dom.Element
                val title = suite.getAttribute("name")
                val seconds = suite.getAttribute("time").toDoubleOrNull() ?: 0.0
                val known = newestByTitle[title]
                if (known == null || modified > known.first) newestByTitle[title] = modified to seconds
            }
        }
        val lines = featurePaths.mapNotNull { path ->
            val title = File(rootDirectory, path).useLines { lines ->
                lines.firstOrNull { it.trimStart().startsWith("Feature:") }
            }?.substringAfter("Feature:")?.trim()
            title?.let { newestByTitle[it] }?.let { "$path=${it.second}" }
        }
        durationsFile.writeText(lines.joinToString("\n", postfix = "\n"))
        println("Wrote ${lines.size} of ${featurePaths.size} feature durations to ${durationsFile.name}")
    }
}

tasks.register("cucumberParallel") {
    group = CUCUMBER_PARALLEL_GROUP
    description = "Runs the cucumber suite as parallel workers (-Pcucumber.workers=N)."
    dependsOn(cucumberWorkerTaskNames)
}
