"use strict";

Object.defineProperty(exports, "__esModule", {
  value: true
});
exports.REDACTED = void 0;
exports.buildViewUrl = buildViewUrl;
exports.isSensitiveParam = isSensitiveParam;
exports.redactAllParams = redactAllParams;
exports.sanitizeParams = sanitizeParams;
exports.withoutQuery = withoutQuery;
/** Parameters with one of these words in their name are not sent. */
const SENSITIVE_WORDS = ['password', 'passwd', 'passcode', 'token', 'secret', 'cookie', 'credential', 'signature', 'apikey', 'api_key', 'authorization', 'jwt'];

/** These are too short to search for inside other names: `auth` is also in `author`. */
const SENSITIVE_NAME = /^(auth|code|otp|pin|state|session|sid)$|^(auth|session)_|_(code|state)$/;
const REDACTED = exports.REDACTED = '[REDACTED]';
function isSensitiveParam(name) {
  const lower = name.toLowerCase();
  return SENSITIVE_NAME.test(lower) || SENSITIVE_WORDS.some(word => lower.includes(word));
}

/** Returns route params that are safe to send: no secrets and no nested objects. */
function sanitizeParams(params) {
  const sanitized = {};
  for (const [key, value] of Object.entries(params)) {
    if (isSensitiveParam(key)) {
      sanitized[key] = REDACTED;
    } else if (typeof value === 'object' && value !== null) {
      sanitized[key] = '[OBJECT]';
    } else {
      sanitized[key] = value;
    }
  }
  return sanitized;
}

/** Hides the value of every param, for a route where all of them are sensitive. */
function redactAllParams(params) {
  return Object.fromEntries(Object.keys(params).map(key => [key, REDACTED]));
}

/** The query and the fragment can contain private values, and RumTrace does not need them. */
function withoutQuery(url) {
  return url.replace(/[?#].*$/s, '');
}

/** Builds the `view.url` value from the sanitized params. */
function buildViewUrl(routeName, params) {
  const query = Object.entries(sanitizeParams(params ?? {})).filter(([, value]) => value !== undefined && value !== null).map(([key, value]) => `${encodeURIComponent(key)}=${encodeURIComponent(String(value))}`).join('&');
  return query ? `/${routeName}?${query}` : `/${routeName}`;
}
//# sourceMappingURL=redact.js.map