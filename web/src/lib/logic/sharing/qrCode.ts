import { taskCore } from '$lib/logic/core/sharedCore';
import type { QrCode } from '$lib/logic/core/TaskCore';

/* The QR code of a text, for the invitations to a shared space: the shared core's (QrCode.kt), byte mode, level M. */

export type { QrCode };

/** The longest text in bytes (UTF-8) a code can hold. */
export const maxQrBytes = (): number => taskCore().qr.maxBytes();

/** The code of [text]. [mask] (0–7) forces a mask, for tests; null chooses the best. Throws for a text over [maxQrBytes]. */
export const qrCode = (text: string, mask: number | null = null): QrCode => taskCore().qr.code(text, mask);
