/** The dialogs open, the last one on top: what isn't in it can't be seen or clicked. */
class TopDialog {
	private open = $state.raw<HTMLDialogElement[]>([]);
	current = $derived(this.open.at(-1) ?? null);

	put(el: HTMLDialogElement) {
		this.open = [...this.open.filter((x) => x !== el), el];
	}
	take(el: HTMLDialogElement) {
		if (this.open.includes(el)) this.open = this.open.filter((x) => x !== el);
	}
}

export const topDialog = new TopDialog();
