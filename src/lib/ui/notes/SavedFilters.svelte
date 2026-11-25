<script lang="ts">
	import type { SavedNoteFilter } from '$lib/data/settings/SavedNoteFilters';
	import Chip from '$lib/ui/components/Chip.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';

	/**
	 * The filters kept (SavedFilters.kt): a click applies one, or takes it off. The one applied has a button that renames or
	 * deletes it; so do the others, with a right click or a long press. The + at the end, alone when none is kept, opens the
	 * sheet where one is made ([onnew]).
	 */
	let {
		saved,
		applied,
		onpick,
		onrename,
		ondelete,
		onnew
	}: {
		saved: SavedNoteFilter[];
		applied: SavedNoteFilter | null;
		onpick: (f: SavedNoteFilter) => void;
		onrename: (f: SavedNoteFilter) => void;
		ondelete: (f: SavedNoteFilter) => void;
		onnew: () => void;
	} = $props();

	let menu = $state.raw<{ of: SavedNoteFilter; x: number; y: number } | null>(null);
	let opener: HTMLElement | null = null;

	function openMenu(of: SavedNoteFilter, at: HTMLElement) {
		const box = at.getBoundingClientRect();
		opener = at;
		// under it, and not past the window's right side
		menu = { of, x: Math.max(8, Math.min(box.left, window.innerWidth - 200)), y: box.bottom + 6 };
	}
	function close() {
		menu = null;
		opener?.focus();
	}
	function pick(action: (f: SavedNoteFilter) => void) {
		const of = menu?.of;
		menu = null;
		if (of) action(of);
	}
	function focused(box: HTMLElement) {
		box.querySelector('button')?.focus();
	}
	function onkeydown(e: KeyboardEvent) {
		if (!menu) return;
		if (e.key === 'Escape') {
			e.preventDefault();
			e.stopPropagation();
			close();
		} else if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
			e.preventDefault();
			const rows = [...(e.currentTarget as HTMLElement).querySelectorAll('button')];
			rows[(rows.indexOf(document.activeElement as HTMLButtonElement) + 1) % rows.length]?.focus();
		}
	}
</script>

<div class="saved" role="group" aria-label="Saved filters">
	{#each saved as f (f.id)}
		{@const on = f.id === applied?.id}
		<!-- svelte-ignore a11y_no_static_element_interactions (the button beside it, once it is applied, does the same) -->
		<span
			class="filter"
			oncontextmenu={(e) => {
				e.preventDefault();
				openMenu(f, e.currentTarget);
			}}
		>
			<Chip pressed={on} icon="filters" onclick={() => onpick(f)}>{f.name}</Chip>
			{#if on}
				<button class="more" aria-label={`Rename or delete “${f.name}”`} title="Rename or delete" aria-haspopup="menu" onclick={(e) => openMenu(f, e.currentTarget)}>
					<Icon name="more" size={18} />
				</button>
			{/if}
		</span>
	{/each}
	<button class="new" class:alone={saved.length === 0} aria-label="New filter" title="New filter" onclick={onnew}>
		<Icon name="plus" size={18} />{#if saved.length === 0}New filter{/if}
	</button>
</div>

{#if menu}
	<!-- a click outside closes it, and does nothing to what is under it -->
	<button class="cover" aria-label="Close" tabindex="-1" onclick={close} oncontextmenu={(e) => e.preventDefault()}></button>
	<div class="menu" role="menu" tabindex="-1" aria-label={menu.of.name} style:left={`${menu.x}px`} style:top={`${menu.y}px`} use:focused {onkeydown}>
		<button role="menuitem" onclick={() => pick(onrename)}><Icon name="edit" size={18} />Rename</button>
		<button role="menuitem" class="danger" onclick={() => pick(ondelete)}><Icon name="trash" size={18} />Delete</button>
	</div>
{/if}

<style>
	.saved {
		display: flex;
		align-items: center;
		gap: 8px;
		flex: none;
	}
	.filter {
		display: flex;
		align-items: center;
		flex: none;
	}
	.more,
	.new {
		height: 36px;
		border: 0;
		border-radius: 999px;
		background: none;
		color: var(--frame-muted);
		display: flex;
		align-items: center;
		justify-content: center;
		gap: 6px;
		flex: none;
	}
	.more {
		width: 32px;
	}
	.new {
		min-width: 36px;
		font-size: 14.5px;
		font-weight: 500;
	}
	.new.alone {
		padding: 0 14px 0 10px;
	}
	.more:hover,
	.new:hover {
		background: var(--frame-hover);
		color: var(--frame-title);
	}
	.cover {
		position: fixed;
		inset: 0;
		z-index: 19;
		border: 0;
		background: none;
	}
	.menu {
		position: fixed;
		z-index: 20;
		min-width: 176px;
		padding: 6px;
		border-radius: 16px;
		background: var(--elevated);
		color: var(--text);
		box-shadow: var(--shadow-menu);
		display: flex;
		flex-direction: column;
	}
	.menu:focus {
		outline: none;
	}
	.menu button {
		display: flex;
		align-items: center;
		gap: 12px;
		min-height: 42px;
		padding: 0 12px;
		border: 0;
		border-radius: 11px;
		background: none;
		color: var(--text);
		font-size: 15px;
		text-align: left;
	}
	.menu button:hover,
	.menu button:focus-visible {
		background: var(--chip);
	}
	.menu .danger {
		color: var(--danger);
	}
	@media (max-width: 860px) {
		.more,
		.new {
			height: 40px;
			min-width: 40px;
			color: var(--frame-title);
		}
		.new {
			background: var(--frame-strong);
		}
		.menu button {
			min-height: 48px;
		}
	}
</style>
