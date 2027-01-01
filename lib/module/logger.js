"use strict";

import { Rumtrace } from './Rumtrace';

/**
 * Lightweight typed logger built on `Rumtrace.log`. Mirrors the OTel
 * severity vocabulary and is safe to import standalone.
 */

export const logger = {
  log: (level, message, attributes) => Rumtrace.log(level, message, attributes),
  trace: (message, attributes) => Rumtrace.log('trace', message, attributes),
  debug: (message, attributes) => Rumtrace.log('debug', message, attributes),
  info: (message, attributes) => Rumtrace.log('info', message, attributes),
  warn: (message, attributes) => Rumtrace.log('warn', message, attributes),
  error: (message, attributes) => Rumtrace.log('error', message, attributes),
  fatal: (message, attributes) => Rumtrace.log('fatal', message, attributes)
};
//# sourceMappingURL=logger.js.map