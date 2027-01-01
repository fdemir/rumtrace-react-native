import type { Attributes, LogLevel } from './types';
/**
 * Lightweight typed logger built on `Rumtrace.log`. Mirrors the OTel
 * severity vocabulary and is safe to import standalone.
 */
export interface Logger {
    log(level: LogLevel, message: string, attributes?: Attributes): Promise<void>;
    trace(message: string, attributes?: Attributes): Promise<void>;
    debug(message: string, attributes?: Attributes): Promise<void>;
    info(message: string, attributes?: Attributes): Promise<void>;
    warn(message: string, attributes?: Attributes): Promise<void>;
    error(message: string, attributes?: Attributes): Promise<void>;
    fatal(message: string, attributes?: Attributes): Promise<void>;
}
export declare const logger: Logger;
//# sourceMappingURL=logger.d.ts.map