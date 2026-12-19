<script lang="ts">
	import { onDestroy } from 'svelte';
	import type { DayParts } from '$lib/data/settings/AppSettings';
	import { activeCore } from '$lib/logic/add/activeCore.svelte';
	import { options, compare } from '$lib/logic/add/coreOptions';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';

	let { text, places, now, dayParts, onclose }: {
		text: string; places: string[]; now: number; dayParts: DayParts; onclose: () => void;
	} = $props();

	let busy = $state(false);
	let error = $state(false);
	let result = $state.raw<ReturnType<typeof compare> | null>(null);
	let closed = false;
	onDestroy(() => { closed = true; });
	const sample = $derived(text.trim() ? text : 'Call Ada tomorrow at 5pm !!! #work ~30m');

	async function run(choice?: (typeof options)[number]) {
		if (busy) return;
		busy = true;
		error = false;
		try {
			if (choice) {
				const core = await choice.load();
				if (closed) return;
				// Don't replace a working parser until the new one can read this draft.
				core.parse(sample, places, now, dayParts);
				activeCore.use(core);
				onclose();
			} else {
				const cores = await Promise.all(options.map((option) => option.load()));
				if (!closed) result = compare(cores, sample, places, now, dayParts);
			}
		} catch {
			error = true;
		} finally {
			busy = false;
		}
	}
</script>

<Dialog open label="Task core" {onclose} width={560}>
	<div class="chooser">
		<header>
			<h2>Task core</h2>
			<button class="close" aria-label="Close" onclick={onclose}><Icon name="close" size={20} /></button>
		</header>
		<p>Choose how this tab reads tasks, repeats and reminders. Reload to return to TypeScript.</p>
		{#if activeCore.failed}<p role="alert">{activeCore.failed} could not process a task. Switched back to TypeScript.</p>{/if}
		<div class="choices" role="group" aria-label="Parser">
			{#each options as option (option.name)}
				{@const selected = option.name === activeCore.current.name}
				<button class="choice" aria-pressed={selected} disabled={busy} onclick={() => run(option)}>
					{#if selected}<Icon name="check" size={16} />{/if}{option.name}
				</button>
			{/each}
		</div>
		<div class="sample">
			<div class="line"><strong>{text.trim() ? 'Your draft' : 'Example'}</strong>
				<button class="compare" disabled={busy} onclick={() => run()}>{busy ? 'Loading…' : 'Compare'}</button>
			</div>
			<div class="draft">{sample}</div>
		</div>
		{#if error}
			<p role="alert">Could not load or run the parser. Your draft and current core are unchanged.</p>
		{:else if result}
			<strong role="status">{result.differences ? result.differences + ' different fields' : 'Same result'}</strong>
			<div class="times">
				{#each result.times as item}
					<div><strong>{item.name}</strong> {item.ms.toFixed(3)} ms <small>× {item.n}</small></div>
				{/each}
			</div>
			<p>Average per parse, excluding download. Timings vary with browser load.</p>
			<table>
				<thead><tr><th>Field</th>{#each result.times as item}<th>{item.name}</th>{/each}</tr></thead>
				<tbody>
					{#each result.fields as row}
						{#if !row.same || ['Title', 'Day', 'Time', 'Next if on time', 'Explicit reminders at', 'Chips'].includes(row.field)}
							<tr class:different={!row.same}>
								<th>{row.field}</th>{#each row.values as value}<td>{value}</td>{/each}
							</tr>
						{/if}
					{/each}
				</tbody>
			</table>
		{:else}
			<p>Compare runs both parsers locally. It won’t save a task or change the active core.</p>
		{/if}
	</div>
</Dialog>

<style>
	.chooser { padding: 22px 24px; display: grid; gap: 12px; color: var(--text); overflow-wrap: anywhere; }
	header, .line, .choices, .times, button { display: flex; align-items: center; gap: 8px; }
	header, .line, .times { justify-content: space-between; }
	h2, p { margin: 0; }
	h2 { font: 600 23px var(--display-font); }
	p, small { color: var(--muted); font-size: 13px; }
	button { border: 0; border-radius: 999px; background: transparent; padding: 8px; justify-content: center; font-weight: 500; }
	.choices { flex-wrap: wrap; }
	.choice { flex: 1; background: var(--chip); min-height: 42px; }
	.choice[aria-pressed='true'], .compare { color: var(--on-accent); background: var(--accent); }
	.compare { padding: 8px 16px; }
	.close:hover { background: var(--chip); }
	.sample { border: 1px solid var(--line); padding: 12px 16px; border-radius: 16px; }
	.draft { margin-top: 6px; max-height: 6em; overflow-y: auto; white-space: pre-wrap; }
	.times { flex-wrap: wrap; font-variant-numeric: tabular-nums; }
	table { width: 100%; font-size: 13px; table-layout: fixed; border-collapse: collapse; }
	th, td { padding: 7px; border-bottom: 1px solid var(--line); vertical-align: top; text-align: left; }
	th:first-child { width: 23%; }
	.different, [role='alert'] { color: var(--danger); }
	@media (max-width: 480px) { .chooser { padding: 14px; } }
</style>
