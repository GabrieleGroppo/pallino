<script lang="ts">
	import type { Snippet } from 'svelte';
	import type { Project } from '$lib/data/projects/Project';
	import type { Person, Space } from '$lib/data/spaces/Space';
	import { sectionHref } from '$lib/ui/navigation';
	import { grow } from '$lib/ui/components/grow';
	import Icon from '$lib/ui/components/Icon.svelte';
	import SpaceIcon from './SpaceIcon.svelte';
	import { PALETTES, PALETTE_NAMES, spaceStyle } from '$lib/ui/theme/palettes';
	import AddRow from './AddRow.svelte';
	import ProjectIconGrid from '$lib/ui/projects/ProjectIconGrid.svelte';
	import { projectIconName } from '$lib/ui/projects/projectIcons';

	let {
		space,
		projects,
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

	const scope = $derived({ space: space.id, project: null });
	/** The project whose icons are shown, to pick another. */
	let picking = $state<string | null>(null);
	const many = (n: number, one: string, more: string) => `${n} ${n === 1 ? one : more}`;
	const summary = $derived(
		[many(projects.length, 'project', 'projects'), ...(space.people.length > 0 ? [many(space.people.length, 'person', 'people')] : [])].join(' · ')
	);
	const initial = (name: string) => [...name.trim()][0]?.toLocaleUpperCase() ?? '?';

	let prompt = $derived(space.prompt);

	/** A field's new words, or the ones it had when they aren't taken. */
	async function commit(field: HTMLInputElement, before: string, save: (typed: string) => Promise<boolean>) {
		if (field.value === before) return;
		if (!(await save(field.value))) field.value = before;
	}
	function enterCommits(e: KeyboardEvent) {
		if (e.key === 'Enter' && !e.isComposing) (e.currentTarget as HTMLInputElement).blur();
	}
</script>

<article style={spaceStyle(space)} aria-label={space.name} data-space={space.id}>
	<header>
		<span class="symbol"><SpaceIcon {space} size={38} /></span>
		<div class="words">
			<h1>{space.name}</h1>
			<span class="sub">{summary}</span>
		</div>
		<nav aria-label="Open in this space">
			<a href={sectionHref('tasks', scope)}><Icon name="tasks" size={16} />Tasks</a>
			<a href={sectionHref('notes', scope)}><Icon name="notes" size={16} />Notes</a>
		</nav>
	</header>
	<div class="body">
		<div class="identity">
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
</article>

<style>
	header, nav, a {
		display: flex;
		align-items: center;
		gap: 8px;
	}
	header {
		gap: 18px;
		flex-wrap: wrap;
		border-bottom: 1px solid var(--line);
		padding-bottom: 24px;
	}
	.symbol {
		display: grid;
		place-items: center;
		width: 64px;
		height: 64px;
		border-radius: 16px;
		background: color-mix(in srgb, var(--main) 12%, var(--surface));
	}
	.words { flex: 1; min-width: min(55%, 190px); }
	h1 {
		font: 560 clamp(31px, 4vw, 46px)/1.07 var(--display-font);
		letter-spacing: -.038em;
		margin: 0 0 5px;
		overflow-wrap: anywhere;
	}
	.sub { font-size: 13px; color: var(--muted); }
	a {
		padding: 8px 12px;
		border: 1px solid var(--line);
		border-radius: 8px;
		background: var(--workspace-toolbar);
		font-size: 13px;
		font-weight: 550;
		color: var(--text);
		text-decoration: none;
	}
	a:hover { background: var(--tint-faint); color: var(--ink); }
	.body {
		display: flex;
		flex-direction: column;
		gap: 24px;
		padding-top: 24px;
	}
	.field {
		display: flex;
		flex-direction: column;
		gap: 7px;
		min-width: 0;
	}
	.label {
		font-size: 14px;
		font-weight: 600;
		color: var(--text);
	}
	.box {
		width: 100%;
		border: 0;
		border-radius: 9px;
		padding: 11px 14px;
		background: var(--workspace-toolbar);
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
		grid-template-columns: repeat(8, minmax(0, 40px));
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
	.identity, .lists {
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: 24px;
		align-items: start;
	}
	.list {
		border-radius: 10px;
		background: var(--workspace-toolbar);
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
		border-radius: 10px 10px 0 0;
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
		background: var(--workspace-toolbar);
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
		background: var(--workspace-toolbar);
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
		header { gap: 13px; padding-bottom: 18px; }
		.body { gap: 18px; padding-top: 18px; }
		.identity, .lists {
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
