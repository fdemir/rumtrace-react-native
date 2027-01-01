package com.rumtrace.reactnative

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.IOException
import org.json.JSONObject

/** Reports how the previous run of the app ended. A crash can only be sent at the next start. */
internal class RumtraceHistory(
    private val context: Context,
    private val config: RumtraceConfig,
    private val store: RumtraceStore,
    private val current: JSONObject,
) {
  fun collect(previous: JSONObject?): List<Record> {
    val records = ArrayList<Record>()

    store.takeCrash()?.let { crash -> if (config.crashes) records += listOfNotNull(javaCrash(crash)) }
    if (Build.VERSION.SDK_INT >= 30) records += exits(previous)
    if (previous != null && previous.getBoolean("sampled") && config.sessionUsage) {
      records += Session.record(previous)
    }
    return records
  }

  private fun javaCrash(crash: JSONObject): Record? {
    // A crash before JavaScript started has no session, so it goes to this one.
    val resource = crash.optJSONObject("resource") ?: sampledResource(current) ?: return null
    return fatal(
        resource,
        crash.getDouble("time"),
        crash.getString("type"),
        crash.getString("message"),
        crash.getString("stack"),
        mapOf("thread.name" to crash.getString("thread"), "crash.kind" to "java"),
    )
  }

  /** Android itself keeps native crashes and times when the app did not respond. No code has to run in the crash. */
  @RequiresApi(30)
  private fun exits(previous: JSONObject?): List<Record> {
    val manager = context.getSystemService(ActivityManager::class.java)
    val last = store.lastExitMs
    val infos =
        manager
            .getHistoricalProcessExitReasons(context.packageName, 0, 10)
            .filter { it.processName == context.packageName }
    store.lastExitMs = infos.maxOfOrNull { it.timestamp } ?: last ?: 0

    // Without this, the first start after an update would report closings from before this module existed.
    if (last == null) return emptyList()

    return infos
        .filter { it.timestamp > last }
        .sortedBy { it.timestamp }
        .flatMap { info ->
          val owner = previous?.takeIf { it.optInt("pid") == info.pid } ?: current
          sampledResource(owner)?.let { records(info, owner, it) } ?: emptyList()
        }
  }

  @RequiresApi(30)
  private fun records(
      info: ApplicationExitInfo,
      owner: JSONObject,
      resource: JSONObject,
  ): List<Record> {
    val time = info.timestamp.toDouble()
    val records = ArrayList<Record>()

    // No code ran in these crashes, so the saved session still has an earlier end.
    if (
        owner.getDouble("last") < time &&
            info.reason in
                setOf(ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR)
    ) {
      owner.put("last", time)
    }
    if (info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE && config.crashes) {
      val crash = if (Build.VERSION.SDK_INT >= 31) trace(info)?.let(Tombstone::read) else null
      records +=
          fatal(
              resource,
              time,
              crash?.signal ?: "NativeCrash",
              crash?.message ?: info.description ?: "Native crash",
              crash?.stack ?: "",
              mapOf("thread.name" to crash?.thread, "crash.kind" to "native"),
          )
    }
    if (info.reason == ApplicationExitInfo.REASON_ANR && config.hangs) {
      records +=
          fatal(
              resource,
              time,
              "ANR",
              "The app did not respond",
              trace(info)?.let { Anr.mainThread(String(it)) } ?: "",
              mapOf("crash.kind" to "anr", "anr.description" to info.description),
          )
    }
    if (config.exits) {
      records +=
          Record(
              Signal.TRACES,
              "ExitInstrumentation",
              resource.toMap(),
              Otlp.span(
                  Span("app.exit", time),
                  time,
                  mapOf("app.exit.reason" to reason(info.reason), "type" to "mobile"),
              ),
          )
    }
    return records
  }

  private fun fatal(
      resource: JSONObject,
      timeMs: Double,
      type: String,
      message: String,
      stack: String,
      extra: Map<String, Any?>,
  ) =
      Record(
          Signal.LOGS,
          "CrashReporting",
          resource.toMap(),
          Otlp.log(
              message,
              "fatal",
              timeMs,
              extra +
                  mapOf(
                      "exception.type" to type,
                      "exception.message" to message,
                      "exception.stacktrace" to stack.take(Crash.MAX_STACK),
                  ),
          ),
      )

  private fun sampledResource(session: JSONObject?) =
      session?.takeIf { it.getBoolean("sampled") }?.getJSONObject("resource")

  @RequiresApi(30)
  private fun trace(info: ApplicationExitInfo): ByteArray? =
      try {
        info.traceInputStream?.use { it.readBytes() }
      } catch (_: IOException) {
        null
      }


  @RequiresApi(30)
  private fun reason(value: Int) =
      when (value) {
        ApplicationExitInfo.REASON_EXIT_SELF -> "exit_self"
        ApplicationExitInfo.REASON_SIGNALED -> "signaled"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low_memory"
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native_crash"
        ApplicationExitInfo.REASON_ANR -> "anr"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "initialization_failure"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "permission_change"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "excessive_resource_usage"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "user_requested"
        ApplicationExitInfo.REASON_USER_STOPPED -> "user_stopped"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "dependency_died"
        else -> "other"
      }
}

internal object Anr {
  /**
   * The report describes every thread. The main thread is the one that did not respond. Android cannot always write its
   * stack, and then the start of the report still tells why.
   */
  fun mainThread(report: String): String {
    val start = report.indexOf("\"main\" ")
    if (start < 0) return report.trim().take(2_000)
    return report.substring(start).substringBefore("\n\n")
  }
}

internal object Crash {
  const val MAX_STACK = 16_000

  fun of(thread: Thread, error: Throwable, resource: Map<String, Any?>?): JSONObject {
    // React Native puts the JavaScript stack in the message. Without this, every crash would be its own issue.
    val message = error.message.orEmpty()
    val text = message.substringBefore(", stack:")
    val script = message.substringAfter(", stack:", "").trim()
    val stack = error.stackTraceToString().replace(message, text)

    return JSONObject()
        .put("time", System.currentTimeMillis().toDouble())
        .put("type", error.javaClass.name)
        .put("message", text.take(1_000))
        .put("stack", (if (script.isEmpty()) stack else "$script\n\n$stack").take(MAX_STACK))
        .put("thread", thread.name)
        .putOpt("resource", resource?.let { JSONObject(it) })
  }
}
