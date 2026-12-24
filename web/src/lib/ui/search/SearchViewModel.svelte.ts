import type { AppContainer } from '$lib/app/AppContainer';
import { clockOf } from '$lib/logic/pool/labels';
import { EVERYWHERE, type PoolPlace } from '$lib/logic/pool/Pool';
import { PoolLine, tagKey } from '$lib/logic/pool/PoolLine';
import type { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';

/** What is looked for: words, a "#project", an "@person", or a day. It only looks: nothing is made of what is written. */
export class SearchViewModel {
	/** They stay for the next time, until the page is closed. */
	text = $state('');
	/** Everywhere, not only in the space or the project shown. */
	everywhere = $state(false);

	private line = $derived.by(() => new PoolLine(this.text, this.app.clock.now(), this.vm.settings.dayParts));
	/** Something narrower than everything is shown, to look in. */
	narrow = $derived.by(() => this.vm.place.space != null || this.vm.place.tag != null);
	place: PoolPlace = $derived.by(() => (this.everywhere ? EVERYWHERE : this.vm.place));
	found = $derived.by(() => this.vm.pool.find(this.line, this.place));
	/** A "#" alone asks for the projects, an "@" alone for the people. */
	private sign = $derived(this.text.trim());
	projects = $derived.by(() => (this.sign === '#' || this.sign === '&' ? this.vm.pool.tagsIn(this.place) : this.found.tags));
	people = $derived.by(() =>
		this.sign === '@' ? [...new Set(this.vm.pool.spaces.filter((s) => this.place.space == null || s.id === this.place.space).flatMap((s) => s.people.map((p) => p.name)))] : []
	);
	/** The start of the name of the project looked in; null for any. */
	project = $derived(this.line.name == null ? null : tagKey(this.line.name));
	asking = $derived(this.sign !== '');
	/** For a person, or a day: tasks only, as notes have neither. */
	tasksOnly = $derived(this.line.who != null || (this.found.words.length === 0 && this.project == null));

	constructor(
		private readonly app: AppContainer,
		private readonly vm: ShellViewModel
	) {}

	private steps = 0;

	/**
	 * What the first letter would wait for (reading a line for the first time, the words of every task), done a bit at a
	 * time when the page has nothing else to do; what is done already takes no time.
	 */
	prepare() {
		const run = ++this.steps;
		const { pool, settings } = this.vm;
		const first = [() => void new PoolLine('a', this.app.clock.now(), settings.dayParts), () => void clockOf('1:00 PM')];
		let at: number | null = 0;
		const step = () => {
			if (run !== this.steps) return;
			const next = first.shift();
			if (next) next();
			else at = pool.readWords(at!, 8);
			if (at != null) whenIdle(step);
		};
		whenIdle(step);
	}
}

const whenIdle = (step: () => void) => ('requestIdleCallback' in window ? requestIdleCallback(step, { timeout: 500 }) : setTimeout(step, 20));
