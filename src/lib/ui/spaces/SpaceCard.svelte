<script lang="ts">
	import type { Snippet } from 'svelte';
	import type { Project } from '$lib/data/projects/Project';
	import type { Person, Space } from '$lib/data/spaces/Space';
	import { grow } from '$lib/ui/components/grow';
	import Icon from '$lib/ui/components/Icon.svelte';
	import SpaceIcon from './SpaceIcon.svelte';
	import { PALETTES, PALETTE_NAMES, spaceStyle } from '$lib/ui/theme/palettes';
	import AddRow from './AddRow.svelte';
	import ProjectIconGrid from '$lib/ui/projects/ProjectIconGrid.svelte';
	import { projectIconName } from '$lib/ui/projects/projectIcons';

	/**
	 * A space in the list of Spaces: its name and how much is in it; open, everything of it, to change where it is
	 * written. A change that isn't taken (a name another has) leaves the field as it was.
	 */
	let {
		space,
		projects,
		open,
		ontoggle,
		locked = false,
		first,
		last,
		onsave,
		onmove,
		ondelete,
		onaddperson,
		oneditperson,
		onremoveperson,
		onaddproject,
		onrenameproject,
		onprojecticon,
		ondeleteproject,
		sharing
	}: {
		space: Space;
		projects: Project[];
		open: boolean;
		ontoggle: () => void;
		/** Another account's: its name, colour and what matters are its owner's, and it isn't deleted here. */
		locked?: boolean;
		first: boolean;
		last: boolean;
		onsave: (patch: Partial<Space>) => Promise<boolean>;
		onmove: (by: -1 | 1) => void;
		ondelete: () => void;
		onaddperson: (name: string) => void;
		oneditperson: (person: Person) => void;
		onremoveperson: (person: Person) => void;
		onaddproject: (name: string) => void;
		onrenameproject: (project: Project, name: string) => Promise<boolean>;
		/** A project given another icon ("" for none). */
		onprojecticon: (project: Project, icon: string) => void;
		ondeleteproject: (project: Project) => void;
		/** How it is shared, when it can be. */
		sharing?: Snippet;
	} = $props();

	const id = $derived(`space-${space.id}`);
	/** The project whose icons are shown, to pick another. */
	let picking = $state<string | null>(null);
	const many = (n: number, one: string, more: string) => `${n} ${n === 1 ? one : more}`;
	const summary = $derived(
		[many(projects.length, 'project', 'projects'), ...(space.people.length > 0 ? [many(space.people.length, 'person', 'people')] : [])].join(' · ')
	);
	const initial = (name: string) => [...name.trim()][0]?.toLocaleUpperCase() ?? '?';

	let prompt = $state('');
	$effect(() => {
		prompt = space.prompt;
	});

	/** A field's new words, or the ones it had when they aren't taken. */
	async function commit(field: HTMLInputElement, before: string, save: (typed: string) => Promise<boolean>) {
		if (field.value === before) return;
		if (!(await save(field.value))) field.value = before;
	}
	function enterCommits(e: KeyboardEvent) {
		if (e.key === 'Enter' && !e.isComposing) (e.currentTarget as HTMLInputElement).blur();
	}
</script>

