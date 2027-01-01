"use strict";

Object.defineProperty(exports, "__esModule", {
  value: true
});
exports.default = void 0;
var _reactNative = require("react-native");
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
var _default = exports.default = _reactNative.TurboModuleRegistry.getEnforcing('Rumtrace');
//# sourceMappingURL=NativeRumtrace.js.map