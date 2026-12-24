<script lang="ts" module>
	import { phone } from '$lib/ui/phone.svelte';

	/** One of a row of choices, or of a group's list: [on] for the one that is so now. */
	export interface MenuOption {
		/** Its name; drawn, unless it has a [short] one or an [icon] (then said only to a screen reader). */
		label: string;
		short?: string;
		icon?: string;
		/** A person's initials, before the name; empty for nobody. */
		badge?: string;
		title?: string;
		on: boolean;
		onclick: () => void;
	}

	/** What a menu holds: commands, a line between groups of them, a row of choices under a caption, a list opened by a command. */
	export type MenuEntry =
		| { kind?: 'item'; label: string; icon: string; /** Its key in the list ("E"). */ hint?: string; checked?: boolean; danger?: boolean; onclick: () => void }
		| { kind: 'rule' }
		| { kind: 'chips'; label: string; options: MenuOption[] }
		| { kind: 'group'; label: string; icon: string; options: MenuOption[] };

	/** A menu to show: where it goes, what it is of (its name, for a screen reader), the colours of its space, what it holds. */
	export interface ContextMenuState {
		x: number;
		y: number;
		label: string;
		style?: string;
		items: MenuEntry[];
	}

	/**
	 * What a right click [e] in a list was on: the element matching [selector] (a row, a card) and where its menu goes.
	 * null when the browser's own menu is the one, with Shift or on words selected there (to copy them), and on a phone,
	 * where a long press is a right click: a task is opened there with a tap, and has everything on its page.
	 */
	export function menuTarget(e: MouseEvent, selector: string): { el: HTMLElement; x: number; y: number } | null {
		if (phone.current || e.shiftKey) return null;
		const el = (e.target as Element | null)?.closest<HTMLElement>(selector);
		if (!el) return null;
		const words = getSelection();
		if (words && !words.isCollapsed && el.contains(words.anchorNode)) return null;
		// the keyboard's menu key (Shift F10) has no pointer, or one elsewhere: the menu goes under the element's start
		const r = el.getBoundingClientRect();
		const inside = e.clientX >= r.left && e.clientX <= r.right && e.clientY >= r.top && e.clientY <= r.bottom;
		return inside ? { el, x: e.clientX, y: e.clientY } : { el, x: r.left + 16, y: r.top + Math.min(r.height, 44) };
	}
</script>

