package app.myliberty.easy_records.cucumber.steps.locations.retail.sale_session

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import io.cucumber.java.en.Then
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.rest.JsonSubsetMatcher
import app.myliberty.easy_records.cucumber.support.rest.SubsetOptions
import app.myliberty.easy_records.locations.business.retail.sale_session.SaleSessionRedisStore
import org.springframework.data.redis.core.StringRedisTemplate

class SaleSessionRedisSteps(
  private val redisTemplate: StringRedisTemplate,
  private val injectContext: InjectContext,
) {
  private val objectMapper: ObjectMapper = jacksonObjectMapper()
    .registerKotlinModule()
    .registerModule(JavaTimeModule())
    .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)

  @Then("the Redis sale session {databaseId} holds:")
  fun redisSaleSessionHolds(sessionId: String, detail: String) {
    val expected = objectMapper.readTree(injectContext.inject(detail))
    JsonSubsetMatcher.assertJsonSubset(expected, storedSession(sessionId), subject = "Redis sale session $sessionId")
  }

  @Then("the Redis sale session {databaseId} holds exactly:")
  fun redisSaleSessionHoldsExactly(sessionId: String, detail: String) {
    val expected = objectMapper.readTree(injectContext.inject(detail))
    JsonSubsetMatcher.assertJsonSubset(
      expected,
      storedSession(sessionId),
      options = SubsetOptions(exactLists = true),
      subject = "Redis sale session $sessionId",
    )
  }

  @Then("the Redis sale session {databaseId} is not stored")
  fun redisSaleSessionIsNotStored(sessionId: String) {
    val storedJson = redisTemplate.opsForValue().get("${SaleSessionRedisStore.SESSION_PREFIX}$sessionId")
    check(storedJson == null) { "Sale session $sessionId is still in Redis" }
  }

  private fun storedSession(sessionId: String): JsonNode {
    val storedJson = checkNotNull(redisTemplate.opsForValue().get("${SaleSessionRedisStore.SESSION_PREFIX}$sessionId")) {
      "No sale session $sessionId in Redis"
    }
    return objectMapper.readTree(storedJson)
  }
}
