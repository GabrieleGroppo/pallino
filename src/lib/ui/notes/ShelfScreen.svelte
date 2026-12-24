<script lang="ts">
	import { goto } from '$app/navigation';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import { PoolLine } from '$lib/logic/pool/PoolLine';
	import { shell } from '$lib/ui/context';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { noteHref } from '$lib/ui/navigation';
	import Page from '$lib/ui/shell/Page.svelte';
	import NoteRow from './NoteRow.svelte';

	/** The notes put away: the archive, or the templates new ones are made from. */
	let { shelf }: { shelf: 'archive' | 'templates' } = $props();
	const { app, vm, toast, notesList } = shell();
	const list = notesList();
	const notes = $derived(shelf === 'archive' ? list.archived : list.templates);

	async function use(template: NoteHeader) {
		const note = await app.notes.useTemplate(template.id);
		if (!note) return;
		toast('Note created from template');
		await goto(noteHref(note.id, { edit: '1' }));
	}
	/** An empty template, opened to be written: named after its text, as any note. */
	async function make() {
		const space = vm.pool.targetOf(new PoolLine('', app.clock.now(), vm.settings.dayParts), vm.place, null, vm.settings.currentSpace)?.space.id;
		if (space == null) return;
		const template = await app.notes.add({ space, title: '', body: '', pinned: false, projectId: null, type: 'template', archived: false });
		await goto(noteHref(template.id, { edit: '1' }));
	}
	async function putBack(note: NoteHeader) {
		await app.notes.archive(note.id, false);
		toast('Back among the notes', () => void app.notes.archive(note.id, true));
	}
</script>

{#snippet newTemplate()}
	<button class="pill" onclick={() => void make()}><Icon name="plus" size={17} />New template</button>
{/snippet}

<Page
	title={shelf === 'archive' ? 'Archive' : 'Templates'}
	crumbs={[{ label: 'you', href: '/you' }, { label: shelf }]}
	actions={shelf === 'templates' ? newTemplate : undefined}
	said={list.loaded && notes.length > 0 ? `${notes.length} ${notes.length === 1 ? 'note' : 'notes'}` : ''}
>
	{#if notes.length > 0}
		<ul>
			{#each notes as { note, projects } (note.id)}
				<li>
					<NoteRow {note} space={vm.pool.space(note.space)} {projects} today={vm.today} />
					{#if shelf === 'archive'}
						<button class="pill" onclick={() => void putBack(note)}>Put back</button>
					{:else}
						<button class="pill" onclick={() => void use(note)}>Use it</button>
					{/if}
				</li>
			{/each}
		</ul>
	{:else if list.loaded}
		<div class="nothing-here">
			<p>{shelf === 'archive' ? 'Nothing archived. A note’s ⋯ has Archive.' : 'No templates yet. Write one here, and start new notes from it.'}</p>
		</div>
	{/if}
</Page>

<style>
	ul {
		list-style: none;
		margin: 0 -10px;
		padding: 0;
	}
	li {
		display: flex;
		align-items: center;
		gap: 8px;
	}
	li > :global(.row) {
		flex: 1;
		min-width: 0;
	}
</style>
