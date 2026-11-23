<script lang="ts">
	import '../app.css';
	import { onDestroy } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { app } from '$lib/app/AppContainer';
	import { provideShell } from '$lib/ui/context';
	import { rememberSection, scopeFrom, sectionOf, type Section } from '$lib/ui/navigation';
	import { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';
	import { NotesViewModel } from '$lib/ui/notes/NotesViewModel.svelte';
	import Sidebar from '$lib/ui/shell/Sidebar.svelte';
	import Toasts, { type Toast } from '$lib/ui/components/Toasts.svelte';
	import AddDialog from '$lib/ui/add/AddDialog.svelte';
	import SearchDialog from '$lib/ui/search/SearchDialog.svelte';
	import NewSpaceDialog from '$lib/ui/spaces/NewSpaceDialog.svelte';
	import Welcome from '$lib/ui/welcome/Welcome.svelte';
	import ShortcutsDialog from '$lib/ui/shell/ShortcutsDialog.svelte';
	import UpdatePrompt from '$lib/ui/shell/UpdatePrompt.svelte';
	import { startReminders } from '$lib/ui/notify/reminders';
	import { recoverNoteDrafts } from '$lib/ui/notes/recoverDrafts';

	let { children } = $props();

	const container = app();
	const vm = new ShellViewModel(container);
	let notesList: NotesViewModel | null = null;
	const stopReminders = startReminders(container);
	// what a note page wrote down and never saved (a tab closed at once) goes into its note
	const stopDrafts = recoverNoteDrafts(container);
	onDestroy(() => {
		vm.dispose();
		notesList?.dispose();
		stopReminders();
		stopDrafts();
	});

	let toasts = $state.raw<Toast[]>([]);
	let nextToast = 1;
	let addOpen = $state(false);
	let addMode = $state<'task' | 'note' | 'list' | 'bookmark' | null>(null);
	let searchOpen = $state(false);
	let searchText = $state('');
	let newSpaceOpen = $state(false);
	let shortcutsOpen = $state(false);
	let menuOpen = $state(false);

	function toast(message: string, undo?: () => void | Promise<void>, label?: string) {
		const id = nextToast++;
		toasts = [...toasts.slice(-2), { id, message, undo, label }];
		setTimeout(() => (toasts = toasts.filter((t: Toast) => t.id !== id)), undo ? 6000 : 3500);
	}

	provideShell({
		app: container,
		vm,
		notesList: () => (notesList ??= new NotesViewModel(container)),
		openAdd(mode) {
			addMode = mode ?? null;
			addOpen = true;
		},
		openSearch(text = '') {
			searchText = text;
			searchOpen = true;
		},
		toast,
		toggleMenu() {
			menuOpen = !menuOpen;
		}
	});

	const section = $derived<Section | null>(sectionOf(page.url.pathname));
	const scope = $derived(scopeFrom(page.url));
	$effect(() => vm.setSection(section ?? 'notes'));
	// the next start opens here
	$effect(() => {
		if (section) rememberSection(section);
	});

	const ui = $derived(vm.uiState);
	const welcome = $derived(ui.loaded && ui.settings.firstName.trim() === '');

	// the theme: the user's choice, or the computer's
	$effect(() => {
		const choice = ui.settings.theme;
		const media = matchMedia('(prefers-color-scheme: dark)');
		const apply = () => {
			const dark = choice === 'dark' || (choice === 'system' && media.matches);
			document.documentElement.dataset.theme = dark ? 'dark' : 'light';
		};
		apply();
		media.addEventListener('change', apply);
		return () => media.removeEventListener('change', apply);
	});

	// low colour (Profile): grey headers and frame, as on the phone; app.css and each header read the attribute
	$effect(() => {
		if (ui.settings.lowColour) document.documentElement.dataset.colour = 'low';
		else delete document.documentElement.dataset.colour;
	});

	const anyDialog = $derived(addOpen || searchOpen || newSpaceOpen || shortcutsOpen || welcome);

	function typing(target: EventTarget | null): boolean {
		const el = target as HTMLElement | null;
		return !!el && (el.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(el.tagName) || !!el.closest('.cm-editor'));
	}

	let pendingG = false;
	function onKeydown(e: KeyboardEvent) {
		if ((e.ctrlKey || e.metaKey) && !e.altKey && e.key.toLowerCase() === 'k') {
			e.preventDefault();
			searchText = '';
			searchOpen = true;
			return;
		}
		if (anyDialog || typing(e.target) || e.ctrlKey || e.metaKey || e.altKey) return;
		if (pendingG) {
			pendingG = false;
			const to = { t: '/tasks', n: '/notes', l: '/lists', b: '/bookmarks', p: '/profile' }[e.key];
			if (to) {
				e.preventDefault();
				goto(to);
			}
			return;
		}
		switch (e.key) {
			case 'n':
			case 'N':
				e.preventDefault();
				addMode = null;
				addOpen = true;
				break;
			case '/':
				e.preventDefault();
				searchText = '';
				searchOpen = true;
				break;
			case '?':
				e.preventDefault();
				shortcutsOpen = true;
				break;
			case 'g':
				pendingG = true;
				setTimeout(() => (pendingG = false), 1200);
				break;
		}
	}
</script>

<svelte:window onkeydown={onKeydown} />

<div class="frame" class:menu-open={menuOpen}>
	<div class="side">
		<Sidebar
			{ui}
			{section}
			{scope}
			onAdd={() => {
				addMode = null;
				addOpen = true;
			}}
			onSearch={(t) => {
				searchText = t;
				searchOpen = true;
			}}
			onNewSpace={() => (newSpaceOpen = true)}
			onNavigate={() => (menuOpen = false)}
		/>
	</div>
	<!-- a click outside the sidebar closes it on a narrow window -->
	<button class="menu-scrim" aria-label="Close the menu" tabindex="-1" onclick={() => (menuOpen = false)}></button>
	<div class="main">
		{#if ui.error}
			<div class="banner error" role="alert">Pallino couldn't open its data: {ui.error}</div>
		{:else if ui.storage === 'memory'}
			<div class="banner" role="status">
				This browser window can't keep data: what you write here goes when you close it. Open Pallino in a normal window to keep it.
			</div>
		{/if}
		{#if ui.loaded}
			{@render children()}
		{:else if !ui.error}
			<div class="loading" aria-busy="true"></div>
		{/if}
	</div>
</div>

<AddDialog open={addOpen} mode={addMode} {scope} onclose={() => (addOpen = false)} />
<SearchDialog open={searchOpen} text={searchText} onclose={() => (searchOpen = false)} />
<NewSpaceDialog open={newSpaceOpen} onclose={() => (newSpaceOpen = false)} />
<ShortcutsDialog open={shortcutsOpen} onclose={() => (shortcutsOpen = false)} />
{#if welcome}
	<Welcome />
{/if}
<UpdatePrompt />
<Toasts {toasts} ondismiss={(id) => (toasts = toasts.filter((t: Toast) => t.id !== id))} />

<style>
	.frame {
		display: grid;
		grid-template-columns: 268px minmax(0, 1fr);
		height: 100vh;
		height: 100dvh;
		background: var(--frame);
	}
	.side {
		min-height: 0;
	}
	.main {
		min-width: 0;
		min-height: 0;
		display: flex;
		flex-direction: column;
		overflow: hidden;
	}
	.menu-scrim {
		display: none;
	}
	/* a note in full screen: no frame around it */
	:global(:root[data-fullscreen='true']) .frame {
		grid-template-columns: minmax(0, 1fr);
	}
	:global(:root[data-fullscreen='true']) .side {
		display: none;
	}
	.banner {
		margin: 12px 24px 0;
		padding: 10px 16px;
		border-radius: 14px;
		background: #4a3a14;
		color: #ffe9b0;
		font-size: 14px;
	}
	.banner.error {
		background: #4a1a1a;
		color: #ffd6d2;
	}
	.loading {
		flex: 1;
	}
	@media (max-width: 860px) {
		.frame {
			grid-template-columns: minmax(0, 1fr);
		}
		.side {
			position: fixed;
			inset: 0 auto 0 0;
			width: 280px;
			z-index: 30;
			background: var(--frame);
			transform: translateX(-100%);
			transition: transform 0.2s ease;
			box-shadow: 0 0 40px rgba(0, 0, 0, 0.4);
		}
		.menu-open .side {
			transform: none;
		}
		.menu-open .menu-scrim {
			display: block;
			position: fixed;
			inset: 0;
			z-index: 29;
			border: 0;
			background: var(--scrim);
		}
	}
</style>
