package com.rumtrace.reactnative

import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import org.json.JSONArray
import org.json.JSONObject

/** Builds OTLP/JSON. Nothing here uses Android, so plain unit tests cover it. */
internal object Otlp {
  const val STATUS_ERROR = 2
  const val KIND_INTERNAL = 1
  const val KIND_CLIENT = 3

  private val random = SecureRandom()
  private val severities =
      mapOf("trace" to 1, "debug" to 5, "info" to 9, "warn" to 13, "error" to 17, "fatal" to 21)

  fun id(bytes: Int): String = ByteArray(bytes).also(random::nextBytes).toHex()

  fun span(
      span: Span,
      endMs: Double,
      attributes: Map<String, Any?>,
      error: String? = null,
  ): JSONObject =
      JSONObject().apply {
        put("traceId", span.traceId)
        put("spanId", span.spanId)
        put("name", span.name)
        put("kind", span.kind)
        put("startTimeUnixNano", nanos(span.startMs))
        put("endTimeUnixNano", nanos(maxOf(endMs, span.startMs)))
        put("attributes", attributes(attributes))
        if (span.events.isNotEmpty()) {
          put(
              "events",
              JSONArray().apply {
                for (event in span.events) {
                  put(
                      JSONObject()
                          .put("name", event.name)
                          .put("timeUnixNano", nanos(event.timeMs))
                          .put("attributes", attributes(event.attributes))
                  )
                }
              },
          )
        }
        span.link?.let {
          put(
              "links",
              JSONArray().put(JSONObject().put("traceId", it.traceId).put("spanId", it.spanId)),
          )
        }
        if (error != null) {
          put("status", JSONObject().put("code", STATUS_ERROR).put("message", error))
        }
      }

  fun log(
      message: String,
      level: String,
      timeMs: Double,
      attributes: Map<String, Any?>,
      view: Span? = null,
  ): JSONObject {
    val known = if (severities.containsKey(level.lowercase())) level.lowercase() else "info"
    return JSONObject().apply {
      put("timeUnixNano", nanos(timeMs))
      put("severityText", known.uppercase())
      put("severityNumber", severities.getValue(known))
      put("body", JSONObject().put("stringValue", message))
      put("attributes", attributes(attributes))
      if (view != null) {
        put("traceId", view.traceId)
        put("spanId", view.spanId)
      }
    }
  }

  /** One request for each signal. Records from different sessions get their own resource. */
  fun request(signal: Signal, records: List<Record>): JSONObject {
    val resources = JSONArray()
    for ((resource, ofResource) in records.groupBy { it.resource }) {
      val scopes = JSONArray()
      for ((scope, ofScope) in ofResource.groupBy { it.scope }) {
        scopes.put(
            JSONObject()
                .put(
                    "scope",
                    JSONObject().put("name", scope).put("version", BuildConfig.SDK_VERSION),
                )
                .put(signal.records, JSONArray(ofScope.map { it.json }))
        )
      }
      resources.put(
          JSONObject()
              .put("resource", JSONObject().put("attributes", attributes(resource)))
              .put(signal.scopes, scopes)
      )
    }
    return JSONObject().put(signal.resources, resources)
  }

  fun attributes(values: Map<String, Any?>): JSONArray {
    val out = JSONArray()
    for ((key, value) in values) {
      val encoded =
          when (value) {
            null -> continue
            is Boolean -> JSONObject().put("boolValue", value)
            is Int,
            is Long -> JSONObject().put("intValue", value.toString())
            // JavaScript has only one number type, and JSON has no NaN or infinity.
            is Double ->
                when {
                  value.isNaN() || value.isInfinite() -> continue
                  value % 1.0 == 0.0 && Math.abs(value) < 1e15 ->
                      JSONObject().put("intValue", value.toLong().toString())
                  else -> JSONObject().put("doubleValue", value)
                }
            else -> JSONObject().put("stringValue", value.toString())
          }
      out.put(JSONObject().put("key", key).put("value", encoded))
    }
    return out
  }

  private fun nanos(ms: Double) = (ms * 1000).toLong().toString() + "000"
}

internal enum class Signal(
    val path: String,
    val resources: String,
    val scopes: String,
    val records: String,
) {
  TRACES("/v1/traces", "resourceSpans", "scopeSpans", "spans"),
  LOGS("/v1/logs", "resourceLogs", "scopeLogs", "logRecords"),
}

internal class Record(
    val signal: Signal,
    val scope: String,
    val resource: Map<String, Any?>,
    val json: JSONObject,
)

internal class SpanEvent(
    val name: String,
    val timeMs: Double,
    val attributes: Map<String, Any?>,
)

internal class Span(
    val name: String,
    val startMs: Double,
    val kind: Int = Otlp.KIND_INTERNAL,
    val link: Span? = null,
    val traceId: String = Otlp.id(16),
    val spanId: String = Otlp.id(8),
) {
  val attributes = LinkedHashMap<String, Any?>()
  val events = ArrayList<SpanEvent>()
}

internal class NetworkResult(
    val statusCode: Int,
    val requestLength: Long,
    val responseLength: Long,
    val error: String,
)

internal fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

/** JavaScript sends whole numbers as 5.0. */
internal fun attributeText(value: Any?): String =
    if (value is Double && value % 1.0 == 0.0 && Math.abs(value) < 1e15) value.toLong().toString()
    else value.toString()

/** The parts of a request address that may be recorded: no query, fragment or credentials. */
internal class RequestAddress(raw: String) {
  private val uri =
      try {
        URI(raw.substringBefore('#').substringBefore('?'))
      } catch (_: java.net.URISyntaxException) {
        null
      }

  val host: String = uri?.host ?: ""
  val scheme: String = uri?.scheme ?: "https"
  private val path: String = uri?.rawPath ?: ""
  private val port = uri?.port?.takeIf { it > 0 }?.let { ":$it" } ?: ""
  val url: String = if (host.isEmpty()) path else "$scheme://$host$port$path"

  fun spanName(method: String) =
      when {
        path.isNotEmpty() && path != "/" -> "$method $path"
        host.isNotEmpty() -> "$method $host"
        else -> "HTTP $method"
      }
}

internal object Errors {
  private val typeAtStart = Regex("^([A-Za-z_$][\\w$.]*(?:Error|Exception))\\b")
  private val digits = Regex("\\d+")

  fun type(message: String, stack: String?): String =
      typeAtStart.find(stack.orEmpty())?.groupValues?.get(1)
          ?: typeAtStart.find(message)?.groupValues?.get(1)
          ?: "Error"

  /** The same error gets the same value, also when its message contains a changing number. */
  fun fingerprint(type: String, message: String, stack: String?): String {
    val frame = stack.orEmpty().lineSequence().map { it.trim() }.firstOrNull { it.startsWith("at ") }
    val text = digits.replace("$type|$message|${frame.orEmpty()}", "0")
    return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).toHex().take(16)
  }
}
