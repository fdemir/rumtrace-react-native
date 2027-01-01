package com.rumtrace.reactnative

import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReadableMap
import com.rumtrace.sdk.RumtraceAndroidSdkAgent
import com.rumtrace.sdk.config.RumtraceAgentConfigBuilder
import com.rumtrace.sdk.config.RumtraceInstrumentationConfigBuilder
import com.rumtrace.sdk.instrumentation.RumtraceNetworkSpan
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** Connects the methods in `src/NativeRumtrace.ts` to the native Android SDK, as `RumtraceModule.swift` does on iOS. */
class RumtraceModule(private val context: ReactApplicationContext) : NativeRumtraceSpec(context) {
  /** Requests that wait for `endNetworkSpan`. */
  private val requests = ConcurrentHashMap<String, RumtraceNetworkSpan>()

  override fun getName() = NAME

  override fun startAgent(agentConfig: ReadableMap, instrConfig: ReadableMap, promise: Promise) {
    val token = agentConfig.string("clientToken")
    if (token.isNullOrBlank()) {
      promise.reject("RUMTRACE_INVALID_CONFIG", "clientToken is required")
      return
    }

    val agent = RumtraceAgentConfigBuilder().withClientToken(token)
    agentConfig.string("exportUrl")?.let(agent::withExportUrl)
    agentConfig.string("environment")?.let(agent::withEnvironment)
    agentConfig.number("sampleRate")?.let(agent::withSessionSampleRate)

    RumtraceAndroidSdkAgent.start(context, agent.build(), instrumentation(instrConfig).build())
    if (RumtraceAndroidSdkAgent.isStarted) promise.resolve("Rumtrace Android SDK initialized successfully")
    else promise.reject("RUMTRACE_NOT_STARTED", "The Rumtrace Android SDK could not start")
  }

  private fun instrumentation(config: ReadableMap) =
      RumtraceInstrumentationConfigBuilder().apply {
        config.flag("enableCrashReporting", ::withCrashReporting)
        config.flag("enableCrashReportingInDebug", ::withCrashReportingInDebugMode)
        config.flag("enableURLSessionInstrumentation", ::withURLSessionInstrumentation)
        config.flag("enableViewControllerInstrumentation", ::withViewControllerInstrumentation)
        config.flag("blockHostingControllerViews", ::withBlockHostingControllerViews)
        config.flag("enableAppMetricInstrumentation", ::withAppMetricInstrumentation)
        config.flag("enableSystemMetrics", ::withSystemMetrics)
        config.flag("enableLifecycleEvents", ::withLifecycleEvents)
        config.flag("enableHangInstrumentation", ::withHangInstrumentation)
        config.flag("enableLowPowerModeInstrumentation", ::withLowPowerModeInstrumentation)
        config.flag("enableTapInstrumentation", ::withTapInstrumentation)
        config.flag("enableExitInstrumentation", ::withExitInstrumentation)
        config.flag("enablePushNotificationInstrumentation", ::withPushNotificationInstrumentation)
        config.flag("enableWebViewInstrumentation", ::withWebViewInstrumentation)
        config.flag("enableSessionUsageInstrumentation", ::withSessionUsageInstrumentation)
        config.flag("ignoreExporterURLsByDefault", ::withIgnoreExporterURLsByDefault)
        config.number("sessionInactivityThresholdSeconds")?.let(::withSessionInactivityThresholdSeconds)
        config.list("viewControllerBlockListNames")?.let(::withViewControllerBlockListNames)
        config.list("urlSessionIgnoreSubstrings")?.let(::withURLSessionIgnoreSubstrings)
        config.list("urlSessionIgnoreRegexes")?.let(::withURLSessionIgnoreRegexes)
      }

  override fun startView(name: String, url: String?, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.startView(name, url) }

  override fun endCurrentView(promise: Promise) = promise.after { RumtraceAndroidSdkAgent.endCurrentView() }

  /** The SDK can wait for 2 seconds. On its own thread, the other native modules do not wait. */
  override fun forceFlush(promise: Promise) {
    thread(isDaemon = true, name = "rumtrace-flush") { promise.after { RumtraceAndroidSdkAgent.forceFlush() } }
  }

  override fun setUser(user: ReadableMap, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.setUser(user.strings()) }

  override fun addGlobalAttribute(key: String, value: String, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.addGlobalAttribute(key, value) }

  override fun addGlobalAttributes(attrs: ReadableMap, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.addGlobalAttributes(attrs.strings()) }

  override fun removeGlobalAttribute(key: String, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.removeGlobalAttribute(key) }

