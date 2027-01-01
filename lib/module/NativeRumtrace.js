"use strict";

import { TurboModuleRegistry } from 'react-native';

/**
 * TurboModule spec for the native `Rumtrace` module.
 *
 * NOTE: React Native codegen for TurboModules supports a restricted type
 * surface. We use `Object` (i.e. anonymous dictionaries) for free-form
 * attribute / config bags and let the higher-level `Rumtrace.ts` API expose
 * stronger types to callers. This avoids codegen errors on union types like
 * `string | number | boolean | null` while still giving the JS code a
 * type-checked binding.
 */

export default TurboModuleRegistry.getEnforcing('Rumtrace');
//# sourceMappingURL=NativeRumtrace.js.map