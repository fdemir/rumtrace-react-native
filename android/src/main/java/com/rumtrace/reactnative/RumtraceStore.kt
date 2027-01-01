package com.rumtrace.reactnative

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.zip.GZIPOutputStream
import org.json.JSONException
import org.json.JSONObject

/**
 * Files that must survive the app closing: requests that are not sent yet, the current session and the last crash.
 * [parent] must be a folder that Android does not back up, so another phone never gets the same install id.
 *
 * A write can fail, for example when the storage is full. Only [installId] must then still give a result.
 */
internal class RumtraceStore(parent: File) {
  private val folder = File(parent, "rumtrace")
  private val queue = File(folder, "queue")
  private val sessionFile = File(folder, "session.json")
  private val crashFile = File(folder, "crash.json")
  private val exitFile = File(folder, "last-exit")
  private var sequence = 0

  fun installId(): String {
    val file = File(folder, "install-id")
    return try {
      if (!file.exists()) write(file, UUID.randomUUID().toString().toByteArray())
      file.readText()
    } catch (_: IOException) {
      // This id is only for this start. The next start tries to save one again.
      UUID.randomUUID().toString()
    }
  }

  fun readSession() = readJson(sessionFile)

  fun writeSession(session: JSONObject) = write(sessionFile, session.toString().toByteArray())

  fun writeCrash(crash: JSONObject) = write(crashFile, crash.toString().toByteArray())

  fun takeCrash(): JSONObject? = readJson(crashFile).also { crashFile.delete() }

  /** The time of the newest closing of the app that was already reported. */
  var lastExitMs: Long?
    get() = if (exitFile.exists()) exitFile.readText().toLongOrNull() else null
    set(value) = write(exitFile, value.toString().toByteArray())

  fun enqueue(records: List<Record>) {
    for ((signal, ofSignal) in records.groupBy { it.signal }) {
      val name = "%013d-%04d-%s".format(System.currentTimeMillis(), sequence++ % 10_000, signal.name)
      val body = Otlp.request(signal, ofSignal).toString().toByteArray()
      val file = File(queue, name)
      write(file, body.gzip())
    }
    removeExcess()
  }

  /** Oldest first. Stops at the first failure that can pass, and tries again at the next flush. */
  fun send(config: RumtraceConfig) {
    for (file in files()) {
      val signal = Signal.entries.firstOrNull { file.name.endsWith(it.name) }
      if (signal == null) {
        file.delete()
        continue
      }
      when (post(config, signal, file.readBytes())) {
        Outcome.RETRY -> return
        Outcome.DONE -> file.delete()
      }
    }
  }

  private enum class Outcome {
    DONE,
    RETRY,
  }

  private fun post(config: RumtraceConfig, signal: Signal, body: ByteArray): Outcome {
    val connection = URL(config.endpoint + signal.path).openConnection() as HttpURLConnection
    return try {
      connection.requestMethod = "POST"
      connection.connectTimeout = TIMEOUT_MS
      connection.readTimeout = TIMEOUT_MS
      connection.doOutput = true
      connection.setFixedLengthStreamingMode(body.size)
      connection.setRequestProperty("Content-Type", "application/json")
      connection.setRequestProperty("Content-Encoding", "gzip")
      connection.setRequestProperty("Authorization", config.token)
      connection.outputStream.use { it.write(body) }
      val status = connection.responseCode
      // Any other refusal would be refused again.
      if (status == 408 || status == 429 || status >= 500) Outcome.RETRY else Outcome.DONE
    } catch (_: IOException) {
      Outcome.RETRY
    } finally {
      connection.disconnect()
    }
  }

  private fun files() = queue.listFiles().orEmpty().sortedBy { it.name }

  private fun removeExcess() {
    val oldest = System.currentTimeMillis() - MAX_AGE_MS
    val (old, recent) = files().partition { it.lastModified() < oldest }
    (old + recent.dropLast(MAX_FILES)).forEach { it.delete() }
  }

  private fun readJson(file: File): JSONObject? =
      try {
        if (file.exists()) JSONObject(file.readText()) else null
      } catch (_: IOException) {
        null
      } catch (_: JSONException) {
        null
      }

  /** Through a second file, so the app closing halfway never leaves a half file. */
  private fun write(file: File, bytes: ByteArray) {
    queue.mkdirs()
    val part = File(folder, "${file.name}.part")
    part.writeBytes(bytes)
    part.renameTo(file)
  }

  private companion object {
    const val TIMEOUT_MS = 15_000
    const val MAX_FILES = 60
    const val MAX_AGE_MS = 3L * 24 * 60 * 60 * 1000
  }
}

internal fun ByteArray.gzip(): ByteArray =
    java.io.ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(this) } }.toByteArray()
