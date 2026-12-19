<script lang="ts">
	import '../app.css';
	import { onDestroy, untrack } from 'svelte';
	import { afterNavigate, goto } from '$app/navigation';
	import { page } from '$app/state';
	import { app } from '$lib/app/AppContainer';
	import { provideShell, type ForNote } from '$lib/ui/context';
	import { ALL, kindFrom, lastSpace, rememberPlace, rememberSidebar, scopeFrom, sectionOf, sidebarCollapsed, type Scope, type Section } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import { spaceStyle, spectrumStyle } from '$lib/ui/theme/palettes';
	import type { Space } from '$lib/data/spaces/Space';
	import type { SpaceId } from '$lib/data/ids';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { ShellViewModel } from '$lib/ui/shell/ShellViewModel.svelte';
	import { NotesViewModel } from '$lib/ui/notes/NotesViewModel.svelte';
	import Sidebar from '$lib/ui/shell/Sidebar.svelte';
	import SideMenu from '$lib/ui/shell/SideMenu.svelte';
	import BottomNav from '$lib/ui/shell/BottomNav.svelte';
	import Toasts, { type Toast } from '$lib/ui/components/Toasts.svelte';
	import AddDialog from '$lib/ui/add/AddDialog.svelte';
	import Welcome from '$lib/ui/welcome/Welcome.svelte';
	import UpdatePrompt from '$lib/ui/shell/UpdatePrompt.svelte';
	import { startPomodoroEnds } from '$lib/ui/notify/pomodoroEnds';
	import { startReminders } from '$lib/ui/notify/reminders';
	import { recoverNoteDrafts } from '$lib/ui/notes/recoverDrafts';
	import { APP_THEMES, NOTE_FONTS, colourOf, type AppTheme, type NoteFont } from '$lib/data/settings/AppSettings';

	/** Where this browser keeps the theme and the notes' typeface, for the first paint of the next visit. */
	const LOOK_KEY = 'pallino.look';
	function applyLook(appTheme: AppTheme, noteFont: NoteFont) {
		const root = document.documentElement;
		root.dataset.appTheme = appTheme;
		root.dataset.colour = colourOf(appTheme);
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
		stopPomodoroEnds();
		stopDrafts();
	});

	let toasts = $state.raw<Toast[]>([]);
	let nextToast = 1;
	let addOpen = $state(false);
	let addMode = $state<'task' | 'note' | 'bookmark' | null>(null);
	/** The day (and time) Add writes in a task, from the calendar; null for none. */
	let addWhen = $state.raw<{ day: number; time?: number | null } | null>(null);
	let addForNote = $state.raw<ForNote | null>(null);
	let searchOpen = $state(false);
	let searchText = $state('');
	let newSpaceOpen = $state(false);
	let shortcutsOpen = $state(false);
	// Search, New space and the shortcuts, loaded the first time they open, then kept
	let SearchDialog = $state<typeof import('$lib/ui/search/SearchDialog.svelte').default | null>(null);
	let NewSpaceDialog = $state<typeof import('$lib/ui/spaces/NewSpaceDialog.svelte').default | null>(null);
	let ShortcutsDialog = $state<typeof import('$lib/ui/shell/ShortcutsDialog.svelte').default | null>(null);
	$effect(() => {
		if (searchOpen && !SearchDialog) void import('$lib/ui/search/SearchDialog.svelte').then((m) => (SearchDialog = m.default));
		if (newSpaceOpen && !NewSpaceDialog) void import('$lib/ui/spaces/NewSpaceDialog.svelte').then((m) => (NewSpaceDialog = m.default));
		if (shortcutsOpen && !ShortcutsDialog) void import('$lib/ui/shell/ShortcutsDialog.svelte').then((m) => (ShortcutsDialog = m.default));
	});
	const selector = $state<{ open: boolean; space: SpaceId | null }>({ open: false, space: lastSpace() });
	const menu = $state({ open: false });
	let pageTint = $state.raw<Space | null>(null);

	function toast(message: string, undo?: () => void | Promise<void>, label?: string) {
		const id = nextToast++;
		toasts = [...toasts.slice(-2), { id, message, undo, label }];
		setTimeout(() => (toasts = toasts.filter((t: Toast) => t.id !== id)), undo ? 6000 : 3500);
	}
	const stopPomodoroEnds = startPomodoroEnds(container, (title) => toast(title, () => void goto('/pomodoro'), 'Open'));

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
		openSearch(text = '') {
			searchText = text;
			searchOpen = true;
		},
		openNewSpace() {
			newSpaceOpen = true;
		},
		toast,
		tint(space) {
			pageTint = space;
		},
		selector,
		menu
	});

	const section = $derived<Section | null>(sectionOf(page.url.pathname));
	const ui = $derived(vm.uiState);
	// a note, Profile and the trash say no space: the one chosen before stays (the project too), and at the first page
	// the one chosen last on this computer
	let before = $state.raw<Scope>({ space: lastSpace(), project: null });
	const wanted = $derived(section ? scopeFrom(page.url) : before);
	const known = (space: SpaceId | null) => !ui.loaded || space == null || ui.spaces.some((r) => r.space.id === space);
	const scope = $derived<Scope>(known(wanted.space) ? wanted : ALL);
	$effect(() => {
		if (section) before = scopeFrom(page.url);
	});
	// with a space in the selector, the selector says the one shown, wherever it was opened from; with all of them, what
	// is shown is chosen in the sidebar's tree, and the selector stays
	$effect(() => {
		const space = wanted.space;
		untrack(() => {
			if (selector.space != null) selector.space = space;
		});
	});
	$effect(() => vm.setSection(section ?? (page.url.pathname.startsWith('/note') ? 'notes' : 'tasks')));
	// another page (the browser's Back too), or a window that has the sidebar: the side menu goes
	const closeMenu = () => (menu.open = false);
	afterNavigate(closeMenu);
	$effect(() => {
		if (!phone.current) closeMenu();
	});
	// the next start opens here
	$effect(() => {
		if (!section || !ui.loaded) return;
		rememberPlace(section, kindFrom(page.url), phone.current ? scope.space : known(selector.space) ? selector.space : null);
	});

	// the frame is in the colour of the space chosen; on a phone, where a note is the whole screen, of the note's, and
	// Profile has the charcoal of all spaces
	const chosen = $derived(ui.spaces.find((r) => r.space.id === scope.space)?.space ?? null);
	const tint = $derived(!phone.current ? chosen : pageTint ?? (section ? chosen : null));
	// all the spaces: in high colour the frame goes through their colours (app.css, data-spectrum)
	const spectrum = $derived(tint ? null : spectrumStyle(ui.spaces.map((r) => r.space)));
	const fullscreen = $derived(phone.current && page.url.pathname.startsWith('/note/'));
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

	// the theme (its colours and typefaces, app.css) and the notes' typeface, on the root; low colour unless the theme is
	// Fireworks, where the spaces' colours are let loose. Kept in this browser, so that the next visit starts in them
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
		void [tint, spectrum, ui.settings.appTheme, ui.settings.theme, phone.current];
		const el = frameEl;
		if (!el) return;
		const media = matchMedia('(prefers-color-scheme: dark)');
		const paint = () =>
			requestAnimationFrame(() => {
				const probe = document.createElement('span');
				probe.style.cssText = 'position:absolute;visibility:hidden;background:var(--frame)';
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

	// ---- the sidebar, on the computer: collapsed to a strip, it comes over the page while the pointer is on the strip ----
	let collapsed = $state(sidebarCollapsed());
	let hovered = $state(false);
	/** On the screen: not collapsed, or come over the page (for the list of the spaces too: S opens it). */
	const sidebarShown = $derived(!collapsed || hovered || selector.open);
	let hovering: ReturnType<typeof setTimeout> | undefined;
	function hover(on: boolean) {
		clearTimeout(hovering);
		// not for a pointer that only crosses the strip, and not away at once for one that slips out of it
		hovering = setTimeout(() => (hovered = on), on ? 90 : 260);
	}
	onDestroy(() => clearTimeout(hovering));
	function toggleSidebar() {
		clearTimeout(hovering);
		hovered = false;
		collapsed = !collapsed;
		rememberSidebar(collapsed);
	}

	/** Add in what is shown: a task in Tasks, and in Notes what its tab has. */
	function addHere() {
		const kind = kindFrom(page.url);
		addWhen = null;
		addMode = section === 'tasks' ? 'task' : kind === 'bookmarks' ? 'bookmark' : 'note';
		addOpen = true;
	}

	const anyDialog = $derived(addOpen || searchOpen || newSpaceOpen || shortcutsOpen || menu.open || welcome);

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
			const to = { t: '/tasks', n: '/notes', b: '/notes?kind=bookmarks', d: '/tasks?view=timeline', f: '/pomodoro', p: '/profile' }[e.key];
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
			case '/':
				e.preventDefault();
				searchText = '';
				searchOpen = true;
				break;
			case '?':
				e.preventDefault();
				shortcutsOpen = true;
				break;
			case 's':
				// the spaces are in the sidebar's selector, or in a phone's side menu
				if (fullscreen) break;
				e.preventDefault();
				if (phone.current) menu.open = true;
				else selector.open = true;
				break;
			case 'b':
				if (phone.current) break;
				e.preventDefault();
				toggleSidebar();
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
	class:collapsed={collapsed && !phone.current}
	bind:this={frameEl}
	data-tint={tint ? '' : undefined}
	data-spectrum={spectrum ? '' : undefined}
	style={tint ? spaceStyle(tint) : (spectrum ?? undefined)}
>
	{#if !phone.current}
		<!-- svelte-ignore a11y_no_static_element_interactions (a hover that shows it; its button and B do the same) -->
		<div class="side" onpointerenter={(e) => collapsed && e.pointerType !== 'touch' && hover(true)} onpointerleave={() => hover(false)}>
			{#if collapsed}
				<button class="open" aria-label="Keep the sidebar open" title="Keep the sidebar open (B)" aria-expanded="false" onclick={toggleSidebar}><Icon name="sidebar" /></button>
			{/if}
			<div class="bar" class:shown={sidebarShown} inert={!sidebarShown}>
				<Sidebar {ui} {section} {scope} oncollapse={collapsed ? undefined : toggleSidebar} />
			</div>
		</div>
	{/if}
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
		{#if phone.current && section && ui.loaded && page.url.searchParams.get('templates') !== '1' && page.url.searchParams.get('archived') !== '1'}
			<!-- a small + over the end of the list, in its space's colour (common/ListButtons.kt) -->
			<button class="fab" class:neutral={!tint} aria-label="Add" onclick={addHere}><Icon name="plus" size={24} /></button>
		{/if}
	</div>
	{#if phone.current && !fullscreen}
		<BottomNav {section} {scope} space={tint} />
	{/if}
</div>

{#if phone.current}
	<SideMenu open={menu.open} onclose={closeMenu}>
		<Sidebar {ui} {section} {scope} onclose={closeMenu} />
	</SideMenu>
{/if}
<!-- Remember N during startup, but wait for the user's settings and spaces before accepting a draft. -->
<AddDialog open={addOpen && ui.loaded && !welcome} mode={addMode} when={addWhen} forNote={addForNote} {scope} onclose={() => (addOpen = false)} />
{#if SearchDialog}<SearchDialog open={searchOpen} text={searchText} onclose={() => (searchOpen = false)} />{/if}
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
		grid-template-columns: 264px minmax(0, 1fr);
		height: 100vh;
		height: 100dvh;
		/* a colour, or the gradient of all the spaces (app.css) */
		background: var(--frame-paint, var(--frame));
		transition: background-color 0.3s ease;
	}
	.side {
		min-height: 0;
		/* the space selector's list goes over the page */
		position: relative;
		z-index: 5;
	}
	.bar {
		height: 100%;
	}
	.frame.collapsed {
		grid-template-columns: 56px minmax(0, 1fr);
	}
	.open {
		position: absolute;
		top: 18px;
		left: 8px;
		width: 40px;
		height: 40px;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--frame-muted);
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.open:hover {
		background: var(--frame-raised);
		color: var(--frame-title);
	}
	/* under its button, over the page */
	.collapsed .bar {
		position: absolute;
		top: 66px;
		bottom: 10px;
		left: 8px;
		width: 264px;
		height: auto;
		border-radius: 24px;
		background: var(--frame-paint, var(--frame));
		box-shadow:
			0 0 0 1px color-mix(in srgb, var(--frame-outline) 40%, transparent),
			0 18px 48px rgba(0, 0, 0, 0.4);
		opacity: 0;
		visibility: hidden;
		transform: translateX(-14px);
		transition:
			opacity 0.15s ease,
			transform 0.15s ease,
			visibility 0s 0.15s;
	}
	.collapsed .bar.shown {
		opacity: 1;
		visibility: visible;
		transform: none;
		transition:
			opacity 0.15s ease,
			transform 0.15s ease;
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
	.fab {
		position: absolute;
		right: 16px;
		bottom: 16px;
		z-index: 4;
		width: 52px;
		height: 52px;
		border: 0;
		border-radius: 16px;
		background: var(--main);
		color: #fff;
		display: flex;
		align-items: center;
		justify-content: center;
		box-shadow: var(--shadow-float);
		transition:
			background-color 0.3s ease,
			transform 0.12s ease;
	}
	.fab.neutral {
		background: var(--accent);
		color: var(--on-accent);
	}
	.fab:active {
		transform: scale(0.94);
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
		:global(.frame:has(.main input:not([type='checkbox']):focus, .main textarea:focus) > .bottom) {
			display: none;
		}
		.banner {
			margin: calc(12px + var(--safe-top)) 16px 0;
		}
	}
</style>
