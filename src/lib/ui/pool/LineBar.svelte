<script lang="ts">
	import { tick } from 'svelte';
	import { goto } from '$app/navigation';
	import { EVERYWHERE } from '$lib/logic/pool/Pool';
	import { previewOf } from '$lib/logic/pool/labels';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { placeHref, type Section } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import LineField from './LineField.svelte';
	import NewTask from './NewTask.svelte';
	import SmallMenu from './SmallMenu.svelte';
	import Suggestions from './Suggestions.svelte';

	/**
	 * The one line, at the top of the lists: what is written on it is looked for as it is typed (Found). Its + makes it what
	 * the page is of: a task, on the surface that opens in the line's place with the same words, or a note.
	 */
	let { section }: { section: Section } = $props();

	const { vm, line, newNote } = shell();
	const notes = $derived(section === 'notes');
	const adding = $derived(line.adding && !notes);
	const space = $derived(vm.pool.space(line.place.space));
	const tag = $derived(vm.pool.tag(line.place.tag));
	const hint = $derived(notes ? 'Find a note or a task' : tag ? `Write or find in #${tag.slug}` : space ? `Write or find in ${space.name}` : 'Write, or find anything');
	const many = $derived(vm.pool.spaces.length > 1);
	/** What the words will be, once they are a task. */
	const will = $derived(!line.writing || notes || !line.task || !line.target || line.opens ? '' : previewOf(line.task, line.target, vm.today, many) || 'No date');

	let field = $state<HTMLTextAreaElement>();
	let box = $state<HTMLDivElement>();
	let spaces = $state<{ anchor: HTMLElement; keys: boolean } | null>(null);

	const make = () => (notes ? newNote(line.text.trim()) : line.open());

	function enter() {
		if (line.openNamed()) return;
		if (!notes) return line.open();
		// what is looked for: the first thing found
		document.querySelector<HTMLElement>('[data-found] [data-go]')?.click();
	}

	/** The surface closed: its words are on the line again, and so is the cursor when there are any. */
	async function close() {
		line.adding = false;
		await tick();
		if (line.writing && !phone.current) field?.focus();
	}

	function go(to: string | null) {
		spaces = null;
		void goto(placeHref(section, { ...EVERYWHERE, space: to as typeof line.place.space }));
	}
</script>

<svelte:window
	onpointerdown={(e) => {
		const t = e.target as Element;
		// its menus are over the page, not in it; a toast's Undo is of what was just added
		if (adding && !phone.current && !box?.contains(t) && !t.closest('[role="menu"], .toasts')) line.adding = false;
	}}
/>

