/// <reference lib="webworker" />
import { parseNote } from './preview';

/*
 * Reads a long note's Markdown away from the page (docs/WEB.md §3): a note of 150 KB is parsed here, and the page
 * draws only the blocks in view.
 */
declare const self: DedicatedWorkerGlobalScope;

self.onmessage = (e: MessageEvent<{ id: number; body: string }>) => {
	const { id, body } = e.data;
	try {
		self.postMessage({ id, note: parseNote(body) });
	} catch (err) {
		self.postMessage({ id, error: String((err as Error)?.message ?? err) });
	}
};
