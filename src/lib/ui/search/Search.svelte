<script lang="ts">
	import { untrack } from 'svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import type { Section } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import Found from './Found.svelte';

	/**
	 * Looking for something: over the page, or on a phone in its place. As it is typed, what there is like it; Enter opens
	 * the first one. The words of the last time are there, chosen, to be written over.
	 */
	let { open, section, onclose }: { open: boolean; section: Section | null; onclose: () => void } = $props();
	const { vm, search } = shell();

	let field = $state<HTMLInputElement>();
	const space = $derived(vm.pool.space(vm.place.space));
	const tag = $derived(vm.pool.tag(vm.place.tag));
	const here = $derived([space?.name, tag ? `#${tag.slug}` : null].filter(Boolean).join(' '));

	$effect(() => {
		if (open) return untrack(() => search.prepare());
	});

	function focusIn(node: HTMLInputElement) {
		node.focus();
		node.select();
	}
	const results = () => [...document.querySelectorAll<HTMLElement>('[data-found] [data-go]')];

	function onkeydown(e: KeyboardEvent) {
		if (e.isComposing || (e.key !== 'Enter' && e.key !== 'ArrowDown')) return;
		e.preventDefault();
		const first = results()[0];
		if (e.key === 'Enter') first?.click();
		else first?.focus();
	}
</script>

<Dialog {open} label="Search" {onclose} width={720} radius={20} full high>
	<div class="search">
		<div class="line">
			{#if phone.current}
				<button class="round" aria-label="Back" onclick={onclose}><Icon name="back" size={21} /></button>
			{:else}
				<Icon name="search" size={20} />
			{/if}
			<!-- svelte-ignore a11y_autofocus (asked for, to write in it) -->
			<input
				bind:this={field}
				bind:value={search.text}
				type="text"
				role="searchbox"
				aria-label="Search"
				placeholder="Tasks, notes, #projects, @people"
				autocomplete="off"
				spellcheck="false"
				enterkeyhint="search"
				autofocus
				use:focusIn
				{onkeydown}
			/>
			{#if search.text !== ''}
				<button
					class="round"
					aria-label="Clear"
					onclick={() => {
						search.text = '';
						field?.focus();
					}}><Icon name="close" size={19} /></button
				>
			{/if}
			{#if !phone.current}<button class="esc kbd" aria-label="Close" onclick={onclose}>Esc</button>{/if}
		</div>
		{#if search.narrow}
			<div class="where" role="group" aria-label="Where">
				<button class="pill" class:tinted={space} style={space ? spaceStyle(space) : undefined} aria-pressed={!search.everywhere} onclick={() => ((search.everywhere = false), field?.focus())}
					>{#if space}<SpaceIcon {space} size={15} />{/if}{here}</button
				>
				<button class="pill" aria-pressed={search.everywhere} onclick={() => ((search.everywhere = true), field?.focus())}>Everywhere</button>
			</div>
		{/if}
		{#if search.asking}<Found section={section ?? 'tasks'} onback={() => field?.focus()} />{/if}
	</div>
</Dialog>

<style>
	.search {
		display: flex;
		flex-direction: column;
		min-height: 0;
		max-height: min(720px, calc(100dvh - 120px));
	}
	.line {
		min-height: 60px;
		padding: 0 10px 0 20px;
		display: flex;
		align-items: center;
		gap: 12px;
		flex: none;
	}
	.line > :global(.ico) {
		color: var(--muted);
		flex: none;
	}
	input {
		flex: 1;
		min-width: 0;
		height: 60px;
		padding: 0;
		border: 0;
		background: none;
		color: var(--text);
		font-size: 18px;
		outline: none;
	}
	input::placeholder {
		color: var(--faint);
	}
	.round {
		width: 40px;
		height: 40px;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--muted);
		display: grid;
		place-items: center;
		flex: none;
	}
	.round:hover {
		background: var(--chip);
	}
	.esc {
		height: 28px;
		margin-right: 8px;
		padding: 0 9px;
		background: none;
	}
	.esc:hover {
		color: var(--text);
		background: var(--chip);
	}
	.where {
		padding: 0 20px 12px;
		display: flex;
		gap: 6px;
		flex: none;
	}
	.where .pill {
		gap: 7px;
	}
	.tinted[aria-pressed='true'] {
		background: var(--tint);
		color: var(--ink);
	}
	@media (max-width: 860px) {
		.search {
			max-height: 100%;
			padding-top: var(--safe-top);
		}
		.line {
			padding: 0 8px 0 6px;
			gap: 6px;
			border-bottom: 1px solid var(--line);
		}
		.round {
			width: 44px;
			height: 44px;
			color: var(--text);
		}
		.where {
			padding: 10px 14px 4px;
		}
	}
</style>