<div class="bar" data-line>
	{#if adding && !phone.current}
		<div
			class="surface"
			bind:this={box}
			role="presentation"
			onkeydown={(e) => {
				if (e.key !== 'Escape' || e.defaultPrevented) return;
				e.preventDefault();
				e.stopPropagation();
				void close();
			}}
		>
			<NewTask />
		</div>
	{:else}
		<div class="row">
			{#if phone.current && many}
				<button
					type="button"
					class="spaces"
					class:tinted={space}
					style={space ? spaceStyle(space) : undefined}
					aria-label={`Space: ${space?.name ?? 'All spaces'}`}
					aria-haspopup="menu"
					aria-expanded={spaces != null}
					onclick={(e) => (spaces = spaces ? null : { anchor: e.currentTarget, keys: e.detail === 0 })}
				>
					{#if space}<SpaceIcon {space} size={24} />{:else}<Icon name="layers" size={22} />{/if}
				</button>
			{/if}
			<div class="line-box" role="presentation" onclick={(e) => e.target === e.currentTarget && field?.focus()}>
				<LineField
					bind:el={field}
					value={line.text}
					marks={notes ? [] : line.line.marks}
					label={hint}
					{hint}
					size={17}
					maxRows={3}
					onwrite={(t) => line.write(notes ? t.replace(/\s*\n\s*/g, ' ') : t)}
					onenter={enter}
					onkeydown={(e) => {
						if (e.key === 'Escape') {
							e.preventDefault();
							e.stopPropagation();
							if (line.writing) line.clear();
							else field?.blur();
						} else if (e.key === 'ArrowDown' && line.writing) {
							const first = document.querySelector<HTMLElement>('[data-found] [data-go]');
							if (!first) return;
							e.preventDefault();
							first.focus();
						}
					}}
				/>
				{#if line.writing}
					<button class="clear" aria-label="Clear" title="Clear (Esc)" onclick={() => (line.clear(), field?.focus())}><Icon name="close" size={18} /></button>
				{:else if !phone.current}
					<span class="kbd" aria-hidden="true">/</span>
				{/if}
				{#if !phone.current || line.writing}
					<button
						class="make"
						aria-label={notes ? 'New note' : 'New task'}
						title={notes ? 'New note (N)' : 'New task (N)'}
						onclick={make}><Icon name="plus" size={20} strokeWidth={2.4} /></button
					>
				{/if}
			</div>
		</div>
		{#if line.typed.length > 0}<div class="typed"><Suggestions onback={() => field?.focus()} /></div>{/if}
		{#if will && line.target}
			<p class="will" role="status" style={spaceStyle(line.target.space)}>
				<SpaceIcon space={line.target.space} size={14} /><span>{will}</span>
				{#if !phone.current}<span class="kbd" aria-hidden="true">Enter</span><span class="does">to make it a task</span>{/if}
			</p>
		{/if}
	{/if}
</div>

{#if phone.current}
	<Dialog open={adding} label="New task" onclose={() => (line.adding = false)}>
		<NewTask />
	</Dialog>
{/if}

{#if spaces}
	<SmallMenu
		anchor={spaces.anchor}
		label="Spaces"
		keys={spaces.keys}
		choices={[
			{ label: 'All spaces', icon: 'layers', on: space == null, onpick: () => go(null) },
			...vm.pool.spaces.map((s) => ({ label: s.name, space: s, on: s.id === space?.id, onpick: () => go(s.id) }))
		]}
		onclose={() => (spaces = null)}
	/>
{/if}

<style>
	.bar {
		position: relative;
		flex: none;
	}
	.row {
		display: flex;
		align-items: flex-start;
		gap: 8px;
	}
	.line-box {
		flex: 1;
		min-width: 0;
		min-height: 48px;
		padding: 5px 5px 5px 20px;
		border: 1.5px solid var(--outline);
		border-radius: 25px;
		background: var(--elevated);
		display: flex;
		align-items: center;
		gap: 6px;
		cursor: text;
	}
	.line-box:focus-within {
		border-color: var(--text);
	}
	.kbd {
		flex: none;
	}
	.clear,
	.make {
		width: 36px;
		height: 36px;
		border: 0;
		border-radius: 50%;
		display: grid;
		place-items: center;
		flex: none;
		align-self: flex-end;
	}
	.clear {
		background: none;
		color: var(--muted);
	}
	.clear:hover {
		background: var(--chip);
	}
	.make {
		background: var(--accent);
		color: var(--on-accent);
	}
	/* as the line, grown: the words stay where they were */
	.surface {
		border: 1.5px solid var(--text);
		border-radius: 25px;
		background: var(--elevated);
		box-shadow: var(--shadow-float);
		animation: open 0.14s ease-out;
	}
	@keyframes open {
		from {
			opacity: 0.4;
			transform: translateY(-3px);
		}
	}
	.typed {
		padding: 10px 0 0 20px;
	}
	.will {
		display: flex;
		align-items: center;
		gap: 8px;
		margin: 9px 0 0;
		padding: 0 21px;
		color: var(--muted);
		font-size: 14px;
		font-weight: 500;
		min-width: 0;
	}
	.will > span:first-of-type {
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.will .kbd {
		margin-left: auto;
	}
	.does {
		color: var(--faint);
		font-weight: 400;
		flex: none;
	}
	.spaces {
		width: 48px;
		height: 48px;
		border: 1.5px solid var(--outline);
		border-radius: 50%;
		background: var(--elevated);
		display: grid;
		place-items: center;
		flex: none;
	}
	.spaces.tinted {
		border-color: var(--main);
		background: var(--tint);
	}
	@media (max-width: 860px) {
		.clear,
		.make {
			width: 38px;
			height: 38px;
			margin: -1px 0;
		}
		.typed {
			padding-left: 0;
		}
		.will {
			padding: 0 8px;
		}
		.will > span:first-of-type {
			white-space: normal;
		}
	}
</style>
