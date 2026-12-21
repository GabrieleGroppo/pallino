<script lang="ts">
	import '../app.css';
	import { onDestroy } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { app } from '$lib/app/AppContainer';
	import { provideShell, type ForNote } from '$lib/ui/context';
	import { ALL, CALENDAR_ENABLED, lastSpace, PHONE_TASK_VIEWS_ENABLED, POMODORO_ENABLED, rememberPlace, scopeFrom, sectionOf, type Scope, type Section } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import type { Space } from '$lib/data/spaces/Space';
	import type { SpaceId } from '$lib/data/ids';
	import { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';
	import { NotesViewModel } from '$lib/ui/notes/NotesViewModel.svelte';
	import AddFab from '$lib/ui/shell/AddFab.svelte';
	import BottomNav from '$lib/ui/shell/BottomNav.svelte';
	import Toasts, { type Toast } from '$lib/ui/components/Toasts.svelte';
	import AddDialog from '$lib/ui/add/AddDialog.svelte';
	import Welcome from '$lib/ui/welcome/Welcome.svelte';
	import UpdatePrompt from '$lib/ui/shell/UpdatePrompt.svelte';
	import { startPomodoroEnds } from '$lib/ui/notify/pomodoroEnds';
	import { startReminders } from '$lib/ui/notify/reminders';
	import { recoverNoteDrafts } from '$lib/ui/notes/recoverDrafts';
	import { APP_THEMES, NOTE_FONTS, type AppTheme, type NoteFont } from '$lib/data/settings/AppSettings';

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
	let notesList: NotesViewModel | null = null;
	const stopReminders = startReminders(container);
	// what a note page wrote down and never saved (a tab closed at once) goes into its note
	const stopDrafts = recoverNoteDrafts(container);
	onDestroy(() => {
		vm.dispose();
		notesList?.dispose();
		stopReminders();
		stopPomodoroEnds?.();
		stopDrafts();
	});

	let toasts = $state.raw<Toast[]>([]);
	let nextToast = 1;
	let addOpen = $state(false);
	let addMode = $state<'task' | 'note' | null>(null);
	/** The day (and time) Add writes in a task, from the calendar; null for none. */
	let addWhen = $state.raw<{ day: number; time?: number | null } | null>(null);
	let addForNote = $state.raw<ForNote | null>(null);
	let newSpaceOpen = $state(false);
	let shortcutsOpen = $state(false);
	// New space and the shortcuts, loaded the first time they open, then kept
	let NewSpaceDialog = $state<typeof import('$lib/ui/spaces/NewSpaceDialog.svelte').default | null>(null);
	let ShortcutsDialog = $state<typeof import('$lib/ui/shell/ShortcutsDialog.svelte').default | null>(null);
	$effect(() => {
		if (newSpaceOpen && !NewSpaceDialog) void import('$lib/ui/spaces/NewSpaceDialog.svelte').then((m) => (NewSpaceDialog = m.default));
		if (shortcutsOpen && !ShortcutsDialog) void import('$lib/ui/shell/ShortcutsDialog.svelte').then((m) => (ShortcutsDialog = m.default));
	});
	let pageTint = $state.raw<Space | null>(null);

	function toast(message: string, undo?: () => void | Promise<void>, label?: string) {
		const id = nextToast++;
		toasts = [...toasts.slice(-2), { id, message, undo, label }];
		setTimeout(() => (toasts = toasts.filter((t: Toast) => t.id !== id)), undo ? 6000 : 3500);
	}
	const stopPomodoroEnds = POMODORO_ENABLED
		? startPomodoroEnds(container, (title) => toast(title, () => void goto('/pomodoro'), 'Open'))
		: null;

	provideShell({
		app: container,
		vm,
		notesList: () => (notesList ??= new NotesViewModel(container)),
		openAdd(mode, when, forNote) {
			addMode = mode ?? null;
			addWhen = when ?? null;
			addForNote = forNote ?? null;
			addOpen = true;
		},
		openNewSpace() {
			newSpaceOpen = true;
		},
		toast,
		tint(space) {
			pageTint = space;
		}
	});

	const section = $derived<Section | null>(sectionOf(page.url.pathname));
	const noteDetail = $derived(page.url.pathname.startsWith('/note/'));
	const noteBrowser = $derived(section === 'notes' || noteDetail);
	const home = $derived(page.url.pathname === '/home');
	const workspace = $derived(phone.current || home || noteBrowser || section === 'tasks' || page.url.pathname === '/spaces');
	const ui = $derived(vm.uiState);
	// a note, Profile and the trash say no space: the one chosen before stays (the project too), and at the first page
	// the one chosen last on this computer
	let before = $state.raw<Scope>({ space: lastSpace(), project: null });
	const wanted = $derived(section ? scopeFrom(page.url) : home ? ALL : before);
	const known = (space: SpaceId | null) => !ui.loaded || space == null || ui.spaces.some((r) => r.space.id === space);
	const scope = $derived<Scope>(known(wanted.space) ? wanted : ALL);
	$effect(() => {
		if (section) before = scopeFrom(page.url);
	});
	$effect(() => vm.setSection(section ?? (page.url.pathname.startsWith('/note') ? 'notes' : 'tasks')));
	// the next start opens here
	$effect(() => {
		if (!section || !ui.loaded) return;
		rememberPlace(section, scope.space);
	});

	// the frame has the colour of the space chosen on its name; on a phone, where a note is the whole screen, of the note's
	const chosen = $derived(ui.spaces.find((r) => r.space.id === scope.space)?.space ?? null);
	const tint = $derived(pageTint ?? (section || !phone.current ? chosen : null));
	const fullscreen = $derived(phone.current && noteDetail);
	// a phone's +: a note from Notes, a task from Tasks (today's, from today's). The archive and the templates have none
	const adds = $derived(phone.current && ui.loaded && (home || (!!section && !page.url.searchParams.has('archived') && !page.url.searchParams.has('templates'))));
	function addHere() {
		addMode = section === 'notes' ? 'note' : 'task';
		addWhen = section === 'tasks' && page.url.searchParams.get('when') === 'today' ? { day: container.clock.today() } : null;
		addForNote = null;
		addOpen = true;
	}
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

	// the theme (its colours and typefaces, app.css) and the notes' typeface, on the root. Kept in this browser, so that
	// the next visit starts in them
	$effect(() => {
		if (!ui.loaded) return;
		const { appTheme, noteFont } = ui.settings;
		applyLook(appTheme, noteFont);
		try {
			localStorage.setItem(LOOK_KEY, JSON.stringify({ appTheme, noteFont }));
		} catch {
			// private window: the next visit starts in Pallino's, until the settings are read
		}
	});

	// the browser's bar (the phone's status bar, installed) goes with the header
	let frameEl = $state<HTMLDivElement>();
	$effect(() => {
		// what the frame's colour comes from
		void [tint, workspace, ui.settings.appTheme, ui.settings.theme, phone.current];
		const el = frameEl;
		if (!el) return;
		const media = matchMedia('(prefers-color-scheme: dark)');
		const paint = () =>
			requestAnimationFrame(() => {
				const probe = document.createElement('span');
				probe.style.cssText = 'position:absolute;visibility:hidden;background:var(--workspace-toolbar)';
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

	const anyDialog = $derived(addOpen || newSpaceOpen || shortcutsOpen || welcome);

	function typing(target: EventTarget | null): boolean {
		const el = target as HTMLElement | null;
		return !!el && (el.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(el.tagName) || !!el.closest('.cm-editor'));
	}

	let pendingG = false;
	function onKeydown(e: KeyboardEvent) {
		if (e.defaultPrevented || anyDialog || typing(e.target) || e.ctrlKey || e.metaKey || e.altKey) return;
		if (pendingG) {
			pendingG = false;
			const to = { h: '/home', t: '/tasks', n: '/notes', d: CALENDAR_ENABLED || PHONE_TASK_VIEWS_ENABLED ? '/tasks?view=timeline' : null, f: POMODORO_ENABLED ? '/pomodoro' : null, p: '/profile' }[e.key];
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
				addWhen = null;
				addOpen = true;
				break;
			case '?':
				e.preventDefault();
				shortcutsOpen = true;
				break;
			case 's':
				e.preventDefault();
				void goto('/spaces');
				break;
			case 'g':
				pendingG = true;
				setTimeout(() => (pendingG = false), 1200);
				break;
		}
	}
</script>

<svelte:window onkeydown={onKeydown} />

<div
	class="frame"
	class:workspace
	bind:this={frameEl}
	data-tint={tint ? '' : undefined}
	style={tint ? spaceStyle(tint) : undefined}
>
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
		{#if adds}<AddFab onclick={addHere} />{/if}
	</div>
	{#if phone.current && !fullscreen}
		<BottomNav {section} {scope} space={tint} {home} />
	{/if}
</div>

<!-- Remember N during startup, but wait for the user's settings and spaces before accepting a draft. -->
<AddDialog open={addOpen && ui.loaded && !welcome} mode={addMode} when={addWhen} forNote={addForNote} {scope} onclose={() => (addOpen = false)} />
{#if NewSpaceDialog}<NewSpaceDialog open={newSpaceOpen} onclose={() => (newSpaceOpen = false)} />{/if}
{#if ShortcutsDialog}<ShortcutsDialog open={shortcutsOpen} onclose={() => (shortcutsOpen = false)} />{/if}
{#if welcome}
	<Welcome />
{/if}
<UpdatePrompt />
<Toasts {toasts} ondismiss={(id) => (toasts = toasts.filter((t: Toast) => t.id !== id))} />

<style>
	.frame {
		display: grid;
		grid-template-columns: minmax(0, 1fr);
		height: 100vh;
		height: 100dvh;
		background: var(--frame);
		transition: background-color 0.3s ease;
		--workspace-toolbar: color-mix(in srgb, var(--surface) 72%, var(--backdrop));
		--workspace-content: 1080px;
		--workspace-gutter: clamp(24px, 5vw, 64px);
	}
	.frame.workspace { background: var(--surface); }
	@media (min-width: 861px) {
		.frame:not(.workspace) :global(.panel) { margin-inline: 12px; }
	}
	@media (max-width: 860px) {
		.frame.workspace { --workspace-gutter: 19px; }
	}
	.main {
		position: relative;
		min-width: 0;
		min-height: 0;
		display: flex;
		flex-direction: column;
		overflow: hidden;
	}
	.banner {
		margin: 12px 24px 0 20px;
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
		}
		/* while a field of the page is being written, the keyboard has the bottom */
		:global(.frame:has(.main input:not([type='checkbox']):focus, .main textarea:focus) > .bottom),
		:global(.frame:has(.main input:not([type='checkbox']):focus, .main textarea:focus) .fab) {
			display: none;
		}
		.banner {
			margin: calc(12px + var(--safe-top)) 16px 0;
		}
	}
</style>
