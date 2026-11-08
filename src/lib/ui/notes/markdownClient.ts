import { drawBlocks, type DrawnBlock } from '$lib/logic/notes/preview';
import MarkdownWorker from '$lib/logic/notes/markdown.worker?worker';

/**
 * Up to this size a note is read on the page (a few milliseconds); beyond, in the markdown worker, so that opening a
 * note of 150 KB never blocks the page.
 */
export const WORKER_THRESHOLD = 16 * 1024;

let worker: Worker | null = null;
let nextId = 1;
const pending = new Map<number, { resolve: (b: DrawnBlock[]) => void; reject: (e: Error) => void }>();

function markdownWorker(): Worker {
	if (worker) return worker;
	worker = new MarkdownWorker();
	worker.onmessage = (e: MessageEvent<{ id: number; blocks?: DrawnBlock[]; error?: string }>) => {
		const p = pending.get(e.data.id);
		if (!p) return;
		pending.delete(e.data.id);
		if (e.data.blocks) p.resolve(e.data.blocks);
		else p.reject(new Error(e.data.error));
	};
	return worker;
}

/** The blocks of [body] ready to draw: now for a short note, from the worker for a long one. */
export function readBlocks(body: string, skipLine: number | null): DrawnBlock[] | Promise<DrawnBlock[]> {
	if (body.length <= WORKER_THRESHOLD) return drawBlocks(body, skipLine);
	const id = nextId++;
	return new Promise((resolve, reject) => {
		pending.set(id, { resolve, reject });
		markdownWorker().postMessage({ id, body, skipLine });
	});
}
