"use strict";

Object.defineProperty(exports, "__esModule", {
  value: true
});
exports.RumtraceProvider = RumtraceProvider;
var _react = _interopRequireWildcard(require("react"));
var _reactNative = require("react-native");
var _Rumtrace = require("./Rumtrace");
var _errors = require("./instrumentation/errors");
var _navigation = require("./instrumentation/navigation");
var _network = require("./instrumentation/network");
var _jsxRuntime = require("react/jsx-runtime");
function _interopRequireWildcard(e, t) { if ("function" == typeof WeakMap) var r = new WeakMap(), n = new WeakMap(); return (_interopRequireWildcard = function (e, t) { if (!t && e && e.__esModule) return e; var o, i, f = { __proto__: null, default: e }; if (null === e || "object" != typeof e && "function" != typeof e) return f; if (o = t ? n : r) { if (o.has(e)) return o.get(e); o.set(e, f); } for (const t in e) "default" !== t && {}.hasOwnProperty.call(e, t) && ((i = (o = Object.defineProperty) && Object.getOwnPropertyDescriptor(e, t)) && (i.get || i.set) ? o(f, t, i) : f[t] = e[t]); return f; })(e, t); }
/** The app opens after this time, also when the native SDK gives no answer. */
const MAX_WAIT_MS = 3000;
/**
 * Initializes the native Rumtrace SDK on mount, wires up JS-side
 * instrumentation (errors, network, navigation), and ensures view spans
 * end / flush when the app is backgrounded or unmounted. A failure of the SDK
 * never hides the app: it then runs without monitoring.
 */
function RumtraceProvider({
  children,
  config,
  ref,
  fallback = null
}) {
  const [initialized, setInitialized] = (0, _react.useState)(false);
  const [stoppedWaiting, setStoppedWaiting] = (0, _react.useState)(false);
  const [navRef, setNavRef] = (0, _react.useState)(null);

  // ── Initialize SDK + JS instrumentation once ────────────────────────
  (0, _react.useEffect)(() => {
    let cancelled = false;
    const timer = setTimeout(() => setStoppedWaiting(true), MAX_WAIT_MS);
    _Rumtrace.Rumtrace.initialize(config).then(() => {
      if (cancelled) return;
      _errors.ErrorInstrumentation.getInstance({
        enabled: true
      }).start();
      if (config.enableNetworkInstrumentation !== false) {
        const ignoreSubstrings = [...(config.urlSessionIgnoreSubstrings ?? [])];
        const ignoreRegexes = [...(config.urlSessionIgnoreRegexes ?? [])];
        if (config.ignoreExporterURLsByDefault !== false && config.exportUrl) {
          ignoreSubstrings.push(config.exportUrl);
        }
        _network.NetworkInstrumentation.getInstance({
          enabled: true,
          ignoreUrlSubstrings: ignoreSubstrings,
          ignoreUrlRegexes: ignoreRegexes,
          enableDebugLogging: !!config.enableDebugLogging,
          propagateTraceContext: config.propagateTraceContext !== false
        }).start();
      }
      setInitialized(true);
    }).catch(error => {
      // eslint-disable-next-line no-console
      console.error('Failed to initialize Rumtrace:', error);
      if (!cancelled) setStoppedWaiting(true);
    }).finally(() => clearTimeout(timer));
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
    // We intentionally re-run only when the config object reference changes;
    // callers should memoize the config they pass in.
  }, [config]);

  // ── Resolve navigation ref (it may be attached after first render) ──
  (0, _react.useEffect)(() => {
    if (navRef) return;
    if (!ref) return;
    let intervalId = null;
    const resolve = () => {
      if (ref && typeof ref === 'object' && 'current' in ref && ref.current) {
        setNavRef(ref.current);
        if (intervalId) {
          clearInterval(intervalId);
          intervalId = null;
        }
      }
    };
    resolve();
    if (!navRef) {
      intervalId = setInterval(resolve, 100);
    }
    return () => {
      if (intervalId) clearInterval(intervalId);
    };
  }, [ref, navRef]);

  // ── Wire up navigation instrumentation ──────────────────────────────
  (0, _react.useEffect)(() => {
    if (!navRef || !initialized) return;
    const nav = _navigation.NavigationInstrumentation.getInstance({
      enableDebugLogging: !!config.enableDebugLogging,
      fullRouteNames: !!config.fullRouteNames,
      sensitiveRoutes: config.sensitiveRoutes ?? []
    });
    nav.startViewFromRef(navRef);
    if (typeof navRef.addListener === 'function') {
      const unsubscribe = navRef.addListener('state', () => {
        nav.startViewFromRef(navRef);
      });
      return unsubscribe;
    }
    return undefined;
  }, [initialized, navRef, config]);

  // ── App state transitions: end view + flush on background ───────────
  (0, _react.useEffect)(() => {
    if (!initialized || !navRef) return;
    const handler = state => {
      if (state !== 'active') {
        _navigation.NavigationInstrumentation.getInstance().endCurrentView();
        void _Rumtrace.Rumtrace.forceFlush();
      } else {
        _navigation.NavigationInstrumentation.getInstance().startViewFromRef(navRef);
      }
    };
    const subscription = _reactNative.AppState.addEventListener('change', handler);
    return () => subscription.remove();
  }, [initialized, navRef]);

  // ── Final cleanup ───────────────────────────────────────────────────
  (0, _react.useEffect)(() => {
    return () => {
      _navigation.NavigationInstrumentation.getInstance().endCurrentView();
      void _Rumtrace.Rumtrace.forceFlush();
    };
  }, []);
  if (!initialized && !stoppedWaiting) return /*#__PURE__*/(0, _jsxRuntime.jsx)(_jsxRuntime.Fragment, {
    children: fallback
  });
  return /*#__PURE__*/(0, _jsxRuntime.jsx)(_jsxRuntime.Fragment, {
    children: children
  });
}
//# sourceMappingURL=RumtraceProvider.js.map