"use strict";

Object.defineProperty(exports, "__esModule", {
  value: true
});
exports.Rumtrace = void 0;
var _NativeRumtrace = _interopRequireDefault(require("./NativeRumtrace"));
function _interopRequireDefault(e) { return e && e.__esModule ? e : { default: e }; }
/** Result of `startNetworkSpan` (Phase 1 of two-phase HTTP instrumentation). */

/** Response info passed to `endNetworkSpan` (Phase 2). */

/** One-shot network reporting payload (no header injection). */

/**
 * Strict pickers for the agent / instrumentation slices of `RumtraceConfig`.
 * Keeping them inline avoids exposing intermediate types that would just
 * mirror the union.
 */
function buildAgentConfig(config) {
  const out = {};
  if (config.exportUrl !== undefined) out.exportUrl = config.exportUrl;
  if (config.environment !== undefined) out.environment = config.environment;
  if (config.clientToken !== undefined) out.clientToken = config.clientToken;
  if (config.sampleRate !== undefined) out.sampleRate = config.sampleRate;
  return out;
}
function buildInstrumentationConfig(config) {
  const out = {};
  const flags = ['enableCrashReporting', 'enableCrashReportingInDebug', 'enableURLSessionInstrumentation', 'enableViewControllerInstrumentation', 'blockHostingControllerViews', 'viewControllerBlockListNames', 'enableAppMetricInstrumentation', 'enableSystemMetrics', 'enableLifecycleEvents', 'enableHangInstrumentation', 'enableLowPowerModeInstrumentation', 'enableTapInstrumentation', 'enableExitInstrumentation', 'enablePushNotificationInstrumentation', 'enableWebViewInstrumentation', 'enableSessionUsageInstrumentation', 'sessionInactivityThresholdSeconds', 'urlSessionIgnoreSubstrings', 'urlSessionIgnoreRegexes', 'ignoreExporterURLsByDefault'];
  for (const key of flags) {
    const value = config[key];
    if (value !== undefined) {
      // Cast is safe: we just enumerated the keys of InstrumentationConfig.
      out[key] = value;
    }
  }
  return out;
}

/**
 * High-level facade over the `Rumtrace` TurboModule.
 *
 * All methods are static and forward to the native iOS SDK
 * (`RumtraceIosSdkAgent`) or the native Android SDK
 * (`RumtraceAndroidSdkAgent`). Errors are propagated as rejected promises so
 * callers can decide whether to swallow or surface them — there is no
 * silent-catch behavior in this layer.
 */
class Rumtrace {
  /** Initialize the native SDK. Safe to call only once per app lifecycle. */
  static async initialize(config) {
    const agentConfig = buildAgentConfig(config);
    const instrConfig = buildInstrumentationConfig(config);
    await _NativeRumtrace.default.startAgent(agentConfig, instrConfig);
  }

  // ── View lifecycle ─────────────────────────────────────────────────
  static startView(name, url) {
    return _NativeRumtrace.default.startView(name, url);
  }
  static endCurrentView() {
    return _NativeRumtrace.default.endCurrentView();
  }
  static forceFlush() {
    return _NativeRumtrace.default.forceFlush();
  }

  // ── User / global attributes ───────────────────────────────────────
  static setUser(user) {
    return _NativeRumtrace.default.setUser(user ?? {});
  }
  static addGlobalAttribute(key, value) {
    return _NativeRumtrace.default.addGlobalAttribute(key, value);
  }
  static addGlobalAttributes(attrs) {
    return _NativeRumtrace.default.addGlobalAttributes(attrs ?? {});
  }
  static removeGlobalAttribute(key) {
    return _NativeRumtrace.default.removeGlobalAttribute(key);
  }

  // ── View-scoped attributes ─────────────────────────────────────────
  static setViewAttribute(key, value) {
    return _NativeRumtrace.default.setViewAttribute(key, value);
  }
  static setViewAttributes(attrs) {
    return _NativeRumtrace.default.setViewAttributes(attrs ?? {});
  }
  static addViewEvent(name, attributes) {
    return _NativeRumtrace.default.addViewEvent(name, attributes ?? {});
  }

  // ── Custom events ──────────────────────────────────────────────────
  static addAction(actionName, options) {
    return _NativeRumtrace.default.addAction({
      actionName,
      actionType: options?.actionType ?? 'custom',
      attributes: options?.attributes ?? {}
    });
  }
  static addError(error, source) {
    const message = typeof error === 'string' ? error : error?.message ?? 'Unknown error';
    const stack = typeof error === 'string' ? undefined : error?.stack;
    return _NativeRumtrace.default.addError(message, source, stack);
  }
  static addTiming(name, durationMs) {
    return _NativeRumtrace.default.addTiming(name, durationMs);
  }
  static log(level, message, attributes) {
    return _NativeRumtrace.default.addLog(message, level, attributes ?? {});
  }

  // ── Session attributes ─────────────────────────────────────────────
  static setSessionAttribute(key, valueMs) {
    return _NativeRumtrace.default.setSessionAttribute(key, valueMs);
  }
  static endRootSessionNow() {
    return _NativeRumtrace.default.endRootSessionNow();
  }

  // ── JS-level network instrumentation ───────────────────────────────
  static startNetworkSpan(method, url) {
    return _NativeRumtrace.default.startNetworkSpan(method, url);
  }
  static endNetworkSpan(spanId, info) {
    return _NativeRumtrace.default.endNetworkSpan(spanId, info);
  }
  static reportNetworkRequest(info) {
    return _NativeRumtrace.default.reportNetworkRequest(info);
  }

  // ── iOS-only UIViewController tied views ───────────────────────────
  static startUIViewControllerView(name, url) {
    return _NativeRumtrace.default.startUIViewControllerView(name, url);
  }
  static endUIViewControllerView() {
    return _NativeRumtrace.default.endUIViewControllerView();
  }
}
exports.Rumtrace = Rumtrace;
//# sourceMappingURL=Rumtrace.js.map