<script lang="ts">
	import { tick } from 'svelte';
	import Icon from './Icon.svelte';
	import { topDialog } from './topDialog.svelte';

	/**
	 * The menu of a right click: from the pointer, the other way where the window ends; it has the keyboard (arrows, Esc)
	 * and gives it back where it was. A click outside, a scroll or any command closes it.
	 */
	let { menu, onclose }: { menu: ContextMenuState | null; onclose: () => void } = $props();

	/** The group open under its command, by its label: none in a menu just opened. */
	let opened = $derived.by<string | null>(() => {
		void menu;
		return null;
	});
	let box = $state<HTMLElement>();

	const ROOM = 8;

	function place(el: HTMLElement, at: { x: number; y: number }) {
		const before = document.activeElement instanceof HTMLElement ? document.activeElement : null;
		// asked for in a dialog, it is over it: out of it, it could be neither seen nor clicked
		const dialog = topDialog.current;
		if (dialog && !dialog.contains(el)) dialog.append(el.parentElement!);
		/** Where it opened upwards from: a group opened then makes it grow up, not past the pointer. */
		let bottom: number | null = null;
		const put = ({ x, y }: { x: number; y: number }) => {
			const w = el.offsetWidth;
			const h = el.offsetHeight;
			const left = x + w > innerWidth - ROOM;
			const up = y + h > innerHeight - ROOM && y - h >= ROOM;
			bottom = up ? y : null;
			el.style.left = `${Math.max(ROOM, left ? x - w : x)}px`;
			el.style.top = `${Math.max(ROOM, Math.min(up ? y - h : y, innerHeight - h - ROOM))}px`;
			el.style.transformOrigin = `${left ? 'right' : 'left'} ${up ? 'bottom' : 'top'}`;
		};
		put(at);
		// taller with a group open: still inside the window
		const grown = new ResizeObserver(() => {
			const h = el.offsetHeight;
			const top = bottom != null ? bottom - h : parseFloat(el.style.top);
			el.style.top = `${Math.max(ROOM, Math.min(top, innerHeight - h - ROOM))}px`;
		});
		grown.observe(el);
		// the menu has the keyboard, no command chosen yet: the arrows choose one
		el.focus({ preventScroll: true });
		return {
			update: put,
			destroy() {
				grown.disconnect();
				// back where it was, unless what was chosen took it (a dialog)
				const now = document.activeElement;
				if (before?.isConnected && (now === document.body || now === null || el.contains(now))) before.focus({ preventScroll: true });
			}
		};
	}

	function pick(action: () => void) {
		onclose();
		action();
	}

	/** A row, as the arrows go: a command, a row of choices (its chosen one first), a group's option. */
	function focusRow(row: HTMLElement | undefined) {
		if (!row) return;
		(row instanceof HTMLButtonElement ? row : (row.querySelector<HTMLElement>('button.on') ?? row.querySelector<HTMLElement>('button')))?.focus();
	}

	async function openGroup(label: string) {
		opened = label;
		await tick();
		box?.querySelector<HTMLElement>('.sub button.on, .sub button')?.focus();
	}

	function onkeydown(e: KeyboardEvent) {
		// the menu has the keyboard: the page's own keys (N, /, J…) wait until it is closed
		e.stopPropagation();
		if (!box) return;
		const rows = [...box.querySelectorAll<HTMLElement>('[data-row]')];
		const focused = document.activeElement as HTMLElement | null;
		const row = focused?.closest<HTMLElement>('[data-row]') ?? null;
		const at = row ? rows.indexOf(row) : -1;
		const group = focused?.dataset.group;
		switch (e.key) {
			case 'Escape':
			case 'Tab':
				e.preventDefault();
				onclose();
				break;
			case 'ArrowDown':
				e.preventDefault();
				focusRow(rows[(at + 1) % rows.length]);
				break;
			case 'ArrowUp':
				e.preventDefault();
				focusRow(rows[(at - 1 + rows.length) % rows.length]);
				break;
			case 'Home':
			case 'End':
				e.preventDefault();
				focusRow(rows[e.key === 'Home' ? 0 : rows.length - 1]);
				break;
			case 'ArrowRight':
			case 'ArrowLeft': {
				e.preventDefault();
				const right = e.key === 'ArrowRight';
				if (group != null) {
					if (right) void openGroup(group);
					else opened = null;
				} else if (focused?.closest('.sub') && !right) {
					// out of the group's list, to its command
					opened = null;
					void tick().then(() => box?.querySelector<HTMLElement>(`[data-group="${CSS.escape(focused.closest<HTMLElement>('.sub')!.dataset.of!)}"]`)?.focus());
				} else if (row && !(row instanceof HTMLButtonElement)) {
					const chips = [...row.querySelectorAll<HTMLElement>('button')];
					chips[(chips.indexOf(focused!) + (right ? 1 : -1) + chips.length) % chips.length]?.focus();
				}
				break;
			}
		}
	}

	/** A right click outside: this menu goes, and the click is made again on what was under it (its menu, then). */
	async function again(e: MouseEvent) {
		e.preventDefault();
		onclose();
		await tick();
		document
			.elementFromPoint(e.clientX, e.clientY)
			?.dispatchEvent(new MouseEvent('contextmenu', { bubbles: true, cancelable: true, clientX: e.clientX, clientY: e.clientY }));
	}
</script>

<svelte:window onresize={() => menu && onclose()} onblur={() => menu && onclose()} />

