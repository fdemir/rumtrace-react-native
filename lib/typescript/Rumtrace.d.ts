import type { Attributes, LogLevel, RumtraceConfig } from './types';
/** Result of `startNetworkSpan` (Phase 1 of two-phase HTTP instrumentation). */
export interface NetworkSpanHandle {
    spanId: string;
    traceId: string;
    /**
     * Pre-formatted W3C `traceparent` header value (e.g. `00-<traceId>-<spanId>-01`).
     * Empty on Android when the session is not sampled: send the request without the header.
     */
    traceparent: string;
}
/** Response info passed to `endNetworkSpan` (Phase 2). */
export interface NetworkSpanCompletion {
    statusCode: number;
    /** Empty string for success. Non-empty becomes the span's error description. */
    error: string;
    /** Use `-1` when unknown. */
    requestContentLength: number;
    /** Use `-1` when unknown. */
    responseContentLength: number;
}
/** One-shot network reporting payload (no header injection). */
export interface NetworkRequestReport {
    method: string;
    url: string;
    statusCode: number;
    startTimeMs: number;
    endTimeMs: number;
    /** Use `-1` when unknown. */
    requestContentLength: number;
    /** Use `-1` when unknown. */
    responseContentLength: number;
    /** Empty string for success. */
    error: string;
}
/**
 * High-level facade over the `Rumtrace` TurboModule.
 *
 * All methods are static and forward to the native iOS SDK
 * (`RumtraceIosSdkAgent`) or the native Android SDK
 * (`RumtraceAndroidSdkAgent`). Errors are propagated as rejected promises so
 * callers can decide whether to swallow or surface them — there is no
 * silent-catch behavior in this layer.
 */
export declare class Rumtrace {
    /** Initialize the native SDK. Safe to call only once per app lifecycle. */
    static initialize(config: RumtraceConfig): Promise<void>;
    static startView(name: string, url?: string): Promise<void>;
    static endCurrentView(): Promise<void>;
    static forceFlush(): Promise<void>;
    static setUser(user: Record<string, string>): Promise<void>;
    static addGlobalAttribute(key: string, value: string): Promise<void>;
    static addGlobalAttributes(attrs: Record<string, string>): Promise<void>;
    static removeGlobalAttribute(key: string): Promise<void>;
    static setViewAttribute(key: string, value: string): Promise<void>;
    static setViewAttributes(attrs: Record<string, string>): Promise<void>;
    static addViewEvent(name: string, attributes?: Attributes): Promise<void>;
    static addAction(actionName: string, options?: {
        actionType?: string;
        attributes?: Attributes;
    }): Promise<void>;
    static addError(error: Error | string, source?: string): Promise<void>;
    static addTiming(name: string, durationMs: number): Promise<void>;
    static log(level: LogLevel, message: string, attributes?: Attributes): Promise<void>;
    static setSessionAttribute(key: string, valueMs: number): Promise<void>;
    static endRootSessionNow(): Promise<void>;
    static startNetworkSpan(method: string, url: string): Promise<NetworkSpanHandle>;
    static endNetworkSpan(spanId: string, info: NetworkSpanCompletion): Promise<void>;
    static reportNetworkRequest(info: NetworkRequestReport): Promise<void>;
    static startUIViewControllerView(name?: string, url?: string): Promise<void>;
    static endUIViewControllerView(): Promise<void>;
}
//# sourceMappingURL=Rumtrace.d.ts.map