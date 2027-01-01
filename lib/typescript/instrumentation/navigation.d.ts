import type { NavigationRefLike } from '../types';
export interface NavigationInstrumentationConfig {
    enabled?: boolean;
    /** Route names that should not produce view spans. */
    ignoreRoutes?: string[];
    /** Map a navigation route name to a display name for the span. */
    routeNameTransformer?: (routeName: string) => string;
    enableDebugLogging?: boolean;
    /** See `RumtraceConfig.fullRouteNames`. */
    fullRouteNames?: boolean;
    /** See `RumtraceConfig.sensitiveRoutes`. */
    sensitiveRoutes?: string[];
}
/**
 * React Navigation bridge: starts/ends Rumtrace view spans as the active
 * route changes. Stateless aside from the singleton currentView snapshot.
 */
export declare class NavigationInstrumentation {
    private static instance;
    private config;
    private currentView;
    private constructor();
    static getInstance(config?: NavigationInstrumentationConfig): NavigationInstrumentation;
    private applyConfig;
    startViewFromRef(ref: NavigationRefLike | null | undefined): void;
    endCurrentView(): void;
    startView(viewName: string, params?: Record<string, unknown>, customContext?: Record<string, string>): void;
    private shouldIgnoreRoute;
    private log;
}
export default NavigationInstrumentation;
//# sourceMappingURL=navigation.d.ts.map