export declare const REDACTED = "[REDACTED]";
export declare function isSensitiveParam(name: string): boolean;
/** Returns route params that are safe to send: no secrets and no nested objects. */
export declare function sanitizeParams(params: Record<string, unknown>): Record<string, unknown>;
/** Builds the `view.url` value from the sanitized params. */
export declare function buildViewUrl(routeName: string, params?: Record<string, unknown>): string;
//# sourceMappingURL=redact.d.ts.map