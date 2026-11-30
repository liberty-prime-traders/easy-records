package app.myliberty.easy_records.cucumber.steps.rest

import app.myliberty.easy_records.cucumber.support.ApiClient
import app.myliberty.easy_records.cucumber.support.context.InjectContext
import app.myliberty.easy_records.cucumber.support.context.ResponseContext
import io.cucumber.java.en.When
import io.restassured.response.Response
import org.springframework.http.HttpMethod
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals

class SimultaneousRequestSteps(
  private val apiClient: ApiClient,
  private val injectContext: InjectContext,
  private val responseContext: ResponseContext
) {

  // Both requests wait at a gate and leave together. The refused one becomes the last response, so the ordinary
  // status and message steps read it, and the call fails unless exactly one request was accepted.
  @When("I {httpMethod} to {path} twice at the same time with payload:")
  fun sendTwiceAtTheSameTime(method: HttpMethod, path: String, payload: String) {
    val resolvedPath = injectContext.inject(path)
    val resolvedPayload = injectContext.inject(payload)
    val gate = CountDownLatch(1)
    val executor = Executors.newFixedThreadPool(2)
    try {
      val pendingResponses = List(2) {
        executor.submit<Response> {
          gate.await()
          apiClient.exchange(method, resolvedPath, body = resolvedPayload)
        }
      }
      gate.countDown()
      val responses = pendingResponses.map { it.get(60, TimeUnit.SECONDS) }
      val statuses = responses.map { it.statusCode }
      assertEquals(1, statuses.count { it in 200..299 }, "accepted requests among the simultaneous statuses $statuses")
      responseContext.lastResponse = responses.single { it.statusCode !in 200..299 }
    } finally {
      executor.shutdownNow()
    }
  }
}
