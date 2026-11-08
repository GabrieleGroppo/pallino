import { parseHead, parseNote, type ParsedNote } from '$lib/logic/notes/preview';
import MarkdownWorker from '$lib/logic/notes/markdown.worker?worker';

/**
 * Up to this size a note is read on the page (a few milliseconds); beyond, its start is read on the page for the
 * first screen and the whole text in the markdown worker, so that opening a note of 150 KB never blocks the page.
 */
export const WORKER_THRESHOLD = 12 * 1024;

let worker: Worker | null = null;
let nextId = 1;
const pending = new Map<number, { resolve: (n: ParsedNote) => void; reject: (e: Error) => void }>();

function markdownWorker(): Worker {
	if (worker) return worker;
	worker = new MarkdownWorker();
	worker.onmessage = (e: MessageEvent<{ id: number; note?: ParsedNote; error?: string }>) => {
		const p = pending.get(e.data.id);
		if (!p) return;
		pending.delete(e.data.id);
		if (e.data.note) p.resolve(e.data.note);
		else p.reject(new Error(e.data.error));
	};
	return worker;
}

/** A note read for drawing: all of it now when it is short; its start now and the rest later when it is long. */
export function readNote(body: string): { now: ParsedNote; later: Promise<ParsedNote> | null } {
	if (body.length <= WORKER_THRESHOLD) return { now: parseNote(body), later: null };
	const id = nextId++;
	const later = new Promise<ParsedNote>((resolve, reject) => {
		pending.set(id, { resolve, reject });
		markdownWorker().postMessage({ id, body });
	});
	return { now: parseHead(body), later };
}
