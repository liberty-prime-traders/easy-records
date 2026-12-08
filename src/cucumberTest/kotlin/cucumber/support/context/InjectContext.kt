package app.myliberty.easy_records.cucumber.support.context

import app.myliberty.easy_records.cucumber.support.CucumberWorker
import app.myliberty.easy_records.cucumber.support.TestDates
import app.myliberty.easy_records.util.enums.SystemContact
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class InjectContext {

  private val multiStore = mutableMapOf<String, MutableList<String>>()
  private val persistentStore = mutableMapOf<String, MutableList<String>>()
  private val scenarioVariables = mutableMapOf<String, MutableList<String>>()

  fun store(key: ContextKey, value: UUID) {
    storeText(key, value.toString())
  }

  fun storeText(key: ContextKey, value: String) {
    multiStore.getOrPut(key.key) { mutableListOf() }.add(value)
  }

  fun persist(key: PersistentKey, value: UUID) {
    persistentStore.getOrPut(key.key) { mutableListOf() }.add(value.toString())
  }

  /** Undoes switches made during a scenario: the first persisted value of each key is what the worker started with. */
  fun resetPersistentToInitial() {
    persistentStore.values.forEach { values -> if (values.size > 1) values.subList(1, values.size).clear() }
  }

  fun find(key: ContextKey, index: Int? = null): UUID? = findString(key, index)?.let { UUID.fromString(it) }

  fun get(key: ContextKey, index: Int? = null): UUID =
    checkNotNull(find(key, index)) { "No value found in context for key '${key.key}'" }

  fun getText(key: ContextKey, index: Int? = null): String =
    checkNotNull(findString(key, index)) { "No value found in context for key '${key.key}'" }

  fun storeNamed(kind: TransientKey, name: String, value: UUID) {
    storeNamedText(kind, name, value.toString())
  }

  fun storeNamedText(kind: TransientKey, name: String, value: String) {
    multiStore.getOrPut(namedKey(kind, name)) { mutableListOf() }.add(value)
  }

  fun getNamed(kind: TransientKey, name: String): UUID = UUID.fromString(getNamedText(kind, name))

  fun getNamedText(kind: TransientKey, name: String): String =
    checkNotNull(multiStore[namedKey(kind, name)]?.lastOrNull()) {
      "No ${kind.key} named \"$name\" was created by a fixture in this scenario"
    }

  fun findString(key: ContextKey, index: Int? = null): String? {
    val store = when (key) {
      is PersistentKey -> persistentStore
      is TransientKey -> multiStore
    }
    return pickValue(store[key.key], index)
  }

  private fun pickValue(storedValues: List<String>?, index: Int?): String? {
    if (storedValues == null) return null
    if (index == null) return storedValues.lastOrNull()
    return storedValues.getOrNull(index)
  }

  fun injectId(text: String): UUID = UUID.fromString(inject(text))

  fun inject(text: String): String =
    PLACEHOLDER_PATTERN.replace(text) { match ->
      val token = match.groupValues[1]
      resolvePlaceholder(token) ?: error("Nothing was stored for placeholder '${match.value}' in this scenario")
    }

  private fun resolvePlaceholder(token: String): String? {
    if (token == LOCATION_NAME) return testLocationName()
    if (token == LOCATION_NAME_LOWER_CASE) return testLocationName().lowercase()
    if (token == LOCATION_NAME_WITHOUT_SPACES) return testLocationName().replace(" ", "")
    if (token == WALK_IN_CUSTOMER_ID) return SystemContact.WALK_IN.id.toString()
    if (token == TODAY) return TestDates.today().toString()
    if (token == YESTERDAY) return TestDates.today().minusDays(1).toString()
    if (token == TOMORROW) return TestDates.today().plusDays(1).toString()
    if (token == NOW) return TestDates.now().toString()
    if (token == DAY_AGO) return TestDates.now().minusDays(1).toString()
    if (token == HALF_DAY_AGO) return TestDates.now().minusHours(12).toString()
    if (token == TWO_DAYS_AGO) return TestDates.now().minusDays(2).toString()
    if (token == DAY_AHEAD) return TestDates.now().plusDays(1).toString()
    if (token == OFFSET_DATE_TIME) return OFFSET_DATE_TIME_PATTERN
    if (token.contains(':')) {
      val kindToken = token.substringBefore(':')
      val kind = KEY_LOOKUP[kindToken] as? TransientKey ?: error("Unknown named fixture kind '$kindToken'")
      return getNamedText(kind, token.substringAfter(':'))
    }
    val parts = token.split("->")
    val keyName = parts[0]
    val index = parts.getOrNull(1)?.toIntOrNull()
    val declaredKey = KEY_LOOKUP[keyName] ?: return pickValue(scenarioVariables[keyName], index)
    return findString(declaredKey, index)
  }

  private fun testLocationName(): String = CucumberWorker.displayName(TEST_LOCATION_NAME)

  fun rememberText(keyName: String, value: String) {
    when (val declaredKey = KEY_LOOKUP[keyName]) {
      is TransientKey -> storeText(declaredKey, value)
      is PersistentKey -> error("'$keyName' is a persistent key and cannot be remembered from a scenario")
      null -> scenarioVariables.getOrPut(keyName) { mutableListOf() }.add(value)
    }
  }

  fun clear() {
    multiStore.clear()
    scenarioVariables.clear()
  }

  private fun namedKey(kind: TransientKey, name: String): String = "${kind.key}:$name"

  companion object {
    private const val LOCATION_NAME = "locationName"
    private const val LOCATION_NAME_LOWER_CASE = "locationNameLowerCase"
    private const val LOCATION_NAME_WITHOUT_SPACES = "locationNameWithoutSpaces"
    private const val TEST_LOCATION_NAME = "Test Location"
    private const val WALK_IN_CUSTOMER_ID = "walkInCustomerId"
    private const val TODAY = "today"
    private const val YESTERDAY = "yesterday"
    private const val TOMORROW = "tomorrow"
    private const val NOW = "now"
    private const val DAY_AGO = "dayAgo"
    private const val HALF_DAY_AGO = "halfDayAgo"
    private const val TWO_DAYS_AGO = "twoDaysAgo"
    private const val DAY_AHEAD = "dayAhead"
    private const val OFFSET_DATE_TIME = "offsetDateTime"

    // A matcher regex, not a value: it only means something where JSON expectations are matched. Character classes
    // in place of \d keep it valid inside a JSON string without escaping.
    private const val OFFSET_DATE_TIME_PATTERN =
      "^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}([.][0-9]+)?(Z|[+-][0-9]{2}:[0-9]{2})$"
    private val PLACEHOLDER_PATTERN = Regex("\\{\\{([^{}]+)}}")
    private val KEY_LOOKUP: Map<String, ContextKey> = buildKeyLookupRejectingDuplicateKeyStrings()

    private fun buildKeyLookupRejectingDuplicateKeyStrings(): Map<String, ContextKey> {
      val transientKeys = TransientKey::class.sealedSubclasses.flatMap { transientKeyClass ->
        val enumConstants = transientKeyClass.java.enumConstants
        checkNotNull(enumConstants) { "${transientKeyClass.simpleName} must be an enum" }.toList()
      }
      val allKeys: List<ContextKey> = PersistentKey.entries + transientKeys
      val duplicateKeyStrings = allKeys.groupBy { it.key }.filterValues { it.size > 1 }.keys
      check(duplicateKeyStrings.isEmpty()) { "Context key strings declared more than once: $duplicateKeyStrings" }
      return allKeys.associateBy { it.key }
    }
  }
}
