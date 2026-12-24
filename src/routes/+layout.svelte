<script lang="ts">
	import '../app.css';
	import { onDestroy, tick } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { app } from '$lib/app/AppContainer';
	import { APP_THEMES, NOTE_FONTS, type AppTheme, type NoteFont } from '$lib/data/settings/AppSettings';
	import { PoolLine } from '$lib/logic/pool/PoolLine';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Toasts, { type Toast } from '$lib/ui/components/Toasts.svelte';
	import { provideShell } from '$lib/ui/context';
	import { noteHref, placeFrom, placeHref, sectionOf } from '$lib/ui/navigation';
	import { NotesViewModel } from '$lib/ui/notes/NotesViewModel.svelte';
	import { recoverNoteDrafts } from '$lib/ui/notes/recoverDrafts';
	import { startReminders } from '$lib/ui/notify/reminders';
	import { phone } from '$lib/ui/phone.svelte';
	import { LineViewModel } from '$lib/ui/pool/LineViewModel.svelte';
	import NavBar from '$lib/ui/shell/NavBar.svelte';
	import NewButton from '$lib/ui/shell/NewButton.svelte';
	import { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';
	import Sidebar from '$lib/ui/shell/Sidebar.svelte';
	import UpdatePrompt from '$lib/ui/shell/UpdatePrompt.svelte';
	import { TaskActions } from '$lib/ui/tasks/TaskActions.svelte';
	import { TasksViewModel } from '$lib/ui/tasks/TasksViewModel.svelte';
	import Welcome from '$lib/ui/welcome/Welcome.svelte';

	/** Where this browser keeps the theme and the notes' typeface, for the first paint of the next visit. */
	const LOOK_KEY = 'pallino.look';
	function applyLook(appTheme: AppTheme, noteFont: NoteFont) {
		const root = document.documentElement;
		root.dataset.appTheme = appTheme;
		root.dataset.noteFont = noteFont;
	}
	// before the settings are read: as it was left
	try {
		const kept = JSON.parse(localStorage.getItem(LOOK_KEY) ?? 'null') as { appTheme?: string; noteFont?: string } | null;
		const theme = APP_THEMES.find((t) => t === kept?.appTheme);
		if (theme) applyLook(theme, NOTE_FONTS.find((f) => f === kept?.noteFont) ?? 'theme');
	} catch {
		// nothing kept, or unreadable: Pallino's, as app.html starts
	}

	let { children } = $props();

	const container = app();
	const vm = new ShellViewModel(container);
	const stopReminders = startReminders(container);
	// what a note page wrote down and never saved (a tab closed at once) goes into its note
	const stopDrafts = recoverNoteDrafts(container);

	let toasts = $state.raw<Toast[]>([]);
	let nextToast = 1;
	function toast(message: string, undo?: () => void | Promise<void>, label?: string) {
		const id = nextToast++;
		toasts = [...toasts.slice(-2), { id, message, undo, label }];
		setTimeout(() => (toasts = toasts.filter((t: Toast) => t.id !== id)), undo ? 6000 : 3500);
	}

	const section = $derived(sectionOf(page.url.pathname));
	/** The page is the list itself, not a note or another page: what it shows is in its address. */
	const list = $derived(page.url.pathname === '/tasks' || page.url.pathname === '/notes');

	const line = new LineViewModel(container, vm, toast, (to) => void goto(placeHref(section ?? 'tasks', to)));
	const tasks = new TaskActions(container, vm, toast);
	let tasksList: TasksViewModel | null = null;
	let notesList: NotesViewModel | null = null;
	onDestroy(() => {
		vm.dispose();
		notesList?.dispose();
		stopReminders();
		stopDrafts();
	});

	// a note, and the other pages, say no space: the one shown before stays
	$effect.pre(() => {
		if (!list) return;
		const place = placeFrom(page.url, vm.loaded ? vm.pool : null);
		if (place.space !== line.place.space || place.tag !== line.place.tag) line.place = place;
	});
	$effect(() => line.keep());
	let taken = false;
	$effect(() => {
		if (!vm.loaded || taken) return;
		taken = true;
		void line.takeLeft();
	});

	async function newNote(text = '') {
		const target = vm.pool.targetOf(new PoolLine('', container.clock.now()), line.place, null, vm.settings.currentSpace);
		if (!target) return;
		const project = target.name == null ? null : await container.projects.ensure(target.space.id, target.name);
		const note = await container.notes.add({ space: target.space.id, title: '', body: text, pinned: false, projectId: project?.id ?? null, type: 'note', archived: false });
		if (text) line.clear();
		await goto(noteHref(note.id, { edit: '1' }));
	}

	let newSpaceOpen = $state(false);
	let shortcutsOpen = $state(false);
	// New space and the shortcuts, loaded the first time they open, then kept
	let NewSpaceDialog = $state<typeof import('$lib/ui/spaces/NewSpaceDialog.svelte').default | null>(null);
	let ShortcutsDialog = $state<typeof import('$lib/ui/shell/ShortcutsDialog.svelte').default | null>(null);
	$effect(() => {
		if (newSpaceOpen && !NewSpaceDialog) void import('$lib/ui/spaces/NewSpaceDialog.svelte').then((m) => (NewSpaceDialog = m.default));
		if (shortcutsOpen && !ShortcutsDialog) void import('$lib/ui/shell/ShortcutsDialog.svelte').then((m) => (ShortcutsDialog = m.default));
	});

	provideShell({
		app: container,
		vm,
		line,
		tasks,
		tasksList: () => (tasksList ??= new TasksViewModel(container, vm, line)),
		notesList: () => (notesList ??= new NotesViewModel(container, vm, line)),
		newNote: (text) => void newNote(text),
		openNewSpace: () => (newSpaceOpen = true),
		toast
	});

	const welcome = $derived(vm.loaded && vm.settings.firstName.trim() === '');
	/** A note on a phone is the whole screen. */
	const noteAlone = $derived(phone.current && page.url.pathname.startsWith('/note/'));

	// the sidebar as it was left on this computer; on a small window it starts folded
	const FOLDED = 'pallino.sidebar';
	let folded = $state(false);
	try {
		folded = (localStorage.getItem(FOLDED) ?? (innerWidth < 1100 ? 'folded' : 'open')) === 'folded';
	} catch {
		// a private window: open
	}
	function fold() {
		folded = !folded;
		try {
			localStorage.setItem(FOLDED, folded ? 'folded' : 'open');
		} catch {
			// as long as the page is open
		}
	}

	// the theme: the user's choice, or the computer's
	$effect(() => {
		const choice = vm.settings.theme;
		const media = matchMedia('(prefers-color-scheme: dark)');
		const apply = () => {
			const dark = choice === 'dark' || (choice === 'system' && media.matches);
			document.documentElement.dataset.theme = dark ? 'dark' : 'light';
		};
		apply();
		media.addEventListener('change', apply);
		return () => media.removeEventListener('change', apply);
	});

	// the theme (its colours and typefaces, app.css) and the notes' typeface, on the root. Kept in this browser, so that
	// the next visit starts in them
	$effect(() => {
		if (!vm.loaded) return;
		const { appTheme, noteFont } = vm.settings;
		applyLook(appTheme, noteFont);
		try {
			localStorage.setItem(LOOK_KEY, JSON.stringify({ appTheme, noteFont }));
		} catch {
			// private window: the next visit starts in Pallino's, until the settings are read
		}
	});

	// the browser's bar (the phone's status bar, installed) goes with the page
	let frameEl = $state<HTMLDivElement>();
	$effect(() => {
		// what the frame's colour comes from
		void [vm.settings.appTheme, vm.settings.theme, phone.current];
		const el = frameEl;
		if (!el) return;
		const media = matchMedia('(prefers-color-scheme: dark)');
		const paint = () =>
			requestAnimationFrame(() => {
				const probe = document.createElement('span');
				probe.style.cssText = 'position:absolute;visibility:hidden;background:var(--surface)';
				el.append(probe);
				const colour = getComputedStyle(probe).backgroundColor;
				document.querySelector('meta[name="theme-color"]')?.setAttribute('content', colour);
				// newer Safari takes its bar's colour from the page
				document.documentElement.style.setProperty('--frame-now', colour);
				probe.remove();
			});
		paint();
		media.addEventListener('change', paint);
		return () => media.removeEventListener('change', paint);
	});

	// Safari's keyboard covers the page instead of making it shorter, and moves it up: the frame takes what is left of
	// the screen, so that the line being written and the buttons under it stay in sight (elsewhere the page itself gets
	// shorter: app.html, interactive-widget)
	$effect(() => {
		const view = window.visualViewport;
		if (!view || !phone.current) return;
		const root = document.documentElement.style;
		const fit = () => {
			const covered = window.innerHeight - view.height;
			if (view.scale < 1.05 && covered > 120) {
				root.setProperty('--app-height', `${Math.round(view.height)}px`);
				root.setProperty('--app-top', `${Math.max(0, Math.round(view.offsetTop))}px`);
			} else {
				root.removeProperty('--app-height');
				root.removeProperty('--app-top');
			}
		};
		fit();
		view.addEventListener('resize', fit);
		view.addEventListener('scroll', fit);
		return () => {
			view.removeEventListener('resize', fit);
			view.removeEventListener('scroll', fit);
			root.removeProperty('--app-height');
			root.removeProperty('--app-top');
		};
	});

	function typing(target: EventTarget | null): boolean {
		const el = target as HTMLElement | null;
		return !!el && (el.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(el.tagName) || !!el.closest('.cm-editor'));
	}

	/** Opens the new task's surface, on the tasks. */
	async function newTask() {
		if (page.url.pathname !== '/tasks') await goto(placeHref('tasks', line.place));
		line.open();
	}

	async function toLine() {
		if (!document.querySelector('[data-line]')) await goto(placeHref(section ?? 'tasks', line.place));
		await tick();
		document.querySelector<HTMLElement>('[data-line] textarea')?.focus();
	}

	let pendingG = false;
	function onKeydown(e: KeyboardEvent) {
		if (e.defaultPrevented || !vm.loaded || document.querySelector('dialog[open]') || typing(e.target) || e.ctrlKey || e.metaKey || e.altKey) return;
		if (pendingG) {
			pendingG = false;
			const to = { t: placeHref('tasks', line.place), n: placeHref('notes', line.place), p: '/profile' }[e.key];
			if (to) {
				e.preventDefault();
				void goto(to);
			}
			return;
		}
		const does = {
			n: () => (section === 'notes' ? newNote() : newTask()),
			'/': toLine,
			b: () => !phone.current && fold(),
			'?': () => (shortcutsOpen = true),
			s: () => goto('/spaces'),
			g: () => {
				pendingG = true;
				setTimeout(() => (pendingG = false), 1200);
			}
		}[e.key.toLowerCase()];
		if (!does) return;
		e.preventDefault();
		void does();
	}
</script>

<svelte:window onkeydown={onKeydown} />

<div class="frame" bind:this={frameEl}>
	{#if !phone.current && vm.loaded}<Sidebar {section} {list} {folded} onfold={fold} />{/if}
	<main>
		{#if vm.error}
			<div class="banner error" role="alert">Pallino couldn't open its data: {vm.error}</div>
		{:else if vm.storage === 'memory'}
			<div class="banner" role="status">
				This browser window can't keep data: what you write here goes when you close it. Open Pallino in a normal window to keep it.
			</div>
		{/if}
		{#if vm.loaded}
			{@render children()}
		{:else if !vm.error}
			<div class="loading" aria-busy="true"></div>
		{/if}
		{#if phone.current && list && vm.loaded && !line.writing}<NewButton section={section ?? 'tasks'} />{/if}
	</main>
	{#if phone.current && !noteAlone}<NavBar {section} page={list} />{/if}
</div>

{#if tasks.asked}
	<ConfirmDialog open title={tasks.asked.title} message={tasks.asked.message} choices={tasks.asked.choices} onclose={() => (tasks.asked = null)} />
{/if}
{#if NewSpaceDialog}<NewSpaceDialog open={newSpaceOpen} onclose={() => (newSpaceOpen = false)} />{/if}
{#if ShortcutsDialog}<ShortcutsDialog open={shortcutsOpen} onclose={() => (shortcutsOpen = false)} />{/if}
{#if welcome}<Welcome />{/if}
<UpdatePrompt />
<Toasts {toasts} ondismiss={(id) => (toasts = toasts.filter((t: Toast) => t.id !== id))} />

<style>
	.frame {
		display: grid;
		grid-template-columns: auto minmax(0, 1fr);
		height: 100vh;
		height: 100dvh;
		background: var(--surface);
		/* what is read in one look, and the room beside it */
		--workspace-content: 860px;
		--workspace-gutter: clamp(20px, 3vw, 44px);
	}
	main {
		grid-column: 2;
		position: relative;
		min-width: 0;
		min-height: 0;
		display: flex;
		flex-direction: column;
		overflow: hidden;
	}
	.banner {
		margin: 12px 20px 0;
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
			position: relative;
			top: var(--app-top, 0);
			height: var(--app-height, var(--screen));
			grid-template-columns: minmax(0, 1fr);
			grid-template-rows: minmax(0, 1fr) auto;
			--workspace-gutter: 14px;
		}
		main {
			grid-column: 1;
		}
		/* while something is being written, the keyboard has the bottom */
		:global(.frame:has(main input:not([type='checkbox']):focus, main textarea:focus) > .bottom),
		:global(.frame:has(main input:not([type='checkbox']):focus, main textarea:focus) .round-new) {
			display: none;
		}
		.banner {
			margin: calc(12px + var(--safe-top)) 16px 0;
		}
	}
</style>
