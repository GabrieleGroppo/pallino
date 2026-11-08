/// <reference lib="webworker" />
import { drawBlocks } from './preview';

/*
 * Reads a long note's Markdown away from the page (docs/WEB.md §3): a note of 150 KB is parsed here, and the page
 * only builds its nodes, a slice at a time.
 */
declare const self: DedicatedWorkerGlobalScope;

self.onmessage = (e: MessageEvent<{ id: number; body: string; skipLine: number | null }>) => {
	const { id, body, skipLine } = e.data;
	try {
		self.postMessage({ id, blocks: drawBlocks(body, skipLine) });
	} catch (err) {
		self.postMessage({ id, error: String((err as Error)?.message ?? err) });
	}
};
