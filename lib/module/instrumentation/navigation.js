"use strict";

import { Rumtrace } from '../Rumtrace';
import { buildViewUrl, redactAllParams, sanitizeParams } from './redact';
import { getRoutePath } from './route';
/**
 * React Navigation bridge: starts/ends Rumtrace view spans as the active
 * route changes. Stateless aside from the singleton currentView snapshot.
 */
export class NavigationInstrumentation {
  static instance = null;
  currentView = null;
  constructor(config = {}) {
    this.config = {
      enabled: config.enabled ?? true,
      ignoreRoutes: config.ignoreRoutes ?? [],
      enableDebugLogging: config.enableDebugLogging ?? false,
      fullRouteNames: config.fullRouteNames ?? false,
      sensitiveRoutes: config.sensitiveRoutes ?? [],
      routeNameTransformer: config.routeNameTransformer
    };
  }
  static getInstance(config) {
    if (!NavigationInstrumentation.instance) {
      NavigationInstrumentation.instance = new NavigationInstrumentation(config);
    } else if (config && Object.keys(config).length > 0) {
      NavigationInstrumentation.instance.applyConfig(config);
    }
    return NavigationInstrumentation.instance;
  }
  applyConfig(config) {
    this.config = {
      ...this.config,
      ...config
    };
  }
  startViewFromRef(ref) {
    if (!ref || typeof ref.getCurrentRoute !== 'function') return;
    const route = ref.getCurrentRoute();
    if (!route) return;
    // Navigation libraries type params as `Readonly<object>`; at runtime they
    // are always string-keyed records, so widening here is safe.
    const params = route.params;
    const name = route.name || 'unknown';
    const path = getRoutePath(ref.getRootState?.()) ?? name;
    const {
      fullRouteNames,
      sensitiveRoutes
    } = this.config;
    const isSensitive = sensitiveRoutes.includes(path) || sensitiveRoutes.includes(name);
    this.startView(fullRouteNames ? path : name, params && isSensitive ? redactAllParams(params) : params);
  }
  endCurrentView() {
    this.currentView = null;
    void Rumtrace.endCurrentView();
  }
  startView(viewName, params, customContext) {
    if (!this.config.enabled || this.shouldIgnoreRoute(viewName)) return;
    if (this.currentView?.routeName === viewName) {
      // Same route — only emit a `route.params.changed` event if params changed.
      if (!deepEqual(this.currentView.params, params)) {
        this.log(`Params changed for view: ${viewName}`);
        this.currentView = {
          ...this.currentView,
          params
        };
        const attributes = {
          route_name: viewName
        };
        if (params) {
          attributes.route_params = safeStringify(sanitizeParams(params));
        }
        void Rumtrace.addViewEvent('route.params.changed', attributes);
      }
      return;
    }
    this.endCurrentView();
    this.log(`Starting view: ${viewName}`);
    this.currentView = {
      routeName: viewName,
      startTime: Date.now(),
      params
    };
    const displayName = this.config.routeNameTransformer ? this.config.routeNameTransformer(viewName) : viewName;
    void Rumtrace.startView(displayName, buildViewUrl(viewName, params));
    const context = {
      route_name: viewName,
      ...(customContext ?? {})
    };
    if (params) {
      const sanitized = sanitizeParams(params);
      for (const [k, v] of Object.entries(sanitized)) {
        context[`route_param.${k}`] = String(v);
      }
    }
    void Rumtrace.setViewAttributes(context);
  }
  shouldIgnoreRoute(routeName) {
    return this.config.ignoreRoutes.includes(routeName);
  }
  log(message) {
    if (this.config.enableDebugLogging) {
      // eslint-disable-next-line no-console
      console.log(`[Rumtrace Navigation] ${message}`);
    }
  }
}
function deepEqual(a, b) {
  if (a === b) return true;
  if (typeof a !== typeof b || a == null || b == null) return false;
  if (typeof a !== 'object') return false;
  const aIsArray = Array.isArray(a);
  if (aIsArray !== Array.isArray(b)) return false;
  const aKeys = Object.keys(a);
  const bKeys = Object.keys(b);
  if (aKeys.length !== bKeys.length) return false;
  for (const key of aKeys) {
    if (!bKeys.includes(key) || !deepEqual(a[key], b[key])) {
      return false;
    }
  }
  return true;
}
function safeStringify(value) {
  try {
    return JSON.stringify(value);
  } catch {
    return String(value);
  }
}
export default NavigationInstrumentation;
//# sourceMappingURL=navigation.js.map