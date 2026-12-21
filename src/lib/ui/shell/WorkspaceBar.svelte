<script lang="ts">
	import { tick, type Snippet } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { Crumb } from './crumbs';
	import FolderInput from './FolderInput.svelte';
	import PhonePath from './PhonePath.svelte';
	import { pullDown } from './pullDown';
	import type { Space } from '$lib/data/spaces/Space';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import SearchInput from '$lib/ui/search/SearchInput.svelte';
	import { shell } from '$lib/ui/context';
	import { keptView, sectionHref, spacesHref, type Scope, type Section } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import { projectIconName } from '$lib/ui/projects/projectIcons';

	let { section = 'notes', scope, library, title, onback, actions, utility, phoneBar }: {
		section?: Section | 'home';
		scope: Scope;
		library?: 'Archive' | 'Templates';
		title?: string;
		onback?: () => void;
		actions?: Snippet;
		utility?: string;
		/** On a phone, a bar of the page's own in place of the path: a note's (PhoneNoteBar). */
		phoneBar?: Snippet<[{ folder: Crumb; space: Space | null; label: string }]>;
	} = $props();

	const { vm } = shell();
	const space = $derived(vm.uiState.spaces.find((row) => row.space.id === scope.space));
	const project = $derived(space?.projects.find((item) => item.id === scope.project));
	const folder = $derived(project?.name ?? (space && scope.inbox ? 'Loose' : undefined));
	const extra = $derived(section === 'tasks' ? keptView(page.url) : {});
	const crumbs = $derived<Crumb[]>([
		{ kind: 'root', name: '~', href: '/home' },
		...(utility ? [{ kind: 'place' as const, name: utility, href: page.url.pathname }] : []),
		...(utility === 'spaces' && space ? [{ kind: 'space' as const, name: space.space.name, href: spacesHref(space.space.id), space: space.space }] : []),
		...(section === 'home' ? [] : [{ kind: 'place' as const, name: section === 'tasks' ? 'Tasks' : 'Notes', href: sectionHref(section, undefined, extra) },
			...(space ? [{ kind: 'space' as const, name: space.space.name, href: sectionHref(section, { space: space.space.id, project: null }, extra), space: space.space }] : []),
			...(folder ? [{ kind: 'folder' as const, name: folder, href: sectionHref(section, scope, extra), icon: project ? projectIconName(project.icon) : 'inbox' }] : []),
			...(library ? [{ kind: 'library' as const, name: library, href: sectionHref('notes', scope, { [library === 'Archive' ? 'archived' : 'templates']: '1' }), icon: library === 'Archive' ? 'archive' : 'template' }] : []),
			...(title ? [{ kind: 'title' as const, name: title, href: '' }] : [])
		])
	]);
	const label = $derived(utility === 'spaces' ? 'Space path' : section === 'tasks' ? 'Task path' : section === 'home' ? 'Home path' : 'Note path');
	const parent = $derived(crumbs.at(-2));
	const sibling = $derived(section === 'notes' ? 'tasks' : 'notes');
	const current = $derived(crumbs.slice(0, 2 + Number(!!space) + Number(!!folder))
		.map(({ name }, i) => i === 1 ? name.toLowerCase() : name).join('/') + '/');
	type Mode = 'folders' | 'search';
	let mode = $state<Mode | null>(null);
	let folderDraft = $state('');
	let searchDraft = $state('');
	let path = $state<HTMLElement>();
	const alternative = $derived(mode === 'search' ? 'Folders' : 'Search');
	let editButton = $state<HTMLButtonElement>();
	let trail = $state<HTMLOListElement>();
	let width = $state(0);

	$effect(() => {
		// Keep the end of a long path visible.
		if (trail && width && crumbs.length) trail.scrollLeft = trail.scrollWidth;
	});

	// ---- a phone: the folders are a sheet, the search a page of its own ----
	let going = $state(false);
	/** The sheet asked for with the keyboard (a narrow window) has the cursor in its field at once. */
	let typing = $state(false);
	/** Loaded once a phone's page is there: a computer never needs it. */
	let GoToFolderSheet = $state<typeof import('./GoToFolderSheet.svelte').default | null>(null);
	$effect(() => {
		if (phone.current) {
			mode = null;
			void import('./GoToFolderSheet.svelte').then((m) => (GoToFolderSheet = m.default));
		} else going = false;
	});
	function openFolders() {
		typing = false;
		going = true;
	}
	/** In the page this bar is over: what a pull down on it opens the folders of; not of a note, which is read and written. */
	let pathBar = $state<HTMLElement>();
	$effect(() => {
		const main = pathBar?.closest<HTMLElement>('.main');
		if (main && vm.uiState.settings.pullForPath) return pullDown(main, openFolders);
	});

	async function finish(restoreFocus: boolean) {
		mode = null;
		if (restoreFocus) {
			await tick();
			editButton?.focus({ preventScroll: true });
		}
	}

	function show(next: Mode) {
		if (phone.current) {
			if (next === 'search') return void goto('/search');
			typing = true;
			going = true;
			return;
		}
		if (!mode) {
			folderDraft = current;
			searchDraft = '';
		}
		mode = next;
	}

	function toggle() {
		show(mode === 'search' ? 'folders' : 'search');
	}

	function outside(e: Event) {
		if (mode && e.target instanceof Node && !path?.contains(e.target)) void finish(false);
	}

	function barKey(e: KeyboardEvent) {
		if (!mode || e.isComposing) return;
		e.stopPropagation();
		if (e.key === 'Escape') {
			e.preventDefault();
			void finish(true);
		} else if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
			e.preventDefault();
			show('search');
		} else if (e.key === 'Tab' && !e.shiftKey && e.target instanceof HTMLInputElement) {
			e.preventDefault();
			toggle();
		}
	}

	function shortcut(e: KeyboardEvent) {
		if (e.defaultPrevented || e.isComposing || mode || document.querySelector('dialog[open]')) return;
		if (e.ctrlKey || e.metaKey) {
			if (e.key.toLowerCase() !== 'k' || e.shiftKey || e.altKey) return;
			e.preventDefault();
			show('search');
			return;
		}
		if (e.target instanceof Element && e.target.closest('input, textarea, select, [contenteditable=true], .cm-editor')) return;
		if (e.altKey && !e.shiftKey) {
			if (e.key === 'ArrowUp' && parent) {
				e.preventDefault();
				void goto(parent.href);
			} else if (e.code === 'KeyL') {
				e.preventDefault();
				show('folders');
			}
		} else if (!e.altKey && (e.key === '/' || (e.key === 'Tab' && !e.shiftKey && e.target === document.body))) {
			// Tab searches only from a page with nothing focused: from a button it goes on to the next one, as anywhere
			e.preventDefault();
			show('search');
		}
	}