{#if menu}
	<div class="layer">
		<!-- a click outside closes it, and does nothing to what is under it -->
		<button type="button" class="cover" aria-label="Close" tabindex="-1" onclick={onclose} oncontextmenu={again} onwheel={onclose}></button>
		<div bind:this={box} class="menu" role="menu" tabindex="-1" aria-label={menu.label} style={menu.style} use:place={{ x: menu.x, y: menu.y }} {onkeydown}>
			{#each menu.items as item, i (i)}
				{#if item.kind === 'rule'}
					<div class="rule" role="separator"></div>
				{:else if item.kind === 'chips'}
					<div class="chips" role="group" aria-label={item.label} data-row>
						<span class="caption" aria-hidden="true">{item.label}</span>
						<span class="options">
							{#each item.options as o (o.label)}
								<button type="button" role="menuitemradio" aria-checked={o.on} class:on={o.on} class:icon={o.icon} title={o.title} aria-label={o.icon || o.short ? o.label : undefined} onclick={() => pick(o.onclick)}
									>{#if o.icon}<Icon name={o.icon} size={16} />{:else}{o.short ?? o.label}{/if}</button
								>
							{/each}
						</span>
					</div>
				{:else if item.kind === 'group'}
					{@const open = opened === item.label}
					{@const now = item.options.find((o) => o.on)}
					<button type="button" role="menuitem" aria-expanded={open} class="command" class:open data-row data-group={item.label} onclick={() => (opened = open ? null : item.label)}>
						<Icon name={item.icon} size={18} /><span class="label">{item.label}</span>
						{#if now && !open}<span class="now">{now.label}</span>{/if}
						<span class="chev"><Icon name="chevronDown" size={16} /></span>
					</button>
					{#if open}
						<div class="sub" role="group" aria-label={item.label} data-of={item.label}>
							{#each item.options as o (o.label)}
								<button type="button" role="menuitemradio" aria-checked={o.on} class:on={o.on} data-row onclick={() => pick(o.onclick)}>
									<span class="badge" class:nobody={!o.badge}>{o.badge ?? ''}</span><span class="label">{o.label}</span>
									{#if o.on}<span class="tick"><Icon name="check" size={16} /></span>{/if}
								</button>
							{/each}
						</div>
					{/if}
				{:else}
					<button type="button" role={item.checked == null ? 'menuitem' : 'menuitemcheckbox'} aria-checked={item.checked} class="command" class:danger={item.danger} data-row onclick={() => pick(item.onclick)}>
						<Icon name={item.icon} size={18} /><span class="label">{item.label}</span>
						{#if item.checked}<span class="tick"><Icon name="check" size={16} /></span>{/if}
						{#if item.hint}<span class="kbd">{item.hint}</span>{/if}
					</button>
				{/if}
			{/each}
		</div>
	</div>
{/if}

<style>
	.layer {
		display: contents;
	}
	.cover {
		position: fixed;
		inset: 0;
		z-index: 19;
		border: 0;
		background: none;
		cursor: default;
	}
	.menu {
		position: fixed;
		z-index: 20;
		min-width: 236px;
		max-width: 300px;
		max-height: calc(100vh - 16px);
		overflow-y: auto;
		overscroll-behavior: contain;
		padding: 6px;
		border-radius: 16px;
		background: var(--elevated);
		color: var(--text);
		box-shadow: var(--shadow-menu);
		display: flex;
		flex-direction: column;
		scrollbar-width: thin;
		animation: menu-in 0.12s cubic-bezier(0.2, 0.9, 0.3, 1);
	}
	@keyframes menu-in {
		from {
			opacity: 0;
			transform: scale(0.96);
		}
	}
	.menu:focus {
		outline: none;
	}
	button {
		border: 0;
		background: none;
		color: inherit;
		font: inherit;
		text-align: left;
	}
	button:focus-visible {
		outline: none;
	}
	.command,
	.sub button {
		display: flex;
		align-items: center;
		gap: 12px;
		min-height: 36px;
		padding: 0 10px;
		border-radius: 10px;
		font-size: 14.5px;
		flex: none;
	}
	.command :global(.ico) {
		color: var(--muted);
		flex: none;
	}
	.label {
		flex: 1;
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.command:hover,
	.command:focus-visible,
	.command.open,
	.sub button:hover,
	.sub button:focus-visible {
		background: var(--chip);
	}
	.command .kbd {
		margin-left: 8px;
	}
	.danger,
	.danger :global(.ico) {
		color: var(--danger);
	}
	.danger:hover,
	.danger:focus-visible {
		background: color-mix(in srgb, var(--danger) 12%, transparent);
	}
	.rule {
		height: 1px;
		margin: 5px 10px;
		background: var(--line);
		flex: none;
	}
	/* a caption, and its choices under it in one row */
	.chips {
		display: flex;
		flex-direction: column;
		gap: 6px;
		padding: 6px 10px 8px;
		flex: none;
	}
	.caption {
		font-size: 12px;
		font-weight: 600;
		letter-spacing: 0.02em;
		color: var(--faint);
	}
	.options {
		display: flex;
		flex-wrap: wrap;
		gap: 5px;
	}
	.options button {
		height: 28px;
		min-width: 38px;
		padding: 0 11px;
		border-radius: 999px;
		box-shadow: inset 0 0 0 1px var(--line);
		font-size: 13px;
		font-weight: 600;
		display: flex;
		align-items: center;
		justify-content: center;
		white-space: nowrap;
		transition: background 0.1s ease;
	}
	.options button.icon {
		width: 28px;
		min-width: 0;
		padding: 0;
		color: var(--muted);
	}
	.options button:hover,
	.options button:focus-visible {
		background: var(--chip);
	}
	.options button.on {
		background: var(--main);
		color: #fff;
		box-shadow: none;
	}
	.options button:focus-visible {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	/* the group's command: what is chosen now beside it, and its chevron turning as it opens */
	.now {
		font-size: 13px;
		color: var(--muted);
		max-width: 96px;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.chev {
		display: flex;
		transition: transform 0.15s ease;
	}
	.open .chev {
		transform: rotate(180deg);
	}
	.sub {
		display: flex;
		flex-direction: column;
		padding: 2px 0 4px;
	}
	/* its options start where the commands' words do */
	.sub button {
		padding-left: 36px;
		gap: 10px;
		min-height: 34px;
		font-size: 14px;
	}
	.badge {
		width: 22px;
		height: 22px;
		border-radius: 50%;
		background: var(--neutral-container);
		font-size: 10px;
		font-weight: 700;
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.badge.nobody {
		background: none;
		box-shadow: inset 0 0 0 1.5px var(--handle);
	}
	.sub .on .badge:not(.nobody) {
		background: var(--main);
		color: #fff;
	}
	.tick {
		display: flex;
		color: var(--main);
	}
</style>
