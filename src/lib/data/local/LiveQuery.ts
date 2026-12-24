import type { Flow } from '$lib/data/Flow';
import type { ChangeHint } from './protocol';
import type { Database } from './Database';

/**
 * A query that runs again when one of its [tables] is written (the equivalent of a Room DAO's Flow). A burst of
 * writes reloads once; with [patch], a write that says which rows it changed reloads those rows alone (typing in a
 * note doesn't read every note again). It keeps its last value, so a screen that comes back has it at once.
 */
export class LiveQuery<T> implements Flow<T> {
	private value: T | undefined;
	private loaded = false;
	private readonly collectors = new Set<(v: T) => void>();
	private stopListening: (() => void) | null = null;
	private running: Promise<void> | null = null;
	private dirty = false;
	private pendingHints: ChangeHint[] | null = null;
	private fullReload = false;

	/**
	 * [keep]: the query stays loaded and listening when nobody watches it, for the next screen (the shared ones). A query
	 * made for one screen (one note, one filter) passes false: it stops when its last collector goes.
	 */
	constructor(
		private readonly db: Database,
		private readonly tables: string[],
		private readonly load: () => Promise<T>,
		private readonly patch?: (current: T, hints: ChangeHint[]) => Promise<T | null>,
		private readonly keep = true
	) {}

	subscribe(collector: (value: T) => void): () => void {
		this.collectors.add(collector);
		if (!this.stopListening) {
			this.stopListening = this.db.onChange((tables, hints) => this.changed(tables, hints));
			// a query that stopped listening may have missed a change: it reads again
			if (!this.keep) this.loaded = false;
			if (!this.loaded) this.refresh(true);
		}
		if (this.loaded) collector(this.value as T);
		return () => {
			this.collectors.delete(collector);
			this.rest();
		};
	}

	/** The value as it is now, loading it the first time. */
	async current(): Promise<T> {
		if (!this.stopListening) {
			this.stopListening = this.db.onChange((tables, hints) => this.changed(tables, hints));
			if (!this.keep) this.loaded = false;
		}
		if (!this.loaded && !this.running) this.refresh(true);
		while (this.running) await this.running;
		const value = this.value as T;
		this.rest();
		return value;
	}

	/** A query of one screen listens only as long as somebody watches it. */
	private rest() {
		if (this.keep || this.collectors.size > 0 || !this.stopListening) return;
		this.stopListening();
		this.stopListening = null;
	}

	private changed(tables: Set<string>, hints: ChangeHint[] | undefined) {
		if (!this.tables.some((t) => tables.has(t))) return;
		const relevant = hints?.filter((h) => this.tables.includes(h.table));
		// a hint covers the change only when every table this query reads that was written has one
		const covered = !!this.patch && !!relevant && this.tables.filter((t) => tables.has(t)).every((t) => relevant.some((h) => h.table === t));
		if (covered && !this.fullReload) (this.pendingHints ??= []).push(...relevant!);
		else {
			this.fullReload = true;
			this.pendingHints = null;
		}
		this.refresh(false);
	}

	private refresh(full: boolean) {
		if (full) this.fullReload = true;
		if (this.running) {
			this.dirty = true;
			return;
		}
		this.running = (async () => {
			do {
				this.dirty = false;
				const hints = this.pendingHints;
				const doFull = this.fullReload || !this.loaded || !hints;
				this.pendingHints = null;
				this.fullReload = false;
				try {
					let next: T | null = null;
					if (!doFull && this.patch) next = await this.patch(this.value as T, hints!);
					if (next == null) next = await this.load();
					this.value = next;
					this.loaded = true;
				} catch (e) {
					console.error('Pallino: a query failed', e);
				}
				for (const c of this.collectors) c(this.value as T);
			} while (this.dirty);
			this.running = null;
		})();
	}
}
