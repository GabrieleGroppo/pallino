<script lang="ts">
	import { HOME_FOLDERS, HOME_SECTION_LABELS } from '$lib/data/settings/HomeSections';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { phone } from '$lib/ui/phone.svelte';
	import { LOOKS, type HomeModel } from './useHome.svelte';

	/** Which parts of Home are there, one switch each; on a computer its folders too. Changed at once. */
	let { open, home, onclose }: { open: boolean; home: HomeModel; onclose: () => void } = $props();
</script>

{#snippet choice(label: string, detail: string, icon: string, colour: string, on: boolean, onchange: (on: boolean) => void)}
	<label>
		<span class="mark" style:color={colour}><Icon name={icon} size={23} /></span>
		<span class="what"><b>{label}</b><small>{detail}</small></span>
		<input class="toggle" type="checkbox" role="switch" aria-label={label} checked={on} onchange={(e) => onchange(e.currentTarget.checked)} />
	</label>
{/snippet}

<Dialog {open} label="Home shows" width={460} {onclose}>
	<div class="sheet">
		<h2>Home shows</h2>
		{#if !phone.current}{@render choice('Folders', 'Tasks, Notes and Spaces', 'folder', '#8a6a4f', home.folders, (on) => home.show(HOME_FOLDERS, on))}{/if}
		{#each HOME_SECTION_LABELS as { key, label, detail } (key)}
			{@render choice(label, detail, LOOKS[key].icon, LOOKS[key].colour, home.sections.includes(key), (on) => home.show(key, on))}
		{/each}
		{#if !phone.current}<button onclick={onclose}>Done</button>{/if}
	</div>
</Dialog>

<style>
	.sheet { padding: 24px 28px; }
	h2 { margin: 0 0 8px; font-size: 20px; font-weight: 600; }
	label { display: flex; align-items: center; gap: 14px; min-height: 60px; padding: 6px 4px; cursor: pointer; }
	.mark { flex: none; display: flex; }
	.what { flex: 1; display: grid; gap: 1px; }
	b { font-size: 15.5px; font-weight: 560; }
	small { color: var(--muted); font-size: 13px; }
	button {
		width: 100%;
		height: 46px;
		margin-top: 14px;
		border: 0;
		border-radius: 999px;
		background: var(--accent);
		color: var(--on-accent);
		font-size: 15px;
		font-weight: 500;
	}
	@media (max-width: 860px) {
		.sheet { padding: 2px 20px 20px; }
		label { min-height: 64px; }
	}
</style>
