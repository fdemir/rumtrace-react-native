package com.rumtrace.reactnative

import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReadableMap

/** Connects the methods in `src/NativeRumtrace.ts` to [RumtraceAgent]. */
class RumtraceModule(private val context: ReactApplicationContext) : NativeRumtraceSpec(context) {

  override fun getName() = NAME

  override fun startAgent(agentConfig: ReadableMap, instrConfig: ReadableMap, promise: Promise) {
    val token = agentConfig.string("clientToken")
    val endpoint = RumtraceConfig.endpoint(agentConfig.string("exportUrl"))

    if (token.isNullOrBlank() || endpoint == null) {
      promise.reject("RUMTRACE_INVALID_CONFIG", "clientToken and a valid exportUrl are required")
      return
    }

    RumtraceAgent.start(
        context,
        RumtraceConfig(
            endpoint = endpoint,
            token = token,
            environment = agentConfig.string("environment") ?: "development",
            sampleRate = agentConfig.number("sampleRate")?.coerceIn(0.0, 1.0) ?: 1.0,
            appStart = instrConfig.flag("enableAppMetricInstrumentation"),
            crashes =
                instrConfig.flag("enableCrashReporting") &&
                    (!BuildConfig.DEBUG || instrConfig.flag("enableCrashReportingInDebug", false)),
            exits = instrConfig.flag("enableExitInstrumentation"),
            hangs = instrConfig.flag("enableHangInstrumentation"),
            lifecycle = instrConfig.flag("enableLifecycleEvents"),
            sessionUsage = instrConfig.flag("enableSessionUsageInstrumentation"),
        ),
    )
    promise.resolve("Rumtrace Android module initialized successfully")
  }

  override fun startView(name: String, url: String?, promise: Promise) =
      promise.after { RumtraceAgent.startView(name, url) }

  override fun endCurrentView(promise: Promise) = promise.after { RumtraceAgent.endCurrentView() }

  override fun forceFlush(promise: Promise) = RumtraceAgent.flush { promise.resolve(null) }

  override fun setUser(user: ReadableMap, promise: Promise) =
      promise.after { RumtraceAgent.setUser(user.strings()) }

  override fun addGlobalAttribute(key: String, value: String, promise: Promise) =
      promise.after { RumtraceAgent.addGlobalAttributes(mapOf(key to value)) }

  override fun addGlobalAttributes(attrs: ReadableMap, promise: Promise) =
      promise.after { RumtraceAgent.addGlobalAttributes(attrs.strings()) }

  override fun removeGlobalAttribute(key: String, promise: Promise) =
      promise.after { RumtraceAgent.removeGlobalAttribute(key) }

  override fun setViewAttribute(key: String, value: String, promise: Promise) =
      promise.after { RumtraceAgent.setViewAttributes(mapOf(key to value)) }

  override fun setViewAttributes(attrs: ReadableMap, promise: Promise) =
      promise.after { RumtraceAgent.setViewAttributes(attrs.strings()) }

  override fun addViewEvent(name: String, attributes: ReadableMap?, promise: Promise) =
      promise.after { RumtraceAgent.addViewEvent(name, attributes.values()) }

  override fun addAction(payload: ReadableMap, promise: Promise) =
      promise.after {
        val attributes = if (payload.hasKey("attributes")) payload.getMap("attributes") else null
        RumtraceAgent.addAction(
            payload.string("actionName") ?: "custom",
            payload.string("actionType") ?: "custom",
            attributes.values(),
        )
      }

  override fun addError(message: String, source: String?, stack: String?, promise: Promise) =
      promise.after { RumtraceAgent.addError(message, source, stack) }

  override fun addTiming(name: String, duration: Double, promise: Promise) =
      promise.after { RumtraceAgent.addTiming(name, duration) }

  override fun addLog(message: String, level: String?, attributes: ReadableMap?, promise: Promise) =
      promise.after { RumtraceAgent.addLog(message, level ?: "info", attributes.values()) }

  override fun setSessionAttribute(key: String, valueMs: Double, promise: Promise) =
      promise.after { RumtraceAgent.setSessionAttribute(key, valueMs) }

  override fun endRootSessionNow(promise: Promise) =
      promise.after { RumtraceAgent.endRootSession() }

  override fun startNetworkSpan(method: String, url: String, promise: Promise) {
    val span = RumtraceAgent.startNetworkSpan(method, url)
    promise.resolve(
        Arguments.createMap().apply {
          putString("spanId", span?.spanId ?: "")
          putString("traceId", span?.traceId ?: "")
          // Empty when this session is not sampled. The JS layer then sends the request without the header.
          putString("traceparent", span?.let { "00-${it.traceId}-${it.spanId}-01" } ?: "")
        }
    )
  }

  override fun endNetworkSpan(spanId: String, info: ReadableMap, promise: Promise) =
      promise.after { RumtraceAgent.endNetworkSpan(spanId, info.networkResult()) }

  override fun reportNetworkRequest(requestInfo: ReadableMap, promise: Promise) =
      promise.after {
        RumtraceAgent.reportNetworkRequest(
            requestInfo.string("method") ?: "GET",
            requestInfo.string("url") ?: "",
            requestInfo.number("startTimeMs")?.toLong() ?: 0,
            requestInfo.number("endTimeMs")?.toLong() ?: 0,
            requestInfo.networkResult(),
        )
      }

  /** Only iOS has view controllers. */
  override fun startUIViewControllerView(name: String?, url: String?, promise: Promise) =
      promise.resolve(null)

  /** Only iOS has view controllers. */
  override fun endUIViewControllerView(promise: Promise) = promise.resolve(null)

  private inline fun Promise.after(action: () -> Unit) {
    action()
    resolve(null)
  }

  companion object {
    const val NAME = "Rumtrace"
  }
}

private fun ReadableMap.string(key: String) =
    if (hasKey(key) && !isNull(key)) toHashMap()[key]?.toString() else null

private fun ReadableMap.number(key: String) = toHashMap()[key] as? Double

private fun ReadableMap.flag(key: String, default: Boolean = true) =
    toHashMap()[key] as? Boolean ?: default

private fun ReadableMap?.values(): Map<String, Any?> = this?.toHashMap() ?: emptyMap()

private fun ReadableMap.strings(): Map<String, Any?> =
    toHashMap().filterValues { it != null }.mapValues { (_, value) -> attributeText(value) }

private fun ReadableMap.networkResult() =
    NetworkResult(
        statusCode = number("statusCode")?.toInt() ?: 0,
        requestLength = number("requestContentLength")?.toLong() ?: -1,
        responseLength = number("responseContentLength")?.toLong() ?: -1,
        error = string("error") ?: "",
    )
