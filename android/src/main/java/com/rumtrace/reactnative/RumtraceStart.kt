package com.rumtrace.reactnative

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver

/** Android creates this before the app's own code. It holds no data. */
class RumtraceStartProvider : ContentProvider() {
  override fun onCreate(): Boolean {
    val application = context?.applicationContext as? Application ?: return true
    RumtraceStart.begin(application)
    return true
  }

  override fun query(
      uri: Uri,
      projection: Array<out String>?,
      selection: String?,
      selectionArgs: Array<out String>?,
      sortOrder: String?,
  ): Cursor? = null

  override fun getType(uri: Uri): String? = null

  override fun insert(uri: Uri, values: ContentValues?): Uri? = null

  override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

  override fun update(
      uri: Uri,
      values: ContentValues?,
      selection: String?,
      selectionArgs: Array<out String>?,
  ) = 0
}

/** Measures the time from the start of the process to the first drawn screen, and follows foreground and background. */
internal object RumtraceStart : Application.ActivityLifecycleCallbacks {
  private const val MAX_START_MS = 60_000

  private var startedByPerson = false
  private var drawnAt: Long? = null
  private var onDrawn: ((Double, Double) -> Unit)? = null
  private var visible = 0
  private var wasHidden = false

  fun begin(application: Application) {
    val state = ActivityManager.RunningAppProcessInfo()
    ActivityManager.getMyMemoryState(state)
    // A notification can also start the process. That is not a start that a person waits for.
    startedByPerson = state.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND

    application.registerActivityLifecycleCallbacks(this)
    catchCrashes(application)
  }

  @Synchronized
  fun whenDrawn(callback: (Double, Double) -> Unit) {
    onDrawn = callback
    report()
  }

  @Synchronized
  private fun report() {
    val drawn = drawnAt ?: return
    val callback = onDrawn ?: return
    onDrawn = null
    val duration = drawn - Process.getStartElapsedRealtime()
    if (!startedByPerson || duration !in 0..MAX_START_MS) return
    val drawnMs = System.currentTimeMillis() - (SystemClock.elapsedRealtime() - drawn)
    callback((drawnMs - duration).toDouble(), drawnMs.toDouble())
  }

  override fun onActivityResumed(activity: Activity) {
    if (drawnAt != null) return
    val window = activity.window.decorView
    // Android keeps a listener only when the view is attached to the window, which is when it runs this.
    window.post {
      if (drawnAt != null) return@post
      window.viewTreeObserver.addOnDrawListener(FirstDraw(window))
      window.invalidate()
    }
  }

  /** A splash screen that waits for the app stops all drawing, so this runs when the person really sees the app. */
  private class FirstDraw(private val window: View) : ViewTreeObserver.OnDrawListener {
    private var done = false

    override fun onDraw() {
      if (done) return
      done = true
      synchronized(RumtraceStart) {
        if (drawnAt == null) drawnAt = SystemClock.elapsedRealtime()
      }
      // Android does not allow removing the listener while it draws.
      window.post {
        window.viewTreeObserver.removeOnDrawListener(this)
        report()
      }
    }
  }

  override fun onActivityStarted(activity: Activity) {
    visible += 1
    if (visible == 1 && wasHidden) {
      wasHidden = false
      RumtraceAgent.onForeground()
    }
  }

  override fun onActivityStopped(activity: Activity) {
    visible -= 1
    if (visible == 0 && !activity.isChangingConfigurations) {
      wasHidden = true
      RumtraceAgent.onBackground()
    }
  }

  override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit

  override fun onActivityPaused(activity: Activity) = Unit

  override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit

  override fun onActivityDestroyed(activity: Activity) = Unit

  private fun catchCrashes(context: Context) {
    val next = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
      try {
        RumtraceAgent.onCrash(context, thread, error)
      } catch (_: Throwable) {
        // The app is already closing. Android must still get the original crash.
      }
      next?.uncaughtException(thread, error)
    }
  }
}
