/**
 * What a repository's observe…() gives, like the app's Kotlin Flow: a value now (once it is loaded) and again after
 * every change. Subscribing returns the function that stops it.
 */
export interface Flow<T> {
	subscribe(collector: (value: T) => void): () => void;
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

/** The first value of [flow]. */
export function first<T>(flow: Flow<T>): Promise<T> {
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
