package app.myliberty.easy_records.cucumber.steps.database

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import io.cucumber.java.ParameterType
import io.cucumber.java.en.Then
import app.myliberty.easy_records.cucumber.support.AsyncPosting
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.database.DataAccessHelper
import app.myliberty.easy_records.cucumber.support.database.DataSourcePackage
import app.myliberty.easy_records.cucumber.support.database.SchemaScopedRunner
import app.myliberty.easy_records.cucumber.support.rest.JsonSubsetMatcher
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DatabaseSteps(
  private val dataAccessHelper: DataAccessHelper,
  private val injectContext: InjectContext,
  private val schemaScopedRunner: SchemaScopedRunner,
) {
  private val objectMapper: ObjectMapper = jacksonObjectMapper()
    .registerKotlinModule()
    .registerModule(JavaTimeModule())
    .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)

  @ParameterType(".*")
  fun dataSourcePackage(raw: String): DataSourcePackage = dataAccessHelper.get(raw)

  @ParameterType("should not|should")
  fun should(raw: String): Boolean = raw == "should"

  @ParameterType("\\S+")
  fun databaseId(raw: String): String = injectContext.inject(raw)

  // Optional as a whole: without the suffix both groups are null and the step only matches
  @ParameterType("(?:, remembering its \"([^\"]+)\" as \"([^\"]+)\")?")
  fun fieldToRemember(fieldName: String?, keyName: String?): FieldToRemember? =
    if (fieldName == null || keyName == null) null else FieldToRemember(fieldName, keyName)

  @Then("{dataSourcePackage} {should} exist in database with id {databaseId}")
  fun checkIfExists(pkg: DataSourcePackage, should: Boolean, id: String) = inSchema(pkg) {
    val entity = pkg.findById(id)
    if (should)
      assertNotNull(entity, "Expected ${pkg.displayName} with id $id to exist")
    else
      assertNull(entity, "Expected no ${pkg.displayName} with id $id")
  }

  @Then("{dataSourcePackage} {should} exist in database with id {databaseId} and options:")
  fun checkDatabase(pkg: DataSourcePackage, should: Boolean, id: String, detail: String) = inSchema(pkg) {
    val entity = pkg.findById(id) ?: error("${pkg.displayName} with id $id not found in database")
    val expected = readTree(injectContext.inject(detail))
    val actual = objectMapper.valueToTree<JsonNode>(entity)

    val subject = "${pkg.displayName} row with id $id"
    if (should) {
      JsonSubsetMatcher.assertJsonSubset(expected, actual, subject = subject)
    } else {
      JsonSubsetMatcher.assertNotJsonSubset(expected, actual, subject = subject)
    }
  }

  // Array records claim distinct rows, so a duplicate needs a second row; arrays are polled for async writes
  @Then("{dataSourcePackage} {should} match example{fieldToRemember}:")
  fun checkMatchExample(pkg: DataSourcePackage, should: Boolean, fieldToRemember: FieldToRemember?, detail: String) {
    val expected = readTree(detail)
    if (fieldToRemember != null) {
      rememberFieldOfSoleMatch(pkg, should, expected, fieldToRemember)
    } else if (expected.isArray) {
      assertTrue(should, "${pkg.displayName} array example takes only 'should'; use a single object for 'should not'")
      AsyncPosting.untilAsserted("${pkg.displayName} match example") {
        inSchema(pkg) {
          val actualRows = pkg.repository.findAll().map { objectMapper.valueToTree<JsonNode>(it) }
          assertNoUnmatchedRecords(pkg, expected, actualRows)
        }
      }
    } else {
      inSchema(pkg) {
        val matched = pkg.repository.findAll().any { entity ->
          JsonSubsetMatcher.isJsonSubset(expected, objectMapper.valueToTree(entity))
        }
        if (should) {
          assertTrue(matched, "No ${pkg.displayName} row in database matches:\n$expected")
        } else {
          assertTrue(!matched, "A ${pkg.displayName} row in database unexpectedly matches:\n$expected")
        }
      }
    }
  }

  // Polled: an async consumer may not have committed the row yet
  @Then("{dataSourcePackage} matching criteria is remembered as {string}")
  fun rememberMatchingReference(pkg: DataSourcePackage, keyName: String, criteria: String) =
    AsyncPosting.untilAsserted("${pkg.displayName} matching criteria remembered as $keyName") {
      inSchema(pkg) {
        val expected = readTree(criteria)
        val matches = pkg.repository.findAll().map { objectMapper.valueToTree<JsonNode>(it) }
          .filter { JsonSubsetMatcher.isJsonSubset(expected, it) }
        assertEquals(1, matches.size, "Expected exactly one ${pkg.displayName} matching:\n$expected")
        injectContext.rememberText(keyName, matches.single()["referenceNumber"].asText())
      }
    }

  @Then("{dataSourcePackage} table should have exactly {int} records in database")
  fun checkRecordCount(pkg: DataSourcePackage, expectedCount: Int) = inSchema(pkg) {
    assertEquals(expectedCount.toLong(), pkg.repository.count(), "${pkg.displayName} record count mismatch")
  }

  @Then("{dataSourcePackage} table should have no records in database")
  fun checkEmpty(pkg: DataSourcePackage) {
    checkRecordCount(pkg, 0)
  }

  @Then("{dataSourcePackage} table should contain exactly these records:")
  fun checkExactRecords(pkg: DataSourcePackage, detail: String) = inSchema(pkg) {
    val expected = readTree(detail)
    assertTrue(expected.isArray, "${pkg.displayName} exact list must be a JSON array")
    val actualRows = pkg.repository.findAll().map { objectMapper.valueToTree<JsonNode>(it) }
    assertEquals(expected.size(), actualRows.size, "${pkg.displayName} record count mismatch")
    assertNoUnmatchedRecords(pkg, expected, actualRows)
  }

  private fun assertNoUnmatchedRecords(pkg: DataSourcePackage, expected: JsonNode, actualRows: List<JsonNode>) {
    val rowClaimedBy = arrayOfNulls<Int>(actualRows.size)
    fun claimRow(expectedIndex: Int, visited: BooleanArray): Boolean {
      for (rowIndex in actualRows.indices) {
        val matches = !visited[rowIndex] &&
          JsonSubsetMatcher.isJsonSubset(expected[expectedIndex], actualRows[rowIndex])
        if (!matches) continue
        visited[rowIndex] = true
        val previousClaim = rowClaimedBy[rowIndex]
        if (previousClaim == null || claimRow(previousClaim, visited)) {
          rowClaimedBy[rowIndex] = expectedIndex
          return true
        }
      }
      return false
    }

    val unmatched = (0 until expected.size()).filterNot { claimRow(it, BooleanArray(actualRows.size)) }
    assertTrue(
      unmatched.isEmpty(),
      "No ${pkg.displayName} row matches expected record(s) at indexes $unmatched.\n" +
        "Expected:\n$expected\nActual rows:\n${actualRows.joinToString("\n")}",
    )
  }

  // Exactly one row may match, or the remembered value would depend on row order
  private fun rememberFieldOfSoleMatch(
    pkg: DataSourcePackage,
    should: Boolean,
    expected: JsonNode,
    fieldToRemember: FieldToRemember,
  ) {
    assertTrue(should, "${pkg.displayName} example takes only 'should' when it remembers a field")
    assertTrue(expected.isObject, "${pkg.displayName} example that remembers a field must be a single object")
    AsyncPosting.untilAsserted("${pkg.displayName} match example remembering ${fieldToRemember.fieldName}") {
      inSchema(pkg) {
        val matches = pkg.repository.findAll().map { objectMapper.valueToTree<JsonNode>(it) }
          .filter { actualRow -> JsonSubsetMatcher.isJsonSubset(expected, actualRow) }
        assertEquals(1, matches.size, "Expected exactly one ${pkg.displayName} row matching:\n$expected")
        val (fieldName, keyName) = fieldToRemember
        val storedFieldValue = matches.single()[fieldName]?.takeUnless { fieldValue -> fieldValue.isNull }
        assertNotNull(storedFieldValue, "${pkg.displayName} row matching $expected has no value in '$fieldName'")
        injectContext.rememberText(keyName, storedFieldValue.asText())
      }
    }
  }

  private fun inSchema(pkg: DataSourcePackage, assertions: () -> Unit) {
    schemaScopedRunner.run(pkg.entityClass, assertions)
  }

  private fun DataSourcePackage.findById(rawId: String): Any? {
    val typedId = coerceId(rawId, idClass)
    return repository.findById(typedId).orElse(null)
  }

  private fun coerceId(raw: String, idClass: Class<*>): Any = when (idClass) {
    UUID::class.java -> UUID.fromString(raw)
    Long::class.javaObjectType -> raw.toLong()
    Int::class.javaObjectType -> raw.toInt()
    String::class.java -> raw
    else -> objectMapper.convertValue(raw, idClass)
  }

  private fun readTree(detail: String): JsonNode =
    objectMapper.readTree(injectContext.inject(detail))
}

data class FieldToRemember(val fieldName: String, val keyName: String)
