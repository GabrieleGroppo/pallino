<script lang="ts">
	import type { Snippet } from 'svelte';
	import type { Project } from '$lib/data/projects/Project';
	import type { Person, Space } from '$lib/data/spaces/Space';
	import { grow } from '$lib/ui/components/grow';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import AddRow from './AddRow.svelte';
	import LookPicker from './LookPicker.svelte';
	import ProjectIconGrid from '$lib/ui/projects/ProjectIconGrid.svelte';
	import { projectIconName } from '$lib/ui/projects/projectIcons';

	let {
		space,
		others,
		projects,
		locked = false,
		look = 'free',
		only,
		onsave,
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
		/** The other spaces: their colours are taken. */
		others: Space[];
		projects: Project[];
		/** Another account's: its name and what matters are its owner's, and it isn't deleted here. */
		locked?: boolean;
		/** Whose its colour and shape are to choose: free, only for this account ('mine'), or its owner's ('theirs'). */
		look?: 'free' | 'mine' | 'theirs';
		/** The only space: it isn't deleted. */
		only: boolean;
		onsave: (patch: Partial<Space>) => Promise<boolean>;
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

	/** The project whose icons are shown, to pick another. */
	let picking = $state<string | null>(null);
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
			<span class="label">Colour and shape</span>
			<LookPicker value={space.palette} {others} disabled={look === 'theirs'} onpick={(palette) => void onsave({ palette })} />
			{#if look === 'mine'}<p class="help">Only you see your choice.</p>{:else if look === 'theirs'}<p class="help">Its owner chooses it: your Pallino Cloud doesn’t let everyone choose their own yet.</p>{/if}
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

	{#if !locked}
		<footer>
			<button class="delete" aria-label={`Delete ${space.name}`} disabled={only} onclick={ondelete}><Icon name="trash" size={18} />Delete space</button>
		</footer>
	{/if}
</article>

<style>
	article {
		display: flex;
		flex-direction: column;
		gap: 26px;
	}
	.help {
		margin: 0;
		font-size: 13.5px;
		color: var(--muted);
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
	.identity, .lists {
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: 24px;
		align-items: start;
	}
	.list {
		border-radius: 10px;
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
	.delete:disabled {
		opacity: 0.4;
	}
	@media (max-width: 860px) {
		.box,
		.row input {
			font-size: 16px;
		}
		article {
			gap: 20px;
		}
		.identity, .lists {
			grid-template-columns: minmax(0, 1fr);
		}
		.row,
		.person {
			min-height: 48px;
		}
	}
</style>
