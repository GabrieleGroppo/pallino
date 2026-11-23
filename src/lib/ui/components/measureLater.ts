/**
 * Measures the rows of a virtual list once they are all in the page. A row measured as it is mounted makes the
 * browser lay the page out again for each one (each row read after the one before was added); measured together,
 * after the whole batch, the page is laid out once. [measure] is the virtualizer's measureElement.
 */
export function measureLater(measure: (node: HTMLElement) => void): (node: HTMLElement) => void {
	let pending: HTMLElement[] = [];
	return (node) => {
		pending.push(node);
		if (pending.length > 1) return;
		queueMicrotask(() => {
			const batch = pending;
			pending = [];
			for (const n of batch) if (n.isConnected) measure(n);
		});
	};
}
