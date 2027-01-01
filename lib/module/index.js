"use strict";

/**
 * Public surface for `@rumtrace/rumtrace-rn-ios`.
 *
 * Most apps only need:
 *   import { RumtraceProvider, Rumtrace, logger } from '@rumtrace/rumtrace-rn-ios';
 *
 * The lower-level `*Instrumentation` classes are exposed for advanced
 * customization (custom transformers, ignore lists at runtime, etc.).
 */

export { Rumtrace } from './Rumtrace';
export { RumtraceProvider } from './RumtraceProvider';
export { logger } from './logger';
export { NavigationInstrumentation } from './instrumentation/navigation';
export { ErrorInstrumentation } from './instrumentation/errors';
export { NetworkInstrumentation } from './instrumentation/network';
//# sourceMappingURL=index.js.map