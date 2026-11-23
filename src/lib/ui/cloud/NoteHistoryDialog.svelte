<script lang="ts">
	import { errorText } from '$lib/data/account/CloudAccount';
	import type { NoteVersion } from '$lib/data/notes/remote/VersionsApi';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import { shell } from '$lib/ui/context';

	/**
	 * The earlier texts of a note, as Pallino Cloud keeps them (the app's History): what another device overwrote, or
	 * what lost against a later change. Asked for when it opens; putting one back makes it the note's text, everywhere.
	 */
	let { noteId, open, onclose }: { noteId: string; open: boolean; onclose: () => void } = $props();
	const { app, toast } = shell();

	let versions = $state<NoteVersion[] | null>(null);
	let shown = $state<NoteVersion | null>(null);
	let error = $state<string | null>(null);
	let restoring = $state(false);

	$effect(() => {
		if (!open) return;
		versions = null;
		shown = null;
		error = null;
		void app.cloud.versions(noteId).then((r) => {
			if (r.ok) versions = r.value;
			else error = errorText(r.error);
		});
	});

	async function show(v: NoteVersion) {
		const r = await app.cloud.version(noteId, v.id);
		if (r.ok) shown = r.value;
		else toast(errorText(r.error));
	}

	async function restore(v: NoteVersion) {
		restoring = true;
		const r = await app.cloud.restoreVersion(noteId, v.id);
		restoring = false;
		if (r.ok) {
			toast('That text is the note’s again');
			onclose();
		} else toast(errorText(r.error));
	}

	const when = (iso: string) => new Date(iso).toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' });
	const why = (v: NoteVersion) => (v.reason === 'lost' ? 'came later than a newer text' : 'replaced');
</script>

<Dialog {open} label="History of the note" {onclose} width={640}>
	<div class="box">
		<h2>History</h2>
		{#if error}
			<p class="error">{error}</p>
		{:else if versions == null}
			<p class="faint">Asking Pallino Cloud…</p>
		{:else if versions.length === 0}
			<p class="faint">No earlier texts: nobody has written over this note yet.</p>
		{:else if shown}
			<p class="faint">{shown.author.name || 'Someone'} · written {when(shown.textUpdatedAt)} · {why(shown)} {when(shown.savedAt)}</p>
			<h3>{shown.title || 'Untitled'}</h3>
			<pre>{shown.body}</pre>
			<div class="end">
				<button class="small" onclick={() => (shown = null)}>Back</button>
				<button class="small primary" disabled={restoring} onclick={() => restore(shown!)}>Put this text back</button>
			</div>
		{:else}
			<ul>
				{#each versions as v (v.id)}
					<li>
						<button class="row" onclick={() => show(v)}>
							<span class="title">{v.title || 'Untitled'}</span>
							<span class="faint">{v.author.name || 'Someone'} · {when(v.textUpdatedAt)} · {why(v)} · {Math.max(1, Math.round(v.bytes / 1024))} KB</span>
						</button>
					</li>
				{/each}
			</ul>
		{/if}
		{#if !shown}<div class="end"><button class="small" onclick={onclose}>Close</button></div>{/if}
	</div>
</Dialog>

<style>
	.box {
		display: flex;
		flex-direction: column;
		gap: 12px;
	}
	h2,
	h3 {
		margin: 0;
	}
	h2 {
		font-size: 18px;
	}
	h3 {
		font-size: 16px;
	}
	p {
		margin: 0;
	}
	.faint {
		color: var(--faint);
		font-size: 13px;
	}
	.error {
		color: var(--danger);
	}
	ul {
		list-style: none;
		margin: 0;
		padding: 0;
		display: flex;
		flex-direction: column;
		gap: 4px;
		max-height: 50vh;
		overflow-y: auto;
	}
	.row {
		width: 100%;
		text-align: left;
		border: 0;
		background: none;
		border-radius: 12px;
		padding: 8px 10px;
		display: flex;
		flex-direction: column;
		gap: 2px;
	}
	.row:hover {
		background: var(--chip);
	}
	.title {
		font-weight: 500;
		font-size: 15px;
	}
	pre {
		margin: 0;
		max-height: 45vh;
		overflow: auto;
		white-space: pre-wrap;
		font: inherit;
		font-size: 14px;
		background: var(--backdrop);
		border-radius: 12px;
		padding: 12px;
	}
	.end {
		display: flex;
		justify-content: flex-end;
		gap: 8px;
	}
	.small {
		height: 34px;
		padding: 0 14px;
		border-radius: 999px;
		border: 1px solid var(--line);
		background: var(--surface);
		font-weight: 500;
		color: var(--text);
	}
	.primary {
		background: var(--accent);
		border-color: var(--accent);
		color: var(--on-accent);
	}
</style>
