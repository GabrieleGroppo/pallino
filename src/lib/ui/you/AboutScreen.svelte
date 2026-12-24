<script lang="ts">
	import { shell } from '$lib/ui/context';
	import Page from '$lib/ui/shell/Page.svelte';

	/** About Pallino (PallinoInfoSheet.kt): the version, and how much is kept here. */
	const { vm, notesList } = shell();
	const notes = notesList();
	const count = (n: number, one: string, more = `${one}s`) => `${n} ${n === 1 ? one : more}`;
	const kept = $derived([
		`Tasks: ${vm.stats.toDo} open, ${vm.stats.done} completed`,
`${count(notes.all.length - notes.archived.length - notes.templates.length, 'note')}, ${notes.archived.length} archived, ${count(notes.templates.length, 'template')}`,
		`${count(vm.pool.spaces.length, 'space')}, ${count(vm.pool.projects.length, 'project')}`
	]);
</script>

<Page title="About" crumbs={[{ label: 'you', href: '/you' }, { label: 'about' }]}>
	<div class="name">
		<img src="/icons/logo.svg" alt="" width="52" height="52" />
		<div>
			<h2>Pallino</h2>
			<p>Version {__APP_VERSION__}</p>
		</div>
	</div>
	<section aria-labelledby="kept">
		<h2 id="kept">Your data on this device</h2>
		{#each kept as line (line)}<p>{line}</p>{/each}
	</section>
</Page>

<style>
	.name {
		display: flex;
		align-items: center;
		gap: 16px;
	}
	.name h2 {
		margin: 0;
		font-size: 24px;
		line-height: 30px;
		font-weight: 700;
	}
	h2 {
		margin: 0 0 6px;
		font-size: 18px;
		font-weight: 600;
	}
	p {
		margin: 0;
		line-height: 26px;
		color: var(--muted);
	}
</style>
