"use strict";

Object.defineProperty(exports, "__esModule", {
  value: true
});
exports.default = exports.ErrorInstrumentation = void 0;
var _reactNative = require("react-native");
var _Rumtrace = require("../Rumtrace");
/**
 * Captures uncaught JS errors, unhandled promise rejections, and
 * (optionally) `console.error` / `console.warn` calls and forwards them to
 * the native Rumtrace SDK as RUM errors / actions.
 */
class ErrorInstrumentation {
  static instance = null;
  originalErrorHandler = null;
  originalConsoleError = null;
  originalConsoleWarn = null;
  started = false;
  ignoreConsoleErrors = false;
  constructor(config = {}) {
    this.config = {
      enabled: config.enabled ?? true,
      trackUnhandledRejections: config.trackUnhandledRejections ?? true,
      trackConsoleErrors: config.trackConsoleErrors ?? true,
      maxStackTraceLength: config.maxStackTraceLength ?? 2000
    };
  }
  static getInstance(config) {
    if (!ErrorInstrumentation.instance) {
      ErrorInstrumentation.instance = new ErrorInstrumentation(config);
    }
    return ErrorInstrumentation.instance;
  }
  start() {
    if (!this.config.enabled || this.started) return;
    this.started = true;
    this.instrumentGlobalErrorHandler();
    if (this.config.trackUnhandledRejections) {
      this.instrumentUnhandledRejections();
    }
    if (this.config.trackConsoleErrors) {
      this.instrumentConsoleErrors();
    }
  }
  stop() {
    if (!this.started) return;
    this.restoreGlobalErrorHandler();
    this.restoreConsoleErrors();
    this.started = false;
  }

  // ── Global RN error handler ─────────────────────────────────────────
  instrumentGlobalErrorHandler() {
    const errorUtils = globalThis.ErrorUtils;
    if (!errorUtils) return;
    this.originalErrorHandler = errorUtils.getGlobalHandler?.() ?? null;
    errorUtils.setGlobalHandler?.((error, isFatal) => {
      this.handleError(error, 'javascript', isFatal);
      // React Native writes the same error to the console. On Android each error is also an issue, so count it once.
      this.ignoreConsoleErrors = _reactNative.Platform.OS === 'android';
      try {
        this.originalErrorHandler?.(error, isFatal);
      } finally {
        this.ignoreConsoleErrors = false;
      }
    });
  }
  restoreGlobalErrorHandler() {
    const errorUtils = globalThis.ErrorUtils;
    if (errorUtils && this.originalErrorHandler) {
      errorUtils.setGlobalHandler?.(this.originalErrorHandler);
      this.originalErrorHandler = null;
    }
  }

  // ── Unhandled rejections ────────────────────────────────────────────
  instrumentUnhandledRejections() {
    const proc = globalThis.process;
    proc?.on?.('unhandledRejection', reason => {
      this.handleError(reason, 'unhandled_promise_rejection');
    });
  }

  // ── console.error / console.warn ────────────────────────────────────
  instrumentConsoleErrors() {
    this.originalConsoleError = console.error;
    console.error = (...args) => {
      if (!this.ignoreConsoleErrors) {
        const message = args.map(stringifyArg).join(' ');
        this.handleError(new Error(message), 'console');
      }
      this.originalConsoleError?.apply(console, args);
    };
    this.originalConsoleWarn = console.warn;
    console.warn = (...args) => {
      const message = args.map(stringifyArg).join(' ');
      void _Rumtrace.Rumtrace.addAction('warning', {
        actionType: 'console',
        attributes: {
          message
        }
      });
      this.originalConsoleWarn?.apply(console, args);
    };
  }
  restoreConsoleErrors() {
    if (this.originalConsoleError) {
      console.error = this.originalConsoleError;
      this.originalConsoleError = null;
    }
    if (this.originalConsoleWarn) {
      console.warn = this.originalConsoleWarn;
      this.originalConsoleWarn = null;
    }
  }

  // ── Reporting ───────────────────────────────────────────────────────
  handleError(error, source, isFatal) {
    try {
      let message = 'Unknown error';
      let stack = '';
      let type = 'Error';
      if (error instanceof Error) {
        message = error.message;
        stack = error.stack ?? '';
        type = error.name || 'Error';
      } else if (typeof error === 'string') {
        message = error;
      } else if (error && typeof error === 'object') {
        const obj = error;
        message = obj.message ?? safeStringify(error);
        stack = obj.stack ?? '';
        type = obj.name ?? 'Error';
      }
      if (stack.length > this.config.maxStackTraceLength) {
        stack = stack.substring(0, this.config.maxStackTraceLength) + '...';
      }
      const enrichedError = new Error(message);
      enrichedError.stack = stack || enrichedError.stack;
      void _Rumtrace.Rumtrace.addError(enrichedError, source);
      if (isFatal) {
        void _Rumtrace.Rumtrace.addAction('fatal_error', {
          actionType: 'error',
          attributes: {
            message,
            type,
            source,
            fatal: true
          }
        });
        void _Rumtrace.Rumtrace.forceFlush().catch(() => {
          /* swallow flush errors during crash */
        });
      }
    } catch {
      // Never let the error reporter itself throw — recursion risk.
    }
  }
}
exports.ErrorInstrumentation = ErrorInstrumentation;
function stringifyArg(arg) {
  if (typeof arg === 'string') return arg;
  if (arg instanceof Error) return arg.message;
  return safeStringify(arg);
}
function safeStringify(value) {
  try {
    return JSON.stringify(value);
  } catch {
    return String(value);
  }
}
var _default = exports.default = ErrorInstrumentation;
//# sourceMappingURL=errors.js.map