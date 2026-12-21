<script lang="ts">
	import { goto } from '$app/navigation';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import type { Section } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import FolderGlyph from './FolderGlyph.svelte';
	import { goTo } from './places';
	import PlaceTile from './PlaceTile.svelte';

	/**
	 * A phone's way to any folder (ui/workspace/WorkspaceBar.kt, GoToFolderSheet): Pallino's places as tiles, the user's
	 * folders in their space's colour, filtered by what is typed. The keyboard waits for a tap on the field: most of the
	 * time a tile or a folder is what is wanted; [typing] (Alt L) has it there at once.
	 */
	let { open, section, typing = false, onclose }: { open: boolean; section?: Section; typing?: boolean; onclose: () => void } = $props();
	const { vm } = shell();

	let query = $state('');
	$effect(() => {
		if (open) query = '';
	});
	const found = $derived(goTo(vm.uiState.spaces, section, query));

	function go(href: string) {
		onclose();
		void goto(href);
	}
</script>

{#snippet places()}
	{#if found.places.length}
		<h2>Pallino</h2>
		<ul class="places">
			{#each found.places as p (p.path)}
				<li><button aria-label={p.path} onclick={() => go(p.href)}><PlaceTile place={p} size={30} /><span>{p.name || '~'}</span></button></li>
			{/each}
		</ul>
	{/if}
{/snippet}

{#snippet own()}
	{#if found.own.length}
		<h2>Your folders</h2>
		<ul>
			{#each found.own as f (f.path)}
				<li>
					<button class="folder-row" class:inside={f.icon} style={spaceStyle(f.space)} aria-label={f.path} onclick={() => go(f.href)}>
						<FolderGlyph space={f.icon ? undefined : f.space} icon={f.icon ?? ''} />
						<strong>{f.name}</strong><small>{f.parent}</small>
					</button>
				</li>
			{/each}
		</ul>
	{/if}
{/snippet}

<Dialog {open} label="Go to folder" {onclose}>
	<form
		onsubmit={(e) => {
			e.preventDefault();
			if (found.best) go(found.best.href);
			else if (query.trim()) go(`/search?q=${encodeURIComponent(query.trim())}`);
		}}
	>
		<span aria-hidden="true">~/</span>
		<!-- svelte-ignore a11y_autofocus -->
		<input bind:value={query} autofocus={typing} aria-label="Folder path" placeholder="Go to folder…" autocomplete="off" autocapitalize="off" spellcheck="false" enterkeyhint="go" />
	</form>
	<div class="found">
		<!-- what Enter opens is at the top -->
		{#if found.best && 'space' in found.best}{@render own()}{@render places()}{:else}{@render places()}{@render own()}{/if}
		{#if !found.best}
			<p>No folder by that name.</p>
			<button class="words" onclick={() => go(`/search?q=${encodeURIComponent(query.trim())}`)}><Icon name="search" size={18} />Search “{query.trim()}”</button>
		{/if}
	</div>
</Dialog>

<style>
	form {
		position: sticky;
		top: 0;
		z-index: 2;
		display: flex;
		align-items: center;
		height: 50px;
		margin: 0 20px;
		padding: 0 16px;
		border: 1px solid var(--outline);
		border-radius: 14px;
		background: var(--surface);
		/* what scrolls under it isn't seen beside it */
		box-shadow: 0 0 0 6px var(--elevated);
		font: 18px var(--code-font);
		color: var(--muted);
	}
	form:focus-within { border-color: var(--text); }
	input {
		flex: 1;
		min-width: 0;
		height: 100%;
		padding: 0 0 0 2px;
		border: 0;
		outline: none;
		background: none;
		color: var(--text);
	}
	.found { min-height: min(430px, 48dvh); padding: 6px 20px 18px; }
	h2 { margin: 12px 0 4px; color: var(--muted); font-size: 13px; font-weight: 700; }
	ul { margin: 0; padding: 0; list-style: none; }
	.places { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); margin-inline: -6px; }
	button {
		width: 100%;
		border: 0;
		border-radius: 12px;
		background: none;
		color: var(--text);
	}
	button:active { background: var(--chip); }
	.places button {
		display: grid;
		justify-items: center;
		align-content: center;
		gap: 4px;
		height: 62px;
		padding: 0;
		font: 11.5px var(--code-font);
		letter-spacing: -.02em;
	}
	.folder-row {
		--glyph: 24px;
		display: flex;
		align-items: center;
		gap: 12px;
		height: 44px;
		padding: 0 4px 0 2px;
		text-align: left;
	}
	.folder-row.inside { padding-left: 24px; }
	strong { flex: 1; min-width: 5ch; color: var(--ink); font-size: 15px; font-weight: 600; }
	small { flex: 0 1 auto; color: var(--muted); font: 11.5px var(--code-font); letter-spacing: -.02em; }
	strong, small { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
	p { margin: 16px 0 10px; color: var(--muted); font-size: 14px; }
	.words {
		display: flex;
		align-items: center;
		gap: 10px;
		width: auto;
		max-width: 100%;
		min-height: 44px;
		padding: 0 16px;
		background: var(--chip);
		font-size: 15px;
		font-weight: 500;
		overflow-wrap: anywhere;
		text-align: left;
	}
</style>
