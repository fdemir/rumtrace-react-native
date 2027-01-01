"use strict";

Object.defineProperty(exports, "__esModule", {
  value: true
});
exports.default = exports.NetworkInstrumentation = void 0;
var _Rumtrace = require("../Rumtrace");
var _redact = require("./redact");
// React Native global scope — available at runtime.

/** Built-in patterns that almost always produce noise (HMR, dev server, assets). */
const DEFAULT_IGNORE_REGEXES = [/\.(png|jpg|jpeg|gif|svg|ico|webp|woff|woff2|ttf|eot|css|js|map)$/i, /\/sockjs-node\//, /\/webpack-dev-server\//, /__webpack_hmr/, /\/hot-update\./, /clients3\.google\.com\/generate_204/, /symbolicate/, /\/debugger-ui\//, /\/inspector\//];

/**
 * RN doesn't ship `XMLHttpRequestBodyInit`, so accept the loosest body type
 * that still satisfies the original signature shape. We don't read the body.
 */

/**
 * Singleton that monkey-patches `fetch` and (optionally) `XMLHttpRequest` to
 * forward request metadata to the native Rumtrace SDK as CLIENT spans.
 *
 * For `fetch` it uses a two-phase flow so it can inject a real W3C
 * `traceparent` header before the request goes on the wire. XHR uses a
 * one-shot fallback because we don't get a hook between `open()` and
 * header serialization that's reliable on RN.
 */
class NetworkInstrumentation {
  static instance = null;
  originalFetch = null;
  originalXhrOpen = null;
  originalXhrSend = null;
  compiledRegexes = [];
  started = false;
  constructor(config = {}) {
    this.config = {
      enabled: config.enabled ?? true,
      ignoreUrlSubstrings: config.ignoreUrlSubstrings ?? [],
      ignoreUrlRegexes: config.ignoreUrlRegexes ?? [],
      enableDebugLogging: config.enableDebugLogging ?? false,
      traceFetch: config.traceFetch ?? true,
      traceXhr: config.traceXhr ?? false,
      propagateTraceContext: config.propagateTraceContext ?? true
    };
    this.compileRegexes();
  }
  static getInstance(config) {
    if (!NetworkInstrumentation.instance) {
      NetworkInstrumentation.instance = new NetworkInstrumentation(config);
    } else if (config) {
      NetworkInstrumentation.instance.applyConfig(config);
    }
    return NetworkInstrumentation.instance;
  }
  applyConfig(config) {
    this.config = {
      ...this.config,
      ...config
    };
    this.compileRegexes();
  }
  compileRegexes() {
    this.compiledRegexes = [...DEFAULT_IGNORE_REGEXES];
    for (const pattern of this.config.ignoreUrlRegexes) {
      try {
        this.compiledRegexes.push(new RegExp(pattern));
      } catch {
        this.log(`Invalid regex pattern: ${pattern}`);
      }
    }
  }
  start() {
    if (!this.config.enabled || this.started) return;
    this.started = true;
    if (this.config.traceFetch) this.instrumentFetch();
    if (this.config.traceXhr) this.instrumentXhr();
    this.log('Network instrumentation started');
  }
  stop() {
    if (!this.started) return;
    this.restoreFetch();
    this.restoreXhr();
    this.started = false;
    this.log('Network instrumentation stopped');
  }

  // ── Filtering ───────────────────────────────────────────────────────
  shouldIgnoreUrl(url) {
    for (const substring of this.config.ignoreUrlSubstrings) {
      if (url.includes(substring)) return true;
    }
    for (const regex of this.compiledRegexes) {
      if (regex.test(url)) return true;
    }
    return false;
  }

  // ── fetch ───────────────────────────────────────────────────────────
  instrumentFetch() {
    if (typeof global.fetch !== 'function') return;
    this.originalFetch = global.fetch;
    const origFetch = this.originalFetch;
    const self = this;
    global.fetch = function rumtraceInstrumentedFetch(input, init) {
      const {
        url,
        method
      } = extractFetchTarget(input, init);
      if (self.shouldIgnoreUrl(url)) {
        return origFetch.call(this, input, init);
      }
      self.log(`[fetch] ${method} ${url}`);
      const address = (0, _redact.withoutQuery)(url);
      if (self.config.propagateTraceContext) {
        return self.fetchWithTraceContext(origFetch, input, init, method, address);
      }
      return self.fetchWithFallback(origFetch, input, init, method, address);
    };
  }
  async fetchWithTraceContext(origFetch, input, init, method, url) {
    let spanInfo = null;
    try {
      spanInfo = await _Rumtrace.Rumtrace.startNetworkSpan(method, url);
    } catch {
      spanInfo = null;
    }
    if (!spanInfo) {
      return this.fetchWithFallback(origFetch, input, init, method, url);
    }
    let patchedInit = init;
    // Android returns no traceparent when it does not record this session.
    if (spanInfo.traceparent) {
      const headers = new Headers(init?.headers);
      headers.set('traceparent', spanInfo.traceparent);
      patchedInit = {
        ...init,
        headers
      };
    }
    try {
      const response = await origFetch.call(undefined, input, patchedInit);
      const responseContentLength = parseContentLength(response.headers?.get('content-length'));
      void _Rumtrace.Rumtrace.endNetworkSpan(spanInfo.spanId, {
        statusCode: response.status,
        error: '',
        requestContentLength: -1,
        responseContentLength
      });
      return response;
    } catch (error) {
      void _Rumtrace.Rumtrace.endNetworkSpan(spanInfo.spanId, {
        statusCode: 0,
        error: errorMessage(error, 'Network request failed'),
        requestContentLength: -1,
        responseContentLength: -1
      });
      throw error;
    }
  }
  async fetchWithFallback(origFetch, input, init, method, url) {
    const startTimeMs = Date.now();
    try {
      const response = await origFetch.call(undefined, input, init);
      const endTimeMs = Date.now();
      const responseContentLength = parseContentLength(response.headers?.get('content-length'));
      void _Rumtrace.Rumtrace.reportNetworkRequest({
        method,
        url,
        statusCode: response.status,
        startTimeMs,
        endTimeMs,
        requestContentLength: -1,
        responseContentLength,
        error: ''
      });
      return response;
    } catch (error) {
      const endTimeMs = Date.now();
      void _Rumtrace.Rumtrace.reportNetworkRequest({
        method,
        url,
        statusCode: 0,
        startTimeMs,
        endTimeMs,
        requestContentLength: -1,
        responseContentLength: -1,
        error: errorMessage(error, 'Network request failed')
      });
      throw error;
    }
  }
  restoreFetch() {
    if (this.originalFetch) {
      global.fetch = this.originalFetch;
      this.originalFetch = null;
    }
  }

  // ── XMLHttpRequest ──────────────────────────────────────────────────
  instrumentXhr() {
    if (typeof XMLHttpRequest === 'undefined') return;
    this.originalXhrOpen = XMLHttpRequest.prototype.open;
    this.originalXhrSend = XMLHttpRequest.prototype.send;
    const origOpen = this.originalXhrOpen;
    const origSend = this.originalXhrSend;
    const self = this;
    XMLHttpRequest.prototype.open = function rumtraceInstrumentedOpen(method, url, ...rest) {
      this.__rumtrace_method = method?.toUpperCase() || 'GET';
      this.__rumtrace_url = typeof url === 'string' ? url : url?.toString?.() ?? '';
      return origOpen.apply(this, [method, url, ...rest]);
    };
    XMLHttpRequest.prototype.send = function rumtraceInstrumentedSend(body) {
      const xhrMethod = this.__rumtrace_method ?? 'GET';
      const xhrUrl = this.__rumtrace_url ?? '';
      if (!xhrUrl || self.shouldIgnoreUrl(xhrUrl)) {
        return origSend.call(this, body);
      }
      const startTimeMs = Date.now();
      self.log(`[xhr] ${xhrMethod} ${xhrUrl}`);
      this.addEventListener('loadend', () => {
        const endTimeMs = Date.now();
        const responseContentLength = parseContentLength(this.getResponseHeader?.('content-length'));
        void _Rumtrace.Rumtrace.reportNetworkRequest({
          method: xhrMethod,
          url: (0, _redact.withoutQuery)(xhrUrl),
          statusCode: this.status > 0 ? this.status : 0,
          startTimeMs,
          endTimeMs,
          requestContentLength: -1,
          responseContentLength,
          error: this.status > 0 ? '' : 'Network request failed'
        });
      });
      return origSend.call(this, body);
    };
  }
  restoreXhr() {
    if (typeof XMLHttpRequest === 'undefined') return;
    if (this.originalXhrOpen) {
      XMLHttpRequest.prototype.open = this.originalXhrOpen;
      this.originalXhrOpen = null;
    }
    if (this.originalXhrSend) {
      XMLHttpRequest.prototype.send = this.originalXhrSend;
      this.originalXhrSend = null;
    }
  }

  // ── Logging ─────────────────────────────────────────────────────────
  log(message) {
    if (this.config.enableDebugLogging) {
      // eslint-disable-next-line no-console
      console.log(`[Rumtrace Network] ${message}`);
    }
  }
}

// ── Helpers ───────────────────────────────────────────────────────────
exports.NetworkInstrumentation = NetworkInstrumentation;
function extractFetchTarget(input, init) {
  let url = '';
  let method = 'GET';
  if (typeof input === 'string') {
    url = input;
    method = init?.method?.toUpperCase() ?? 'GET';
  } else if (input instanceof URL) {
    url = input.toString();
    method = init?.method?.toUpperCase() ?? 'GET';
  } else if (input && typeof input === 'object' && 'url' in input) {
    const req = input;
    url = req.url;
    method = init?.method?.toUpperCase() ?? req.method?.toUpperCase() ?? 'GET';
  } else {
    url = String(input);
    method = init?.method?.toUpperCase() ?? 'GET';
  }
  return {
    url,
    method
  };
}
function parseContentLength(value) {
  if (!value) return -1;
  const parsed = parseInt(value, 10);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : -1;
}
function errorMessage(error, fallback) {
  if (error instanceof Error) return error.message || fallback;
  if (typeof error === 'string') return error || fallback;
  return fallback;
}
var _default = exports.default = NetworkInstrumentation;
//# sourceMappingURL=network.js.map