"use strict";

Object.defineProperty(exports, "__esModule", {
  value: true
});
exports.logger = void 0;
var _Rumtrace = require("./Rumtrace");
/**
 * Lightweight typed logger built on `Rumtrace.log`. Mirrors the OTel
 * severity vocabulary and is safe to import standalone.
 */

const logger = exports.logger = {
  log: (level, message, attributes) => _Rumtrace.Rumtrace.log(level, message, attributes),
  trace: (message, attributes) => _Rumtrace.Rumtrace.log('trace', message, attributes),
  debug: (message, attributes) => _Rumtrace.Rumtrace.log('debug', message, attributes),
  info: (message, attributes) => _Rumtrace.Rumtrace.log('info', message, attributes),
  warn: (message, attributes) => _Rumtrace.Rumtrace.log('warn', message, attributes),
  error: (message, attributes) => _Rumtrace.Rumtrace.log('error', message, attributes),
  fatal: (message, attributes) => _Rumtrace.Rumtrace.log('fatal', message, attributes)
};
//# sourceMappingURL=logger.js.map