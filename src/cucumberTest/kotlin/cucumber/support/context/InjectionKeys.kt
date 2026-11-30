package app.myliberty.easy_records.cucumber.support.context

sealed interface ContextKey {
  val key: String
}

enum class PersistentKey(override val key: String) : ContextKey {
  ORGANIZATION("organization"),
  LOCATION("location")
}

sealed interface TransientKey : ContextKey
