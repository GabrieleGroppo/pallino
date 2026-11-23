/** A field of as many lines as what is written in it takes: the rows grow with the words, and go with them. */
export function grow(node: HTMLTextAreaElement, text: string) {
	const fit = () => {
		node.style.height = 'auto';
		node.style.height = `${node.scrollHeight}px`;
	};
	const raf = requestAnimationFrame(fit);
	// a narrower field (a phone turned) has more lines
	let width = 0;
	const watch = new ResizeObserver(() => {
		if (node.clientWidth === width) return;
		width = node.clientWidth;
		fit();
	});
	watch.observe(node);
	void text;
	return {
		update() {
			// the value comes into the field with the same change
			requestAnimationFrame(fit);
		},
		destroy() {
			cancelAnimationFrame(raf);
			watch.disconnect();
		}
	};
}
