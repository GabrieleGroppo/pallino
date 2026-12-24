<script lang="ts">
	import type { Snippet } from 'svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import SmallMenu from './SmallMenu.svelte';

	/**
	 * The filters of a list, in one place: the ones [kept] first, then the choices ([children]), which the list behind
	 * follows at once. What is chosen can be kept under a name.
	 */
	let {
		open,
		kept,
		on,
		suggested,
		show,
		onpick,
		onreset,
		onkeep,
		onrename,
		ondelete,
		onclose,
		children
	}: {
		open: boolean;
		kept: { id: string; name: string; on: boolean }[];
		/** Some are on. */
		on: boolean;
		/** What the ones on could be called. */
		suggested: string;
		/** "Show 12 tasks". */
		show: string;
		onpick: (id: string) => void;
		onreset: () => void;
		onkeep: (name: string) => void;
		onrename: (id: string, name: string) => void;
		ondelete: (id: string) => void;
		onclose: () => void;
		children: Snippet;
	} = $props();

	let naming = $state<{ id: string | null; name: string } | null>(null);
	let menu = $state<{ id: string; name: string; anchor: HTMLElement; keys: boolean } | null>(null);
	const taken = $derived(naming ? kept.some((k) => k.id !== naming!.id && k.name.toLowerCase() === naming!.name.trim().toLowerCase()) : false);
	// a new one takes the place of the one with its name; a renamed one can't
	const good = $derived(naming != null && naming.name.trim() !== '' && (!taken || naming.id == null));

	function close() {
		naming = menu = null;
		onclose();
	}

	function named(e: SubmitEvent) {
		e.preventDefault();
		if (!naming || !good) return;
		if (naming.id) onrename(naming.id, naming.name);
		else onkeep(naming.name);
		naming = null;
	}
</script>

<Dialog {open} label="Filters" onclose={close} width={560} radius={20}>
	<div class="filters">
		<header>
			<h2>Filters</h2>
			{#if on}<button class="text" onclick={onreset}>Reset</button>{/if}
			<button class="close" aria-label="Close" onclick={close}><Icon name="close" size={20} /></button>
		</header>
		<div class="body">
			{#if kept.length > 0}
				<div class="yours" role="group" aria-label="Yours">
					<h3>Yours</h3>
					{#each kept as k (k.id)}
						<span class="kept" class:on={k.on}>
							<button aria-pressed={k.on} aria-label={`Filter ${k.name}`} onclick={() => onpick(k.id)}>{k.name}</button>
							<button
								class="more"
								aria-label={`Rename or delete ${k.name}`}
								aria-haspopup="menu"
								aria-expanded={menu?.id === k.id}
								onclick={(e) => (menu = menu ? null : { id: k.id, name: k.name, anchor: e.currentTarget, keys: e.detail === 0 })}><Icon name="more" size={17} /></button
							>
						</span>
					{/each}
				</div>
			{/if}
			{@render children()}
		</div>
		{#if naming}
			<form onsubmit={named}>
				<!-- svelte-ignore a11y_autofocus (asked for with the button that was here) -->
				<input bind:value={naming.name} aria-label="The filter’s name" maxlength="60" autofocus onfocus={(e) => e.currentTarget.select()} />
				<button type="button" class="text" onclick={() => (naming = null)}>Cancel</button>
				<button class="text strong" disabled={!good}>Keep</button>
				{#if taken}<p>{naming.id ? 'Another filter has this name.' : 'It takes the place of the filter with this name.'}</p>{/if}
			</form>
		{:else}
			<footer>
				{#if on && !kept.some((k) => k.on)}<button class="text" onclick={() => (naming = { id: null, name: suggested })}><Icon name="plus" size={17} />Keep this filter</button>{/if}
				<button class="show" onclick={close}>{show}</button>
			</footer>
		{/if}
	</div>
	{#if menu}
		{@const { id, name } = menu}
		<SmallMenu
			anchor={menu.anchor}
			label={name}
			keys={menu.keys}
			choices={[
				{ label: 'Rename', icon: 'edit', onpick: () => ((naming = { id, name }), (menu = null)) },
				{ label: 'Delete', icon: 'trash', onpick: () => (ondelete(id), (menu = null)) }
			]}
			onclose={() => (menu = null)}
		/>
	{/if}
</Dialog>

<style>
	/* as Add: its name and buttons on a band, the choices under it, what is done with them at the end */
	.filters {
		display: flex;
		flex-direction: column;
		--pick: var(--accent);
		--on-pick: var(--on-accent);
	}
	header {
		padding: 16px 20px;
		background: var(--backdrop);
		display: flex;
		align-items: center;
		gap: 10px;
	}
	.body {
		padding: 20px 24px 4px;
		display: flex;
		flex-direction: column;
		gap: 18px;
	}
	h2 {
		flex: 1;
		margin: 0;
		font-size: 18px;
	}
	header .text {
		height: 42px;
		background: var(--neutral-container);
	}
	.close {
		width: 42px;
		height: 42px;
		border: 0;
		border-radius: 10px;
		background: var(--neutral-container);
		display: grid;
		place-items: center;
	}
	.text:hover {
		background: var(--chip);
	}
	.close:hover,
	header .text:hover {
		background: var(--handle);
	}
	.yours {
		display: flex;
		flex-wrap: wrap;
		gap: 7px;
	}
	h3 {
		flex: 0 0 100%;
		margin: 0;
		font-size: 13.5px;
		font-weight: 500;
		color: var(--muted);
	}
	.kept {
		height: 34px;
		border-radius: 9px;
		background: var(--chip);
		font-size: 14px;
		font-weight: 500;
		display: flex;
	}
	.kept.on {
		background: var(--accent);
		color: var(--on-accent);
	}
	.kept button {
		padding: 0 4px 0 15px;
		border: 0;
		border-radius: 9px;
		background: none;
		color: inherit;
		font: inherit;
	}
	.kept .more {
		width: 34px;
		padding: 0;
		display: grid;
		place-items: center;
		opacity: 0.75;
	}
	.kept .more:hover {
		opacity: 1;
	}
	form,
	footer {
		padding: 16px 24px 22px;
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 6px;
	}
	form input {
		flex: 1 1 200px;
		min-width: 0;
		height: 42px;
		padding: 0 16px;
		border: 0;
		border-radius: 12px;
		background: var(--chip);
		font-size: 15px;
	}
	form p {
		flex: 0 0 100%;
		margin: 0;
		font-size: 13.5px;
		color: var(--muted);
	}
	.text {
		height: 40px;
		padding: 0 14px;
		border: 0;
		border-radius: 10px;
		background: none;
		font-size: 14.5px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 7px;
	}
	.text:disabled {
		color: var(--faint);
	}
	.strong {
		font-weight: 700;
	}
	footer .text {
		margin-left: -14px;
	}
	.show {
		margin-left: auto;
		height: 46px;
		padding: 0 20px;
		border: 0;
		border-radius: 12px;
		background: var(--accent);
		color: var(--on-accent);
		font-size: 15px;
		font-weight: 600;
	}
	@media (max-width: 860px) {
		/* a sheet has no band */
		header {
			padding: 4px 20px 0;
			background: none;
		}
		.body {
			padding: 16px 20px 0;
		}
		form,
		footer {
			padding: 16px 20px;
		}
		.kept {
			height: 42px;
			font-size: 15px;
		}
		.kept .more {
			width: 42px;
		}
		.show {
			height: 48px;
		}
	}
</style>
