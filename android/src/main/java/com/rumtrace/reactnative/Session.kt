package com.rumtrace.reactnative

import org.json.JSONObject

/** One run of the app, or a part of it after 30 minutes without activity. */
internal class Session(
    val id: String,
    val pid: Int,
    /** Decided once, so a session is either complete or absent. */
    val sampled: Boolean,
    val resource: Map<String, Any?>,
    var startMs: Double,
) {
  var lastMs = startMs
  var foregroundSince: Double? = startMs
  var activeMs = 0.0
  val attributes = LinkedHashMap<String, Any?>()

  fun pause(nowMs: Double) {
    foregroundSince?.let { activeMs += maxOf(0.0, nowMs - it) }
    foregroundSince = null
  }

  fun restart(nowMs: Double) {
    startMs = nowMs
    activeMs = 0.0
    foregroundSince = foregroundSince?.let { nowMs }
    attributes.clear()
  }

  fun toRecord(nowMs: Double) = record(toJson(nowMs))

  fun toJson(nowMs: Double): JSONObject =
      JSONObject()
          .put("id", id)
          .put("pid", pid)
          .put("sampled", sampled)
          .put("start", startMs)
          .put("last", lastMs)
          .put("active", activeMs + (foregroundSince?.let { maxOf(0.0, nowMs - it) } ?: 0.0))
          .put("attributes", JSONObject(attributes as Map<*, *>))
          .put("resource", JSONObject(resource))

  companion object {
    /** Also used for a session that a previous run of the app left behind. */
    fun record(saved: JSONObject): Record {
      val id = saved.getString("id")
      val attributes =
          saved.getJSONObject("attributes").toMap() +
              mapOf(
                  "session.id" to id,
                  "session.active_duration_ms" to saved.getDouble("active").toLong(),
                  "type" to "mobile",
              )
      return Record(
          Signal.TRACES,
          "RUM",
          saved.getJSONObject("resource").toMap(),
          Otlp.span(
              Span("mobile-session", saved.getDouble("start")),
              saved.getDouble("last"),
              attributes,
          ),
      )
    }
  }
}

internal fun JSONObject.toMap(): Map<String, Any?> =
    keys().asSequence().associateWith { key -> get(key).takeIf { it != JSONObject.NULL } }
