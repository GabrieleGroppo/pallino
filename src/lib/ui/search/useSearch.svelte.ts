import { onDestroy } from 'svelte';
import { goto } from '$app/navigation';
import type { Task } from '$lib/data/tasks/Task';
import { readSearch, searchResults, searchTasks, searchesNotes, type NoteHit, type SearchResults } from '$lib/logic/search/Search';
import { shell } from '$lib/ui/context';
import { ALL, noteHref, taskHref } from '$lib/ui/navigation';

/** How long after the last key the search runs: typing never waits for it. */
const WAIT_MS = 100;
/** The results shown of each kind. */
const SHOWN = 40;

export type Hit = { kind: 'task'; task: Task } | { kind: 'note'; note: NoteHit };

/**
 * The search of the bar on a computer and of its page on a phone: the answers to [query] in the types and the space
 * chosen, and the last searches. Called as a component starts. [onresults]: other answers are shown; [onleave]: one of
 * them is about to be opened, once it is done.
 */
export function useSearch({ query, onresults, onleave }: { query: () => string; onresults?: () => void; onleave?: () => void | Promise<void> }) {
	const { app, vm } = shell();

	// the last three searches, as on the phone (the setting recentSearches, in the backups too)
	let recent = $state.raw<string[]>([]);
	const stopValues = app.settings.observeValues().subscribe((v) => {
		try {
			const list = JSON.parse(v.recentSearches ?? '[]');
			recent = Array.isArray(list) ? list.filter((x): x is string => typeof x === 'string').slice(0, 3) : [];
		} catch {
			recent = [];
		}
	});
	onDestroy(stopValues);

	/** [q] at the top of the recent searches, once, three at most. */
	function remember(q: string) {
		const cleaned = q.trim();
		if (cleaned === '') return;
		const next = [cleaned, ...recent.filter((r) => r.toLowerCase() !== cleaned.toLowerCase())].slice(0, 3);
		if (JSON.stringify(next) !== JSON.stringify(recent)) void app.settings.setValues({ recentSearches: JSON.stringify(next) });
	}
	$effect(() => {
		const q = query();
		if (!q.trim()) return;
		const pause = setTimeout(() => remember(q), 1500);
		return () => clearTimeout(pause);
	});

	let tasks = $state.raw<Task[]>([]);
	onDestroy(app.tasks.observeTasks().subscribe((v) => (tasks = v)));
	let results = $state.raw<SearchResults | null>(null);
	let active = $state(0);
	const spaces = $derived(vm.uiState.spaces.map((r) => r.space));
	const spaceChoice = $derived(spaces.length > 1 && spaces.some((sp) => sp.id === vm.searchSpace) ? vm.searchSpace : null);

	// Enter can start the pending lookup immediately. Ignore old worker replies after typing or changing mode.
	let lookup: (() => Promise<void>) | undefined;
	let first = true;
	$effect(() => {
		const q = readSearch(query(), vm.searchType, spaceChoice, spaces, app.clock.today());
		const all = tasks;
		let pending: Promise<void> | undefined;
		async function run() {
			const notes: NoteHit[] = searchesNotes(q) ? await app.notes.search(q.words, q.space, SHOWN) : [];
			if (lookup === start) {
				results = searchResults(q, searchTasks(q, all).slice(0, SHOWN), notes);
				active = 0;
				onresults?.();
			}
		}
		const start = () => (pending ??= run());
		lookup = start;
		const timer = setTimeout(start, first ? 0 : WAIT_MS);
		first = false;
		return () => {
			clearTimeout(timer);
			lookup = undefined;
		};
	});

	const hits = $derived.by<Hit[]>(() => {
		if (!results) return [];
		const out: Hit[] = [];
		if (results.showTasks) for (const t of results.taskMatches) out.push({ kind: 'task', task: t });
		if (results.showNotes) for (const n of results.noteMatches) out.push({ kind: 'note', note: n });
		return out;
	});

	async function go(hit: Hit | undefined) {
		if (!hit) return;
		remember(query());
		await onleave?.();
		if (hit.kind === 'task') void goto(taskHref(ALL, hit.task.id));
		else void goto(noteHref(hit.note.id));
	}

	return {
		get recent() {
			return recent;
		},
		get results() {
			return results;
		},
		get hits() {
			return hits;
		},
		get spaces() {
			return spaces;
		},
		get spaceChoice() {
			return spaceChoice;
		},
		/** The result Enter opens. */
		get active() {
			return active;
		},
		set active(i: number) {
			active = i;
		},
		spaceOf: (id: string) => spaces.find((s) => s.id === id),
		go,
		/** Enter: the result chosen among the answers to what is written now, even typed a moment ago. */
		async enter() {
			const current = lookup;
			await current?.();
			if (current && current === lookup) await go(hits[active]);
		}
	};
}
