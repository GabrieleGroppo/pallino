import { MAX_PIXELS, MAX_SIDE } from './AttachmentRepository';

/** A picture as it is kept: its bytes, with nothing but its pixels. */
export interface Reduced {
	blob: Blob;
	type: 'image/webp' | 'image/jpeg' | 'image/png';
	extension: 'webp' | 'jpg' | 'png';
	width: number;
	height: number;
}

const QUALITY = 0.85;

/** [width] × [height] with the long side at most [side]. */
export function fitted(width: number, height: number, side = MAX_SIDE): { width: number; height: number } {
	const long = Math.max(width, height);
	if (long <= side) return { width, height };
	return { width: Math.max(1, Math.round((width * side) / long)), height: Math.max(1, Math.round((height * side) / long)) };
}

function canvasOf(width: number, height: number): OffscreenCanvas | HTMLCanvasElement {
	if (typeof OffscreenCanvas !== 'undefined') return new OffscreenCanvas(width, height);
	const c = document.createElement('canvas');
	c.width = width;
	c.height = height;
	return c;
}

function encode(c: OffscreenCanvas | HTMLCanvasElement, type: string): Promise<Blob | null> {
	if ('convertToBlob' in c) return c.convertToBlob({ type, quality: QUALITY });
	return new Promise((done) => c.toBlob(done, type, QUALITY));
}

/** Whether some pixel of [c] isn't solid: what can't become a JPEG. A picture of a camera is never read for it. */
function seeThrough(ctx: CanvasRenderingContext2D | OffscreenCanvasRenderingContext2D, width: number, height: number): boolean {
	const { data } = ctx.getImageData(0, 0, width, height);
	for (let i = 3; i < data.length; i += 4) if (data[i] < 255) return true;
	return false;
}

/**
 * [picture] upright and at most [MAX_SIDE] px, as WebP (ImageReduction.kt). Safari can't write WebP: there it is a JPEG,
 * or a PNG when it is see-through. Null when it isn't a picture the browser reads, or has too many pixels.
 */
export async function reduce(picture: Blob): Promise<Reduced | null> {
	let bitmap: ImageBitmap;
	try {
		// turned as its camera says (the default, where it is one)
		bitmap = await createImageBitmap(picture, { imageOrientation: 'from-image' });
	} catch {
		return null;
	}
	try {
		if (bitmap.width === 0 || bitmap.height === 0 || bitmap.width * bitmap.height > MAX_PIXELS) return null;
		const { width, height } = fitted(bitmap.width, bitmap.height);
		const canvas = canvasOf(width, height);
		const ctx = canvas.getContext('2d') as CanvasRenderingContext2D | OffscreenCanvasRenderingContext2D | null;
		if (!ctx) return null;
		ctx.imageSmoothingQuality = 'high';
		ctx.drawImage(bitmap, 0, 0, width, height);
		const webp = await encode(canvas, 'image/webp');
		if (webp?.type === 'image/webp') return { blob: webp, type: 'image/webp', extension: 'webp', width, height };
		const solid = picture.type === 'image/jpeg' || !seeThrough(ctx, width, height);
		const other = await encode(canvas, solid ? 'image/jpeg' : 'image/png');
		if (other?.type === 'image/jpeg') return { blob: other, type: 'image/jpeg', extension: 'jpg', width, height };
		if (other?.type === 'image/png') return { blob: other, type: 'image/png', extension: 'png', width, height };
		return null;
	} catch {
		// not enough memory for it
		return null;
	} finally {
		bitmap.close();
	}
}
