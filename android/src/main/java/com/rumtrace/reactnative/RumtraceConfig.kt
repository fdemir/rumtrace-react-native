package com.rumtrace.reactnative

import java.net.URL

internal class RumtraceConfig(
    val endpoint: String,
    val token: String,
    val environment: String,
    val sampleRate: Double,
    val appStart: Boolean,
    val crashes: Boolean,
    val exits: Boolean,
    val hangs: Boolean,
    val lifecycle: Boolean,
    val sessionUsage: Boolean,
) {
  companion object {
    /** Like the iOS SDK, this uses only the scheme, host and port. */
    fun endpoint(exportUrl: String?): String? =
        try {
          val url = URL(exportUrl ?: "https://traces.rumtrace.com")
          if (url.host.isNullOrEmpty()) null else "${url.protocol}://${url.authority}"
        } catch (_: java.net.MalformedURLException) {
          null
        }
  }
}
