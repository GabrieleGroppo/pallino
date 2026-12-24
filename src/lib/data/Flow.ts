/**
 * What a repository's observe…() gives, like the app's Kotlin Flow: a value now (once it is loaded) and again after
 * every change. Subscribing returns the function that stops it.
 */
export interface Flow<T> {
	subscribe(collector: (value: T) => void): () => void;
	/** The value once every change already made is in it, where the one emitted last may be from before. */
	current?(): Promise<T>;
}

/** A flow made of others: [combine] runs whenever any of them has a new value, once all have one. */
export function combine<A, B, R>(a: Flow<A>, b: Flow<B>, f: (a: A, b: B) => R): Flow<R> {
	return {
		subscribe(collector) {
			let va: A | undefined;
			let vb: B | undefined;
			let ha = false;
			let hb = false;
			const emit = () => {
				if (ha && hb) collector(f(va as A, vb as B));
			};
			const ua = a.subscribe((v) => {
				va = v;
				ha = true;
				emit();
			});
			const ub = b.subscribe((v) => {
				vb = v;
				hb = true;
				emit();
			});
			return () => {
				ua();
				ub();
			};
		}
	};
}

/** [flow] with each of its values made another by [f]. */
export function mapped<A, B>(flow: Flow<A>, f: (a: A) => B): Flow<B> {
	return {
		subscribe: (collector) => flow.subscribe((v) => collector(f(v))),
		current: async () => f(await first(flow))
	};
}

/** The value of [flow] now, with the changes already made: a change that starts from it loses none. */
export function first<T>(flow: Flow<T>): Promise<T> {
	if (flow.current) return flow.current();
	return new Promise((resolve) => {
		let stop: (() => void) | null = null;
		let done = false;
		stop = flow.subscribe((v) => {
			if (done) return;
			done = true;
			resolve(v);
			queueMicrotask(() => stop?.());
		});
		if (done) queueMicrotask(() => stop?.());
	});
}

/** A value that changes, as a flow: the app's MutableStateFlow. A new value equal to the old (by [same]) isn't emitted. */
export class StateFlow<T> implements Flow<T> {
	private readonly collectors = new Set<(v: T) => void>();

	constructor(
		private held: T,
		private readonly same: (a: T, b: T) => boolean = (a, b) => a === b
	) {}

	get value(): T {
		return this.held;
	}

	set value(next: T) {
		if (this.same(this.held, next)) return;
		this.held = next;
		for (const c of [...this.collectors]) c(next);
	}

	subscribe(collector: (value: T) => void): () => void {
		this.collectors.add(collector);
		collector(this.held);
		return () => {
			this.collectors.delete(collector);
		};
	}
}