<article class="space-card" class:open style={spaceStyle(space)} aria-label={space.name}>
	<h2>
		<button class="head" aria-expanded={open} aria-controls={id} onclick={ontoggle}>
			<SpaceIcon {space} size={36} />
			<span class="words"><span class="name">{space.name}</span><span class="sub">{summary}</span></span>
			<Icon name="chevronDown" size={22} />
		</button>
	</h2>

	{#if open}
		<div class="body" {id}>
			<label class="field"
				><span class="label">Name</span><input
					class="box"
					value={space.name}
					aria-label="Space name"
					disabled={locked}
					autocomplete="off"
					onkeydown={enterCommits}
					onchange={(e) => commit(e.currentTarget, space.name, (name) => onsave({ name }))}
				/></label
			>

			<div class="field">
				<span class="label">Colour</span>
				<div class="colours" role="radiogroup" aria-label="Colour" class:locked>
					{#each PALETTES as p, i (i)}
						<button
							role="radio"
							aria-checked={space.palette === i}
							aria-label={PALETTE_NAMES[i]}
							title={PALETTE_NAMES[i]}
							style:--dot={p.main}
							disabled={locked}
							onclick={() => onsave({ palette: i })}
						></button>
					{/each}
				</div>
			</div>

			<label class="field"
				><span class="label">What matters here</span><textarea
					class="box"
					rows="1"
					use:grow={prompt}
					bind:value={prompt}
					disabled={locked}
					placeholder="The thesis comes first. Exams matter in the weeks before them."
					onchange={() => prompt !== space.prompt && onsave({ prompt })}
				></textarea></label
			>

			{@render sharing?.()}

			<div class="lists">
				<div class="field" role="group" aria-label="Projects">
					<span class="label">Projects</span>
					<div class="list">
						{#each projects as p (p.id)}
							<div class="row">
								<button
									class="mark icon"
									aria-label={`Icon of ${p.name}`}
									title="Change the icon"
									aria-expanded={picking === p.id}
									onclick={() => (picking = picking === p.id ? null : p.id)}><Icon name={projectIconName(p.icon)} size={18} /></button
								>
								{#if picking === p.id}
									<div class="picker">
										<ProjectIconGrid
											name={p.name}
											icon={p.icon}
											onpick={(icon) => {
												picking = null;
												onprojecticon(p, icon);
											}}
											onclose={() => (picking = null)}
										/>
									</div>
								{/if}
								<input
									value={p.name}
									aria-label="Project name"
									autocomplete="off"
									onkeydown={enterCommits}
									onchange={(e) => commit(e.currentTarget, p.name, (name) => onrenameproject(p, name))}
								/>
								<button class="remove" aria-label={`Delete ${p.name}`} title="Delete" onclick={() => ondeleteproject(p)}><Icon name="close" size={16} /></button>
							</div>
						{/each}
						<AddRow label="Add a project" onadd={onaddproject} />
					</div>
				</div>

				<div class="field" role="group" aria-label="People">
					<span class="label">People</span>
					<div class="list">
						{#each space.people as p (p.name)}
							<div class="row">
								<button class="person" aria-label={`Edit ${p.name}`} onclick={() => oneditperson(p)}>
									<span class="mark"><span class="avatar">{initial(p.name)}</span></span>
									<span class="who"><span>{p.name}</span>{#if p.role}<span class="role">{p.role}</span>{/if}</span>
								</button>
								<button class="remove" aria-label={`Remove ${p.name}`} title="Remove" onclick={() => onremoveperson(p)}><Icon name="close" size={16} /></button>
							</div>
						{/each}
						<AddRow label="Add a person" onadd={onaddperson} />
					</div>
				</div>
			</div>

			<footer>
				<button class="move" aria-label="Move up" title="Move up" disabled={first} onclick={() => onmove(-1)}><Icon name="chevronUp" size={20} /></button>
				<button class="move" aria-label="Move down" title="Move down" disabled={last} onclick={() => onmove(1)}><Icon name="chevronDown" size={20} /></button>
				{#if !locked}
					<button class="delete" aria-label={`Delete ${space.name}`} disabled={first && last} onclick={ondelete}><Icon name="trash" size={18} />Delete space</button>
				{/if}
			</footer>
		</div>
	{/if}
</article>

<style>
	.space-card {
		border: 1px solid var(--line);
		border-radius: 22px;
		background: var(--surface);
		overflow: hidden;
	}
	h2 {
		margin: 0;
		font: inherit;
	}
	.head {
		width: 100%;
		display: flex;
		align-items: center;
		gap: 14px;
		padding: 13px 18px 13px 14px;
		border: 0;
		background: none;
		color: var(--text);
		text-align: left;
	}
	.head:hover {
		background: var(--chip);
	}
	.open .head {
		background: var(--tint-faint);
	}
	.head:focus-visible {
		outline-offset: -3px;
		border-radius: 20px;
	}
	.head :global(.ico) {
		color: var(--faint);
		transition: transform 0.18s ease;
	}
	.open .head :global(.ico) {
		transform: rotate(180deg);
	}
	.words {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
	}
	.name {
		font-size: 17px;
		font-weight: 700;
		line-height: 1.3;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.sub {
		font-size: 13.5px;
		color: var(--faint);
	}
	.body {
		display: flex;
		flex-direction: column;
		gap: 18px;
		padding: 18px;
	}
	.field {
		display: flex;
		flex-direction: column;
		gap: 7px;
		min-width: 0;
	}
	.label {
		font-size: 13px;
		color: var(--faint);
	}
	.box {
		width: 100%;
		border: 0;
		border-radius: 14px;
		padding: 11px 14px;
		background: var(--chip);
		color: var(--text);
		font-size: 15.5px;
		line-height: 1.45;
		outline: none;
	}
	.box:focus {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	.box:disabled {
		color: var(--muted);
	}
	textarea.box {
		display: block;
		resize: none;
		overflow: hidden;
		min-height: 46px;
	}
	/* one row, however narrow */
	.colours {
		display: grid;
		grid-template-columns: repeat(8, minmax(0, 36px));
		gap: 4px;
		margin: 0 -5px;
	}
	.colours.locked {
		opacity: 0.5;
	}
	/* the button is as large as a finger wants it, its dot smaller */
	.colours button {
		aspect-ratio: 1;
		border: 0;
		padding: 5px;
		border-radius: 50%;
		background: none;
	}
	.colours button::before {
		content: '';
		display: block;
		width: 100%;
		height: 100%;
		border-radius: 50%;
		background: var(--dot);
	}
	.colours button[aria-checked='true'] {
		box-shadow: inset 0 0 0 2px var(--text);
	}
	.lists {
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: 18px;
		align-items: start;
	}
	.list {
		border-radius: 16px;
		background: var(--chip);
		overflow: hidden;
	}
	.row {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		min-height: 44px;
		border-bottom: 1px solid var(--surface);
	}
	.mark {
		width: 44px;
		display: flex;
		justify-content: center;
		color: var(--ink);
		flex: none;
	}
	button.mark.icon {
		height: 40px;
		align-items: center;
		border: 0;
		border-radius: 12px;
		background: none;
		cursor: pointer;
	}
	button.mark.icon:hover,
	button.mark.icon[aria-expanded='true'] {
		background: color-mix(in srgb, var(--text) 8%, transparent);
	}
	/* under the project's row, the card being as tall as it needs (it clips what goes out of it) */
	.picker {
		order: 1;
		flex-basis: 100%;
		padding: 0 0 8px 4px;
	}
	.row input {
		flex: 1;
		min-width: 0;
		height: 44px;
		border: 0;
		padding: 0;
		background: none;
		outline: none;
		font-size: 15px;
		text-overflow: ellipsis;
	}
	.row:focus-within {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	.row:first-child:focus-within {
		border-radius: 16px 16px 0 0;
	}
	.person {
		flex: 1;
		min-width: 0;
		display: flex;
		align-items: center;
		min-height: 44px;
		padding: 5px 0;
		border: 0;
		background: none;
		color: var(--text);
		font-size: 15px;
		text-align: left;
	}
	.avatar {
		width: 26px;
		height: 26px;
		border-radius: 50%;
		background: var(--tint);
		color: var(--ink);
		display: flex;
		align-items: center;
		justify-content: center;
		font-size: 12.5px;
		font-weight: 700;
	}
	.who {
		min-width: 0;
		display: flex;
		flex-direction: column;
		line-height: 1.25;
	}
	.who span {
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.role {
		font-size: 13px;
		color: var(--faint);
	}
	.remove {
		width: 40px;
		height: 44px;
		border: 0;
		padding: 0;
		background: none;
		color: var(--faint);
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.remove:hover {
		color: var(--danger);
	}
	footer {
		display: flex;
		align-items: center;
		gap: 8px;
		padding-top: 16px;
		border-top: 1px solid var(--line);
	}
	.move {
		width: 42px;
		height: 42px;
		border: 0;
		border-radius: 50%;
		padding: 0;
		background: var(--chip);
		color: var(--text);
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.delete {
		margin-left: auto;
		height: 42px;
		padding: 0 16px;
		border: 0;
		border-radius: 999px;
		background: var(--chip);
		color: var(--danger);
		display: flex;
		align-items: center;
		gap: 8px;
		font-weight: 500;
		font-size: 15px;
	}
	.move:disabled,
	.delete:disabled {
		opacity: 0.4;
	}
	@media (max-width: 860px) {
		.box,
		.row input {
			font-size: 16px;
		}
		.lists {
			grid-template-columns: minmax(0, 1fr);
		}
		.row,
		.person {
			min-height: 48px;
		}
		.colours {
			grid-template-columns: repeat(8, minmax(0, 40px));
		}
	}
</style>
