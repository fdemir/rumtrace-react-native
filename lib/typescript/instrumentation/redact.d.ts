export declare const REDACTED = "[REDACTED]";
export declare function isSensitiveParam(name: string): boolean;
/** Returns route params that are safe to send: no secrets and no nested objects. */
export declare function sanitizeParams(params: Record<string, unknown>): Record<string, unknown>;
/** Hides the value of every param, for a route where all of them are sensitive. */
export declare function redactAllParams(params: Record<string, unknown>): Record<string, unknown>;
/** The query and the fragment can contain private values, and RumTrace does not need them. */
export declare function withoutQuery(url: string): string;
/** Builds the `view.url` value from the sanitized params. */
export declare function buildViewUrl(routeName: string, params?: Record<string, unknown>): string;
//# sourceMappingURL=redact.d.ts.map