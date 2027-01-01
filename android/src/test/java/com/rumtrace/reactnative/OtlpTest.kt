package com.rumtrace.reactnative

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtlpTest {
  @Test
  fun `a request groups records by session and scope`() {
    val one = mapOf("session.id" to "1")
    val two = mapOf("session.id" to "2")
    val span = { Otlp.span(Span("view.home", 1000.0), 1500.0, mapOf("type" to "mobile")) }
    val body =
        Otlp.request(
            Signal.TRACES,
            listOf(
                Record(Signal.TRACES, "RUM", one, span()),
                Record(Signal.TRACES, "Network", one, span()),
                Record(Signal.TRACES, "RUM", two, span()),
            ),
        )

    val resources = body.getJSONArray("resourceSpans")
    assertEquals(2, resources.length())
    assertEquals(2, resources.getJSONObject(0).getJSONArray("scopeSpans").length())
  }

  @Test
  fun `times are nanoseconds in text`() {
    val span = Otlp.span(Span("x", 1_798_786_703_123.0), 1_798_786_703_124.5, emptyMap())

    assertEquals("1798786703123000000", span.getString("startTimeUnixNano"))
    assertEquals("1798786703124500000", span.getString("endTimeUnixNano"))
    assertEquals(32, span.getString("traceId").length)
    assertEquals(16, span.getString("spanId").length)
  }

  @Test
  fun `a clock that goes back does not give a negative duration`() {
    val span = Otlp.span(Span("x", 2000.0), 1000.0, emptyMap())

    assertEquals(span.getString("startTimeUnixNano"), span.getString("endTimeUnixNano"))
  }

  @Test
  fun `attributes keep their type and skip empty values`() {
    val out = Otlp.attributes(mapOf("a" to 5.0, "b" to 1.5, "c" to true, "d" to null, "e" to Double.NaN, "f" to "x"))

    assertEquals(4, out.length())
    assertEquals("5", out.getJSONObject(0).getJSONObject("value").getString("intValue"))
    assertEquals(1.5, out.getJSONObject(1).getJSONObject("value").getDouble("doubleValue"), 0.0)
  }

  @Test
  fun `an unknown log level becomes info`() {
    val log = Otlp.log("hello", "verbose", 1.0, emptyMap())

    assertEquals("INFO", log.getString("severityText"))
    assertEquals(9, log.getInt("severityNumber"))
    assertEquals(21, Otlp.log("x", "fatal", 1.0, emptyMap()).getInt("severityNumber"))
  }

  @Test
  fun `a request address has no query, fragment or password`() {
    val address = RequestAddress("https://me:pass@api.example.com:8443/v1/me?token=abc#part")

    assertEquals("https://api.example.com:8443/v1/me", address.url)
    assertEquals("GET /v1/me", address.spanName("GET"))
    assertFalse(RequestAddress("https://a.b/c d?token=abc").url.contains("abc"))
  }

  @Test
  fun `the error type comes from the stack`() {
    assertEquals("TypeError", Errors.type("x is undefined", "TypeError: x is undefined\n    at a"))
    assertEquals("Error", Errors.type("It failed", null))
  }

  @Test
  fun `a changing number does not make a new issue`() {
    val first = Errors.fingerprint("Error", "List 12 failed", null)

    assertEquals(first, Errors.fingerprint("Error", "List 98 failed", null))
    assertNotEquals(first, Errors.fingerprint("Error", "Sign-in failed", null))
  }

  @Test
  fun `the export address keeps only the host`() {
    assertEquals("https://traces.rumtrace.com", RumtraceConfig.endpoint(null))
    assertEquals("https://example.com:4318", RumtraceConfig.endpoint("https://example.com:4318/v1/x"))
    assertNull(RumtraceConfig.endpoint("not an address"))
  }

  @Test
  fun `a session survives being saved`() {
    val session = Session("s1", 42, true, mapOf("session.id" to "s1", "country.code" to null), 1000.0)
    session.attributes["time.to.list"] = 250.0
    session.lastMs = 9000.0
    session.pause(6000.0)

    val record = Session.record(org.json.JSONObject(session.toJson(9000.0).toString()))

    assertEquals("s1", record.resource["session.id"])
    assertTrue(record.json.toString().contains("\"5000\""))
    assertEquals("9000000000", record.json.getString("endTimeUnixNano"))
  }

  @Test
  fun `a report of a hang keeps only the main thread`() {
    val report =
        "Subject: Input dispatching timed out\n\n" +
            "\"Signal Catcher\" daemon prio=10\n  at a.b\n\n" +
            "\"main\" prio=5 tid=1 Sleeping\n  at java.lang.Thread.sleep(Native method)\n\n" +
            "\"other\" prio=5\n  at c.d\n"

    assertEquals(
        "\"main\" prio=5 tid=1 Sleeping\n  at java.lang.Thread.sleep(Native method)",
        Anr.mainThread(report),
    )
    assertEquals("Subject: no stack", Anr.mainThread("Subject: no stack\n"))
  }
}
