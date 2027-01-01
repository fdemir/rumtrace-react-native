export interface NetworkInstrumentationConfig {
    enabled?: boolean;
    /** URL is skipped if it includes any of these substrings. */
    ignoreUrlSubstrings?: string[];
    /** URL is skipped if any of these regex patterns match. */
    ignoreUrlRegexes?: string[];
    enableDebugLogging?: boolean;
    /** Instrument `global.fetch`. Defaults to `true`. */
    traceFetch?: boolean;
    /**
     * Instrument `XMLHttpRequest`. Defaults to `false` because RN's `fetch`
     * is implemented on top of XHR — enabling both double-reports requests.
     */
    traceXhr?: boolean;
    /** Inject W3C `traceparent` headers on outgoing requests. Defaults to `true`. */
    propagateTraceContext?: boolean;
}
/**
 * Singleton that monkey-patches `fetch` and (optionally) `XMLHttpRequest` to
 * forward request metadata to the native Rumtrace SDK as CLIENT spans.
 *
 * For `fetch` it uses a two-phase flow so it can inject a real W3C
 * `traceparent` header before the request goes on the wire. XHR uses a
 * one-shot fallback because we don't get a hook between `open()` and
 * header serialization that's reliable on RN.
 */
export declare class NetworkInstrumentation {
    private static instance;
    private config;
    private originalFetch;
    private originalXhrOpen;
    private originalXhrSend;
    private compiledRegexes;
    private started;
    private constructor();
    static getInstance(config?: NetworkInstrumentationConfig): NetworkInstrumentation;
    private applyConfig;
    private compileRegexes;
    start(): void;
    stop(): void;
    private shouldIgnoreUrl;
    private instrumentFetch;
    private fetchWithTraceContext;
    private fetchWithFallback;
    private restoreFetch;
    private instrumentXhr;
    private restoreXhr;
    private log;
}
export default NetworkInstrumentation;
//# sourceMappingURL=network.d.ts.map