import React, { type ForwardedRef, type ReactNode } from 'react';
import type { NavigationRefLike, RumtraceConfig } from './types';
export interface RumtraceProviderProps {
    /**
     * Application content. Rendered when `Rumtrace.initialize` is ready, when it
     * fails, or after 3 seconds.
     */
    children: ReactNode;
    /** Full Rumtrace configuration (agent + native instrumentation + JS layer). */
    config: RumtraceConfig;
    /**
     * Optional React Navigation `NavigationContainerRef`. When provided, the
     * provider will start/end view spans on route changes and on app state
     * transitions.
     */
    ref?: ForwardedRef<NavigationRefLike>;
    /**
     * Element rendered while the SDK initializes. Defaults to `null`.
     * Useful for splash screens or skeleton UIs.
     */
    fallback?: ReactNode;
}
/**
 * Initializes the native Rumtrace SDK on mount, wires up JS-side
 * instrumentation (errors, network, navigation), and ensures view spans
 * end / flush when the app is backgrounded or unmounted. A failure of the SDK
 * never hides the app: it then runs without monitoring.
 */
export declare function RumtraceProvider({ children, config, ref, fallback, }: RumtraceProviderProps): React.ReactElement | null;
//# sourceMappingURL=RumtraceProvider.d.ts.map