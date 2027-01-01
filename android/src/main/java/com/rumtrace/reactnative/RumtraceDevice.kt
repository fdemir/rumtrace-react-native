package com.rumtrace.reactnative

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import java.util.Locale
import java.util.TimeZone

/** Describes the app and the phone. These are the same kinds of data that the iOS SDK sends. */
internal class RumtraceDevice(
    private val context: Context,
    environment: String,
    installId: String,
) {
  val resource: Map<String, Any?>
  @Volatile private var networkType = readNetworkType()

  init {
    val packages = context.packageManager
    val info = packages.getPackageInfo(context.packageName, 0)
    val name = context.applicationInfo.loadLabel(packages).toString()
    @Suppress("DEPRECATION")
    val build = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    resource =
        mapOf(
            // iOS uses the product name, which is the app name without spaces.
            "service.name" to name.filter(Char::isLetterOrDigit).ifEmpty { context.packageName },
            "service.version" to info.versionName,
            "service.build" to build.toString(),
            "app.bundle.id" to context.packageName,
            "app.name" to name,
            "app.version" to build.toString(),
            "app.version.readable" to info.versionName,
            "environment" to environment,
            "os.name" to "Android",
            "os.type" to "linux",
            "os.version" to Build.VERSION.RELEASE,
            "os.build_id" to Build.ID,
            "os.description" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "device.unique.id" to installId,
            "device.model.name" to Build.MODEL,
            "device.model.identifier" to Build.DEVICE,
            "device.manufacturer" to Build.MANUFACTURER,
            "device.architecture" to Build.SUPPORTED_ABIS.firstOrNull(),
            "device.is.emulator" to isEmulator().toString(),
            "device.locale" to Locale.getDefault().toLanguageTag(),
            "device.timezone" to TimeZone.getDefault().id,
            "country.code" to Locale.getDefault().country.ifEmpty { null },
            "telemetry.sdk.name" to "rumtrace-react-native-android",
            "telemetry.sdk.language" to "kotlin",
            "telemetry.sdk.version" to BuildConfig.SDK_VERSION,
        )
  }

  fun network(): Map<String, Any?> = mapOf("network.connection.type" to networkType)

  fun refreshNetwork() {
    networkType = readNetworkType()
  }

  private fun readNetworkType(): String =
      try {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val active = manager.getNetworkCapabilities(manager.activeNetwork)
        when {
          active == null -> "unavailable"
          active.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
          active.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
          active.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "wired"
          else -> "unknown"
        }
      } catch (_: RuntimeException) {
        // Some phones throw here although the permission is granted.
        "unknown"
      }

  private fun isEmulator() =
      Build.HARDWARE in setOf("ranchu", "goldfish", "cutf_cvm") ||
          Build.FINGERPRINT.startsWith("generic") ||
          Build.PRODUCT.startsWith("sdk_")
}
