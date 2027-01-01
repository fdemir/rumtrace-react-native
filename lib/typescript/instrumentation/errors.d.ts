export interface ErrorInstrumentationConfig {
    enabled?: boolean;
    trackUnhandledRejections?: boolean;
    trackConsoleErrors?: boolean;
    /** Truncate captured stack traces to this many characters. Defaults to 2000. */
    maxStackTraceLength?: number;
}
/**
 * Captures uncaught JS errors, unhandled promise rejections, and
 * (optionally) `console.error` / `console.warn` calls and forwards them to
 * the native Rumtrace SDK as RUM errors / actions.
 */
export declare class ErrorInstrumentation {
    private static instance;
    private config;
    private originalErrorHandler;
    private originalConsoleError;
    private originalConsoleWarn;
    private started;
    private ignoreConsoleErrors;
    private constructor();
    static getInstance(config?: ErrorInstrumentationConfig): ErrorInstrumentation;
    start(): void;
    stop(): void;
    private instrumentGlobalErrorHandler;
    private restoreGlobalErrorHandler;
    private instrumentUnhandledRejections;
    private instrumentConsoleErrors;
    private restoreConsoleErrors;
    private handleError;
}
export default ErrorInstrumentation;
//# sourceMappingURL=errors.d.ts.map