</script>

<svelte:window onkeydown={shortcut} onpointerdown={outside} onfocusin={outside} />

{#if phone.current}
	{#if phoneBar}
		{@render phoneBar({ folder: parent!, space: space?.space ?? null, label })}
	{:else}
		<!-- the page's title, where the page has none of its own -->
		<PhonePath bind:bar={pathBar} {crumbs} space={space?.space ?? null} {label} heading={section !== 'home' || utility === 'trash' || (utility === 'spaces' && !space)}
			ongo={openFolders} />
	{/if}
	{#if GoToFolderSheet}<GoToFolderSheet open={going} {typing} section={section === 'home' ? undefined : section} onclose={() => (going = false)} />{/if}
{:else}
<header class="path-bar">
	<div class="leading">
		{#if section === 'home' && !utility}
			<span class="brand"><img src="/icons/logo.svg" alt="" width="27" height="27" />Pallino</span>
		{:else}
			<a href="/home" class="brand" title="Home"><img src="/icons/logo.svg" alt="" width="27" height="27" />Pallino</a>
		{/if}
		{#if onback}
			<button class="nav-button back" aria-label="Back to notes" title="Back (Esc)" onclick={onback}><Icon name="back" size={19} /></button>
		{/if}

		{#if parent}
			<a href={parent.href} class="nav-button" aria-label="Up one level" title={`Up to ${parent.name === '~' ? 'Home' : parent.name} (Alt ↑)`}><Icon name="send" size={18} /></a>
		{/if}
	</div>
	<!-- svelte-ignore a11y_no_noninteractive_element_interactions (keys from the inputs and filters) -->
	<nav class="path" bind:this={path} onkeydown={barKey} aria-label={label}>
		{#if mode}
			{#if mode === 'folders'}
				<FolderInput bind:query={folderDraft} {section} {scope} {library} onclose={() => finish(false)}
					onsearch={(words) => { searchDraft = words; show('search'); }} />
			{:else}
				<span class="prompt" aria-hidden="true">&gt;</span>
				<SearchInput bind:query={searchDraft} onclose={() => finish(false)} />
			{/if}
			<button class="nav-button switch" aria-label={`Switch to ${alternative.toLowerCase()}`} onmousedown={(e) => e.preventDefault()} onclick={toggle}>
				<kbd>Tab</kbd>{alternative}
			</button>
			<button class="nav-button" aria-label="Close bar" onmousedown={(e) => e.preventDefault()} onclick={() => finish(true)}><Icon name="close" size={17} /></button>
		{:else}
			<ol bind:this={trail} bind:clientWidth={width}>
				{#each crumbs as crumb, index}
					{@const last = index === crumbs.length - 1}
					<li class:root={index === 0} class:section={index === 1}>
						{#if index > 0}<span class="divider" aria-hidden="true">/</span>{/if}
						{#if index === 2 && space}<SpaceIcon space={space.space} size={16} />{/if}
						{#if last}
							<span class="segment" aria-current="location" title={index ? crumb.name : 'Home'}>{crumb.name}</span>
						{:else}
							<a class="segment" href={crumb.href} aria-label={index ? crumb.name : 'Home'} title={index ? crumb.name : 'Home'}>{crumb.name}</a>
						{/if}
					</li>
				{/each}
			</ol>
			<button bind:this={editButton} class="edit" aria-label="Go to folder" title="Go to folder (Alt L)" onclick={() => show('folders')}>
				{#if !title}<span class="divider" aria-hidden="true">/</span>{/if}
				{#if section === 'home' && !utility}<span class="hint">Go to folder…</span>{/if}
				<Icon name="edit" size={15} />
			</button>
		{/if}
	</nav>
	<div class="actions">
		{#if section !== 'home'}
			<a class="nav-button sibling" href={sectionHref(sibling, scope)} aria-label={sibling === 'tasks' ? 'Tasks' : 'Notes'} title={`Open ${sibling} in ${folder ?? space?.space.name ?? 'all spaces'}`}>
				<Icon name={sibling} size={17} /><span>{sibling === 'tasks' ? 'Tasks' : 'Notes'}</span>
			</a>
		{/if}
		<button class="nav-button search" aria-label="Search" title="Search (Tab or Ctrl K)" onclick={() => show('search')}>
			<Icon name="search" size={18} />
		</button>
		{@render actions?.()}
		<a href="/profile" class="avatar" aria-label="Profile & settings" title={`${vm.uiState.userName} · Profile & settings`}
			aria-current={page.url.pathname === '/profile' ? 'page' : undefined}>
			{#if vm.uiState.initials}{vm.uiState.initials}{:else}<Icon name="person" size={17} />{/if}
		</a>
	</div>
</header>
{/if}

<style>
	.path-bar {
		flex: none;
		min-width: 0;
		display: grid;
		grid-template-columns: minmax(max-content, 1fr) minmax(0, 680px) minmax(max-content, 1fr);
		align-items: center;
		gap: 8px;
		min-height: 60px;
		padding: 8px 20px;
		background: var(--workspace-toolbar);
		color: var(--text);
		border-bottom: 1px solid var(--line);
	}
	.path, ol, li, .leading, .actions, .brand, .edit {
		display: flex;
		align-items: center;
	}
	.brand {
		gap: 9px;
		padding: 3px 8px 3px 4px;
		margin-right: auto;
		border-radius: 8px;
		color: inherit;
		font-size: 15px;
		font-weight: 670;
		letter-spacing: -.025em;
		text-decoration: none;
	}
	.leading, .actions { gap: 4px; }
	.leading { width: 100%; }
	.actions { justify-self: end; }
	.path {
		min-width: 0;
		position: relative;
		height: 38px;
		background: var(--surface);
		border: 1px solid var(--line);
		border-radius: 10px;
		box-shadow: 0 1px 2px #241d1707;
	}
	.path:focus-within { border-color: var(--muted); }
	.switch { font-size: 12px; }
	kbd { font: 11px var(--code-font); padding: 2px 4px; border-radius: 4px; border: 1px solid var(--line); }
	.path :global(.suggestions) {
		position: absolute; z-index: 20; top: calc(100% + 6px); left: -1px; right: -1px;
		background: var(--elevated); border: 1px solid var(--line); padding: 5px;
		border-radius: 10px; box-shadow: 0 8px 26px #241d1721;
		max-height: min(55dvh, 460px); overflow-y: auto; overscroll-behavior: contain;
	}
	ol {
		min-width: 0;
		list-style: none;
		margin: 0;
		padding: 3px 0 3px 5px;
		overflow-x: auto;
		scrollbar-width: none;
	}
	li { flex: none; gap: 3px; color: var(--muted); }
	.root { margin-right: 4px; }
	.section { text-transform: lowercase; font-family: var(--code-font); }
	.divider { margin-inline: 2px; color: var(--faint); font: 14px var(--code-font); opacity: .8; pointer-events: none; }
	li :global(.shape) { margin-left: 5px; }
	.segment {
		max-width: 26ch;
		padding: 6px 5px;
		border-radius: 6px;
		color: inherit;
		font-size: 13px;
		font-weight: 510;
		text-decoration: none;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.segment[aria-current] { color: var(--text); font-weight: 660; }
	.prompt { margin-left: 5px; border-radius: 6px; flex: none; }
	.root .segment, .prompt {
		display: grid;
		place-items: center;
		height: 26px;
		width: 27px;
		padding: 0;
		background: var(--accent);
		color: var(--on-accent);
		font: 650 19px/1 var(--code-font);
	}
	.root a:hover { opacity: .82; }
	.edit {
		flex: 1 0 auto;
		height: 100%;
		padding: 0 10px 0 3px;
		border: none;
		background: transparent;
		cursor: text;
		color: var(--faint);
	}
	.hint { padding-left: 9px; font-size: 13px; }
	.edit :global(svg) { margin-left: auto; }
	.edit:hover { color: var(--text); }
	.nav-button {
		display: inline-flex;
		align-items: center;
		justify-content: center;
		gap: 7px;
		min-width: 34px;
		height: 34px;
		padding-inline: 8px;
		border: 0;
		border-radius: 7px;
		background: transparent;
		color: var(--muted);
		font-size: 13px;
		font-weight: 550;
		text-decoration: none;
	}
	a:hover, .nav-button:hover {
		background: var(--chip);
		color: var(--text);
	}
	.sibling { margin-right: 6px; border: 1px solid var(--line); padding-inline: 10px; }
	.avatar {
		flex: none;
		display: grid;
		place-items: center;
		width: 34px;
		height: 34px;
		margin-left: 5px;
		border-radius: 50%;
		border: 1px solid var(--line);
		background: var(--chip);
		color: var(--text);
		font-size: 13px;
		font-weight: 650;
		text-decoration: none;
	}
	.avatar:hover, .avatar[aria-current] { background: var(--accent); color: var(--on-accent); }
</style>
