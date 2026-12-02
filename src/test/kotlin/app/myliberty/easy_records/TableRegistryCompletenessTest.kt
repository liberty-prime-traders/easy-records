package app.myliberty.easy_records

import app.myliberty.easy_records.util.model.TableName
import app.myliberty.easy_records.util.model.TableNames
import org.junit.jupiter.api.Test
import org.yaml.snakeyaml.Yaml
import java.io.File
import kotlin.test.assertTrue

class TableRegistryCompletenessTest {

    private val registryEntriesDir =
        File("src/main/resources/db/changelog/platform/seeded_tables/registry_entries")

    private val deletedTableNamePattern = Regex("table_name\\s*=\\s*'([^']+)'")

    @Test
    fun `every TableNames constant has a table_registry seed entry`() {
        val missing = tableNamesConstants() - registeredTableNames()
        assertTrue(
            missing.isEmpty(),
            "These tables are declared in TableNames but have no seed entry under registry_entries/: " +
                "${missing.sorted()}. Add a table_registry insert changeset for each (see esrc-db)."
        )
    }

    @Test
    fun `every table_registry seed entry still matches a declared TableNames constant`() {
        val orphaned = registeredTableNames() - tableNamesConstants()
        assertTrue(
            orphaned.isEmpty(),
            "These table_registry seed entries no longer match any TableNames constant " +
                "(stale rename or removed table?): ${orphaned.sorted()}"
        )
    }

    @Test
    fun `every TableNames constant has a matching TableName enum entry`() {
        val missing = tableNamesConstants() - tableNameEnumValues()
        assertTrue(
            missing.isEmpty(),
            "These tables are declared in TableNames but have no TableName enum entry: " +
                "${missing.sorted()}. Add an entry with the correct SchemaLevel (see esrc-db)."
        )
    }

    @Test
    fun `every TableName enum entry still matches a declared TableNames constant`() {
        val orphaned = tableNameEnumValues() - tableNamesConstants()
        assertTrue(
            orphaned.isEmpty(),
            "These TableName enum entries no longer match any TableNames constant " +
                "(stale rename or removed table?): ${orphaned.sorted()}"
        )
    }

    private fun tableNameEnumValues(): Set<String> =
        TableName.entries.map { it.code }.toSet()

    private fun tableNamesConstants(): Set<String> =
        TableNames::class.java.declaredFields
            .filter { it.type == String::class.java }
            .onEach { it.isAccessible = true }
            .map { it.get(null) as String }
            .toSet()

    private fun registeredTableNames(): Set<String> {
        val yaml = Yaml()
        val registryFiles = requireNotNull(registryEntriesDir.listFiles { file -> file.extension == "yml" }) {
            "Registry entries directory not found: $registryEntriesDir"
        }
        val insertedTableNames = registryFiles
            .mapNotNull { file -> extractTableName(yaml.load(file.inputStream())) }
            .toSet()
        val deletedTableNames = registryFiles
            .flatMap { file -> extractDeletedTableNames(yaml.load(file.inputStream())) }
            .toSet()
        return insertedTableNames - deletedTableNames
    }

    @Suppress("UNCHECKED_CAST")
    private fun extractDeletedTableNames(root: Map<String, Any>): List<String> {
        val changeLogEntries = root["databaseChangeLog"] as List<Map<String, Any>>
        return changeLogEntries.flatMap { entry ->
            val changeSet = entry["changeSet"] as? Map<String, Any> ?: return@flatMap emptyList()
            val changes = changeSet["changes"] as List<Map<String, Any>>
            changes.mapNotNull { change ->
                val delete = change["delete"] as? Map<String, Any> ?: return@mapNotNull null
                val whereClause = delete["where"] as? String ?: return@mapNotNull null
                deletedTableNamePattern.find(whereClause)?.groupValues?.get(1)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun extractTableName(root: Map<String, Any>): String? {
        val changeLogEntries = root["databaseChangeLog"] as List<Map<String, Any>>
        return changeLogEntries.firstNotNullOfOrNull { entry ->
            val changeSet = entry["changeSet"] as? Map<String, Any> ?: return@firstNotNullOfOrNull null
            val changes = changeSet["changes"] as List<Map<String, Any>>
            changes.firstNotNullOfOrNull { change ->
                val insert = change["insert"] as? Map<String, Any> ?: return@firstNotNullOfOrNull null
                val columns = insert["columns"] as List<Map<String, Any>>
                columns.firstNotNullOfOrNull { columnWrapper ->
                    val column = columnWrapper["column"] as Map<String, Any>
                    (column["value"] as? String)?.takeIf { column["name"] == "table_name" }
                }
            }
        }
    }
}