  override fun setViewAttribute(key: String, value: String, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.setViewAttribute(key, value) }

  override fun setViewAttributes(attrs: ReadableMap, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.setViewAttributes(attrs.strings()) }

  override fun addViewEvent(name: String, attributes: ReadableMap?, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.addViewEvent(name, attributes.values()) }

  override fun addAction(payload: ReadableMap, promise: Promise) =
      promise.after {
        RumtraceAndroidSdkAgent.addAction(
            payload.string("actionName") ?: "custom",
            payload.string("actionType") ?: "custom",
            (if (payload.hasKey("attributes")) payload.getMap("attributes") else null).values(),
        )
      }

  override fun addError(message: String, source: String?, stack: String?, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.addError(message, source, stack) }

  override fun addTiming(name: String, duration: Double, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.addTiming(name, duration) }

  override fun addLog(message: String, level: String?, attributes: ReadableMap?, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.addLog(message, level ?: "info", attributes.values()) }

  override fun setSessionAttribute(key: String, valueMs: Double, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.setSessionAttribute(key, valueMs) }

  override fun endRootSessionNow(promise: Promise) = promise.after { RumtraceAndroidSdkAgent.endRootSessionNow() }

  override fun startNetworkSpan(method: String, url: String, promise: Promise) {
    val span = RumtraceAndroidSdkAgent.startNetworkSpan(method, url, NETWORK_SCOPE)
    if (span != null) {
      // JavaScript can stop before it ends a request.
      if (requests.size >= MAX_REQUESTS) requests.clear()
      requests[span.spanId] = span
    }
    promise.resolve(
        Arguments.createMap().apply {
          putString("spanId", span?.spanId ?: "")
          putString("traceId", span?.traceId ?: "")
          // Empty if this session is not recorded. JavaScript then sends the request without the header.
          putString("traceparent", span?.traceparent ?: "")
        }
    )
  }

  override fun endNetworkSpan(spanId: String, info: ReadableMap, promise: Promise) =
      promise.after {
        requests
            .remove(spanId)
            ?.end(
                info.number("statusCode")?.toInt() ?: 0,
                info.string("error"),
                info.length("requestContentLength"),
                info.length("responseContentLength"),
            )
      }

  override fun reportNetworkRequest(requestInfo: ReadableMap, promise: Promise) =
      promise.after {
        RumtraceAndroidSdkAgent.reportNetworkRequest(
            method = requestInfo.string("method") ?: "GET",
            url = requestInfo.string("url") ?: "",
            startTimeMs = requestInfo.number("startTimeMs") ?: 0.0,
            endTimeMs = requestInfo.number("endTimeMs") ?: 0.0,
            statusCode = requestInfo.number("statusCode")?.toInt() ?: 0,
            error = requestInfo.string("error"),
            requestContentLength = requestInfo.length("requestContentLength"),
            responseContentLength = requestInfo.length("responseContentLength"),
            instrumentationName = NETWORK_SCOPE,
        )
      }

  override fun startUIViewControllerView(name: String?, url: String?, promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.startUIViewControllerView(name, url) }

  override fun endUIViewControllerView(promise: Promise) =
      promise.after { RumtraceAndroidSdkAgent.endUIViewControllerView() }

  private inline fun Promise.after(action: () -> Unit) {
    action()
    resolve(null)
  }

  companion object {
    const val NAME = "Rumtrace"
    private const val NETWORK_SCOPE = "RumtraceReactNativeNetwork"
    private const val MAX_REQUESTS = 200
  }
}

private fun ReadableMap.string(key: String) = if (hasKey(key) && !isNull(key)) toHashMap()[key]?.toString() else null

private fun ReadableMap.number(key: String) = (toHashMap()[key] as? Number)?.toDouble()

private fun ReadableMap.length(key: String) = number(key)?.toLong() ?: -1

private fun ReadableMap.flag(key: String, set: (Boolean) -> Unit) {
  (toHashMap()[key] as? Boolean)?.let(set)
}

private fun ReadableMap.list(key: String) = (toHashMap()[key] as? List<*>)?.filterIsInstance<String>()

private fun ReadableMap?.values(): Map<String, Any?> = this?.toHashMap() ?: emptyMap()

/** JavaScript sends whole numbers as 5.0. */
private fun ReadableMap.strings(): Map<String, String> = buildMap {
  for ((key, value) in toHashMap()) {
    if (value is Double && value % 1.0 == 0.0 && Math.abs(value) < 1e15) put(key, value.toLong().toString())
    else if (value != null) put(key, value.toString())
  }
}
