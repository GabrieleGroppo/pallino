/**
 * Measures the rows of a virtual list together, as the page is about to be painted: a row measured as it is mounted
 * makes the browser lay the page out again for each one, and measured in the turn that drew them it makes that turn
 * wait for the layout. What the measures move is moved in the same frame. [measure] is the virtualizer's measureElement.
 */
export function measureLater(measure: (node: HTMLElement) => void): (node: HTMLElement) => void {
	let pending: HTMLElement[] = [];
	return (node) => {
		pending.push(node);
		if (pending.length > 1) return;
		requestAnimationFrame(() => {
			const batch = pending;
			pending = [];
			for (const n of batch) if (n.isConnected) measure(n);
		});
	};
}
