package com.rumtrace.reactnative

import android.content.Context
import android.os.Process
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.json.JSONObject

/**
 * Keeps the session, the current view and the records that are not sent yet. The names and attributes follow
 * https://docs.rumtrace.com/data-model/ and the spans that the iOS SDK sends.
 *
 * State changes hold the lock of this object. Files and requests use one background thread.
 */
internal object RumtraceAgent {
  private const val SCOPE = "RUM"
  private const val LIFECYCLE_SCOPE = "ApplicationLifecycle"
  private const val NETWORK_SCOPE = "RumtraceReactNativeNetwork"
  private const val SESSION_TIMEOUT_MS = 30 * 60 * 1000.0
  private const val FLUSH_DELAY_MS = 10_000L
  private const val FLUSH_SIZE = 100
  private const val MAX_WAITING = 1_000
  private const val MAX_OPEN_REQUESTS = 200

  private val io =
      Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "rumtrace").apply { isDaemon = true }
      }

  private var config: RumtraceConfig? = null
  private lateinit var device: RumtraceDevice
  private lateinit var store: RumtraceStore
  private lateinit var session: Session

  private var view: Span? = null
  private var user = emptyMap<String, Any?>()
  private val globals = LinkedHashMap<String, Any?>()
  private val waiting = ArrayList<Record>()
  private var nextFlush: ScheduledFuture<*>? = null
  private val requests = HashMap<String, Pair<Span, String>>()

  fun start(context: Context, config: RumtraceConfig) {
    synchronized(this) {
      // A reload of the JavaScript calls this again.
      if (this.config != null) return
      store = RumtraceStore(context.noBackupFilesDir)
      device = RumtraceDevice(context, config.environment, store.installId())
      session = newSession(config)
      this.config = config
    }

    io.execute {
      val previous = store.readSession()
      store.writeSession(snapshot())
      val history = RumtraceHistory(context, config, store, snapshot())
      addAll(history.collect(previous))
      flushNow()
    }
    if (config.appStart) RumtraceStart.whenDrawn(::addAppStart)
  }

  // ── Views ────────────────────────────────────────────────────────────

  @Synchronized
  fun startView(name: String, url: String?) {
    if (!isRecording()) return
    endCurrentView()
    view =
        Span("view.$name", now()).apply {
          attributes["view.name"] = name
          if (url != null) attributes["view.url"] = url
        }
  }

  @Synchronized fun endCurrentView() = endCurrentView(now())

  private fun endCurrentView(endMs: Double) {
    view?.let { addSpan(SCOPE, it, endMs) }
    view = null
  }

  @Synchronized
  fun setViewAttributes(values: Map<String, Any?>) {
    view?.attributes?.putAll(values)
  }

  @Synchronized
  fun addViewEvent(name: String, attributes: Map<String, Any?>) {
    view?.events?.add(SpanEvent(name, now(), attributes))
  }

  // ── User, global and session attributes ──────────────────────────────

  /** An empty map removes the user, for example after signing out. */
  @Synchronized
  fun setUser(values: Map<String, Any?>) {
    user = values.mapKeys { (key, _) -> "user.$key" }
  }

  @Synchronized fun addGlobalAttributes(values: Map<String, Any?>) = globals.putAll(values)

  @Synchronized
  fun removeGlobalAttribute(key: String) {
    globals.remove(key)
  }

  @Synchronized
  fun setSessionAttribute(key: String, value: Double) {
    if (isRecording()) session.attributes[key] = value
  }

  @Synchronized
  fun endRootSession() {
    if (!isRecording()) return
    addSessionSpan()
    // The session id stays the same, as on iOS. Only the time measurement starts again.
    session.restart(now())
  }

  // ── Actions, errors, timings and logs ────────────────────────────────

  @Synchronized
  fun addAction(name: String, type: String, attributes: Map<String, Any?>) =
      addSpan(
          SCOPE,
          Span("action.$type.$name", now()),
          attributes = attributes + mapOf("action.name" to name, "action.type" to type),
      )

  @Synchronized
  fun addTiming(name: String, durationMs: Double) =
      addSpan(
          SCOPE,
          Span("timing.$name", now()),
          attributes = mapOf("timing.name" to name, "timing.duration" to durationMs),
      )

  @Synchronized
  fun addLog(message: String, level: String, attributes: Map<String, Any?>) {
    if (!isRecording()) return
    add(Signal.LOGS, SCOPE, Otlp.log(message, level, now(), common() + attributes, view))
  }

  /** The log counts for the session. RumTrace lists an error under Issues only when there is an `error` span too. */
  @Synchronized
  fun addError(message: String, source: String?, stack: String?) {
    if (!isRecording()) return
    val type = Errors.type(message, stack)
    addLog(
        message,
        "error",
        mapOf(
            "exception.type" to type,
            "exception.message" to message,
            "exception.stacktrace" to stack,
            "error.source" to source,
        ),
    )
    addSpan(
        SCOPE,
        Span("error", now(), link = view),
        attributes =
            mapOf(
                "error.type" to type,
                "error.message" to message,
                "error.source" to source,
                "error.stack" to stack,
                "error.fingerprint" to Errors.fingerprint(type, message, stack),
            ),
        error = message,
    )
  }

  // ── Network ──────────────────────────────────────────────────────────

  /** Returns null when this session is not recorded. */
  @Synchronized
  fun startNetworkSpan(method: String, url: String): Span? {
    if (!isRecording()) return null
    val span = networkSpan(method, url, now())
    if (requests.size >= MAX_OPEN_REQUESTS) requests.clear()
    requests[span.spanId] = span to session.id
    return span
  }

  @Synchronized
  fun endNetworkSpan(spanId: String, result: NetworkResult) {
    val (span, sessionId) = requests.remove(spanId) ?: return
    if (sessionId == session.id) finishNetworkSpan(span, now(), result)
  }

  @Synchronized
  fun reportNetworkRequest(
      method: String,
      url: String,
      startMs: Long,
      endMs: Long,
      result: NetworkResult,
  ) {
    if (isRecording()) finishNetworkSpan(networkSpan(method, url, startMs.toDouble()), endMs.toDouble(), result)
  }

  private fun networkSpan(method: String, url: String, startMs: Double): Span {
    val address = RequestAddress(url)
    return Span(address.spanName(method), startMs, Otlp.KIND_CLIENT, link = view).apply {
      attributes["http.method"] = method
      attributes["http.url"] = address.url
      attributes["http.host"] = address.host
      attributes["http.scheme"] = address.scheme
      attributes["network.transport"] = "tcp"
    }
  }

  private fun finishNetworkSpan(span: Span, endMs: Double, result: NetworkResult) {
    // 0 means that there was no answer. RumTrace counts only spans with a status code as requests.
    span.attributes["http.status_code"] = result.statusCode
    if (result.requestLength > 0) span.attributes["http.request_content_length"] = result.requestLength
    if (result.responseLength > 0) span.attributes["http.response_content_length"] = result.responseLength

    val error =
        when {
          result.error.isNotEmpty() -> result.error
          result.statusCode >= 400 -> "HTTP ${result.statusCode}"
          else -> null
        }
    if (result.error.isNotEmpty()) {
      span.events.add(
          SpanEvent(
              "exception",
              endMs,
              mapOf("exception.type" to "NetworkError", "exception.message" to result.error),
          )
      )
    }
    addSpan(NETWORK_SCOPE, span, endMs, error = error)
  }

  // ── App start and lifecycle ──────────────────────────────────────────

  @Synchronized
  private fun addAppStart(startMs: Double, drawnMs: Double) =
      addSpan(
          LIFECYCLE_SCOPE,
          Span("lifecycle", startMs),
          drawnMs,
          mapOf("lifecycle.state" to "foreground", "app.start.type" to "cold"),
      )

  fun onForeground() {
    synchronized(this) {
      if (config == null) return
      rollSession()
      session.foregroundSince = now()
      addLifecycle("active")
    }
  }

  fun onBackground() {
    synchronized(this) {
      if (config == null) return
      addLifecycle("background")
      session.pause(now())
      nextFlush?.cancel(false)
      // The JavaScript layer ends the view now. This waits for that, so both go in one request.
      nextFlush = io.schedule(::flushNow, 1, TimeUnit.SECONDS)
    }
  }

  /**
   * RumTrace reads the duration of every `lifecycle` span with `type` = `mobile` as an app start time. These spans have
   * no duration, so they leave that attribute out and do not change the metric.
   */
  private fun addLifecycle(state: String) {
    if (config?.lifecycle != true || !isRecording()) return
    val span = Span("lifecycle", now())
    add(
        Signal.TRACES,
        LIFECYCLE_SCOPE,
        Otlp.span(span, span.startMs, common() + ("lifecycle.state" to state)),
    )
  }

  // ── Crashes ──────────────────────────────────────────────────────────

  /** Runs on the crashing thread, just before the app closes. The next start sends what this writes. */
  fun onCrash(context: Context, thread: Thread, error: Throwable) {
    val started = config
    if (started == null) {
      // A crash before JavaScript started. Development builds never send, so they do not write either.
      if (!BuildConfig.DEBUG) RumtraceStore(context.noBackupFilesDir).writeCrash(Crash.of(thread, error, null))
      return
    }

    // Lets work that is already waiting finish first, such as the JavaScript error that caused this crash.
    val done =
        io.submit {
          synchronized(this) {
            val now = now()
            if (session.sampled && started.crashes) {
              store.writeCrash(Crash.of(thread, error, session.resource))
            }
            endCurrentView(now)
            session.pause(now)
            store.writeSession(snapshot())
            store.enqueue(takeWaiting())
          }
        }
    done.get(2, TimeUnit.SECONDS)
  }

  // ── Sending ──────────────────────────────────────────────────────────

  fun flush(done: () -> Unit) {
    if (config == null) return done()
    io.execute {
      flushNow()
      done()
    }
  }

  private fun flushNow() {
    try {
      val records = synchronized(this) { takeWaiting() }
      store.writeSession(snapshot())
      store.enqueue(records)
      config?.let { store.send(it) }
      device.refreshNetwork()
    } catch (error: Exception) {
      // Monitoring must never be the reason that the app fails.
      android.util.Log.w("Rumtrace", "Could not send: ${error.javaClass.simpleName}")
    }
  }

  private fun takeWaiting(): List<Record> {
    nextFlush?.cancel(false)
    nextFlush = null
    return ArrayList(waiting).also { waiting.clear() }
  }

  private fun addSpan(
      scope: String,
      span: Span,
      endMs: Double = span.startMs,
      attributes: Map<String, Any?> = emptyMap(),
      error: String? = null,
  ) {
    if (!isRecording()) return
    val all = common() + span.attributes + attributes + ("type" to "mobile")
    add(Signal.TRACES, scope, Otlp.span(span, endMs, all, error))
  }

  private fun add(signal: Signal, scope: String, json: JSONObject) {
    session.lastMs = now()
    addAll(listOf(Record(signal, scope, session.resource + device.network(), json)))
  }

  @Synchronized
  private fun addAll(records: List<Record>) {
    waiting.addAll(records.take(MAX_WAITING - waiting.size))
    if (waiting.size >= FLUSH_SIZE) {
      nextFlush?.cancel(false)
      nextFlush = io.schedule(::flushNow, 0, TimeUnit.SECONDS)
    } else if (waiting.isNotEmpty() && nextFlush == null) {
      nextFlush = io.schedule(::flushNow, FLUSH_DELAY_MS, TimeUnit.MILLISECONDS)
    }
  }

  private fun common(): Map<String, Any?> = globals + user

  // ── Session ──────────────────────────────────────────────────────────

  private fun isRecording(): Boolean {
    if (config == null) return false
    rollSession()
    return session.sampled
  }

  private fun rollSession() {
    val now = now()
    if (now - session.lastMs < SESSION_TIMEOUT_MS) return

    val old = session
    val oldView = view
    view = null
    if (old.sampled) {
      // Everything that belongs to the old session gets the time of its last activity.
      val end = old.lastMs
      oldView?.let {
        waiting.add(
            Record(
                Signal.TRACES,
                SCOPE,
                old.resource,
                Otlp.span(it, end, common() + it.attributes + ("type" to "mobile")),
            )
        )
      }
      old.pause(end)
      addSessionSpan()
    }
    session = newSession(config ?: return)
  }

  private fun addSessionSpan() {
    if (config?.sessionUsage == true) waiting.add(session.toRecord(now()))
  }

  private fun newSession(config: RumtraceConfig): Session {
    val id = UUID.randomUUID().toString()
    return Session(
        id = id,
        pid = Process.myPid(),
        sampled = Math.random() < config.sampleRate,
        resource = device.resource + ("session.id" to id),
        startMs = now(),
    )
  }

  @Synchronized private fun snapshot() = session.toJson(now())

  private fun now() = System.currentTimeMillis().toDouble()
}
