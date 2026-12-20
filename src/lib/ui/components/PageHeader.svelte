<script lang="ts">
	import type { Snippet } from 'svelte';
	import { page } from '$app/state';
	import { shell } from '$lib/ui/context';
	import { phone } from '$lib/ui/phone.svelte';
	import Icon from './Icon.svelte';
	import MoreMenu from './MoreMenu.svelte';

	/**
	 * The top of a page, on the frame: its title, its [actions], the [tabs] of its views, and [rows] of more chips. On a
	 * phone a bar over it has the side menu's button, the [actions], Search and the ⋯, in the same places on every page:
	 * the ⋯ has what the page has [more], then the places a phone has no other way to (the bar at the bottom has Tasks and
	 * Notes, the side menu the spaces). The big title under it goes out of the way as the list scrolls ([collapsed]), and
	 * the bar has it then, small.
	 */
	let {
		title,
		subtitle = '',
		collapsed = false,
		lead,
		tabs,
		actions,
		rows,
		more = []
	}: {
		title: string;
		subtitle?: string;
		collapsed?: boolean;
		lead?: Snippet;
		tabs?: Snippet;
		actions?: Snippet;
		rows?: Snippet;
		/** What the page has in a phone's ⋯, before the places. */
		more?: MenuItem[];
	} = $props();

	type MenuItem = { label: string; icon: string; href?: string; onclick?: () => void };

	const { menu, openSearch } = shell();

	const PLACES: MenuItem[] = [
		{ label: 'Pomodoro', icon: 'tomato', href: '/pomodoro' },
		{ label: 'Trash', icon: 'trash', href: '/trash' }
	];
	/** A phone's ⋯: the page's, then the places but the one it is. */
	const overflow = $derived([...more, ...PLACES.filter((p) => p.href !== page.url.pathname && !more.some((m) => m.label === p.label))]);

	// on a phone the tabs scroll: the one chosen comes into sight
	let tabsEl = $state<HTMLDivElement>();
	$effect(() => {
		void page.url.search;
		const box = tabsEl;
		if (!box || !phone.current) return;
		const raf = requestAnimationFrame(() => {
			const on = box.querySelector<HTMLElement>('[aria-pressed="true"]');
			if (on) box.scrollTo({ left: on.offsetLeft - box.offsetLeft - (box.clientWidth - on.offsetWidth) / 2, behavior: 'smooth' });
		});
		return () => cancelAnimationFrame(raf);
	});
</script>

{#snippet pageActions()}
	{#if actions}
		<div class="actions" role="group" aria-label="Filters">{@render actions()}</div>
	{/if}
{/snippet}

<header class="head" class:collapsed>
	{#if phone.current}
		<div class="appbar">
			<button class="round" aria-label="Menu" aria-haspopup="dialog" aria-expanded={menu.open} onclick={() => (menu.open = !menu.open)}><Icon name="menu" size={22} /></button>
			<span class="small" aria-hidden={!collapsed}>{title}</span>
			{@render pageActions()}
			<button class="round" aria-label="Search" onclick={() => openSearch()}><Icon name="search" size={22} /></button>
			{#if overflow.length > 0}<MoreMenu items={overflow} />{/if}
		</div>
	{/if}
	<div class="fold">
		<div class="top" class:with-lead={lead}>
			{#if lead}{@render lead()}{/if}
			<div class="titles">
				<h1>{title}</h1>
				{#if subtitle}<p>{subtitle}</p>{/if}
			</div>
			{#if !phone.current}{@render pageActions()}{/if}
		</div>
	</div>
	{#if tabs}
		<div class="bar">
			<div class="tabs scroll-row" role="group" aria-label="Views" bind:this={tabsEl}>{@render tabs()}</div>
		</div>
	{/if}
	{#if rows}{@render rows()}{/if}
</header>

<style>
	.head {
		padding: 22px 24px 18px 20px;
		display: flex;
		flex-direction: column;
		gap: 16px;
		flex: none;
	}
	.top {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		justify-content: space-between;
		gap: 12px 20px;
	}
	.titles {
		min-width: 0;
		flex: 1 1 280px;
		display: flex;
		flex-wrap: wrap;
		align-items: baseline;
		gap: 2px 14px;
	}
	h1 {
		margin: 0;
		padding-bottom: 0.08em;
		/* the theme's typeface for big titles: Literata, a warm serif, in Pallino */
		font-family: var(--display-font);
		font-size: 38px;
		line-height: 1.28;
		font-weight: 600;
		letter-spacing: -0.4px;
		color: var(--frame-title);
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
		max-width: 100%;
	}
	p {
		margin: 0;
		font-size: 15px;
		color: var(--frame-muted);
	}
	.actions {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 8px;
	}
	/* a page with nothing of its own there (on a phone, where its views are in the ⋯) */
	.actions:empty {
		display: none;
	}
	.bar {
		display: flex;
		align-items: center;
		gap: 8px;
		min-width: 0;
	}
	.tabs {
		flex: 1;
		min-width: 0;
	}
	.appbar {
		display: flex;
		align-items: center;
		gap: 8px;
		padding: 0 20px;
	}
	.round {
		width: 44px;
		height: 44px;
		border: 0;
		border-radius: 50%;
		background: var(--frame-strong);
		color: var(--frame-title);
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.round:hover {
		background: var(--frame-strong-hover);
	}
	/* the title, once the big one is out of the way */
	.small {
		flex: 1;
		min-width: 0;
		padding: 0 6px;
		font-size: 20px;
		line-height: 1.35;
		font-weight: 700;
		color: var(--frame-title);
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
		opacity: 0;
		transform: translateY(6px);
		transition:
			opacity 0.16s ease,
			transform 0.22s ease;
	}
	.collapsed .small {
		opacity: 1;
		transform: none;
	}
	@media (max-width: 860px) {
		.head {
			padding: calc(10px + var(--safe-top)) 0 18px;
			gap: 0;
		}
		/* the title's room closes from the bottom, its words fading as they go */
		.fold {
			display: grid;
			grid-template-rows: 1fr;
			transition:
				grid-template-rows 0.22s ease,
				opacity 0.16s ease;
		}
		.collapsed .fold {
			grid-template-rows: 0fr;
			opacity: 0;
			visibility: hidden;
			transition:
				grid-template-rows 0.22s ease,
				opacity 0.16s ease,
				visibility 0s 0.22s;
		}
		.top {
			min-height: 0;
			overflow: hidden;
			flex-wrap: nowrap;
			align-items: flex-start;
			padding: 10px 20px 4px 24px;
			gap: 12px;
		}
		.collapsed .top {
			padding-top: 0;
			padding-bottom: 0;
		}
		.head :global(.lead) {
			flex: none;
		}
		.titles {
			flex-direction: column;
			flex-wrap: nowrap;
			align-items: stretch;
			gap: 2px;
			flex: 1 1 0;
		}
		h1 {
			font-size: 40px;
			line-height: 1.25;
			letter-spacing: -0.3px;
		}
		p {
			font-size: 14px;
		}
		/* beside a picture: two lines, smaller */
		.with-lead {
			align-items: center;
		}
		.with-lead h1 {
			font-size: 26px;
			line-height: 1.24;
			padding-bottom: 0;
			white-space: normal;
			display: -webkit-box;
			-webkit-box-orient: vertical;
			-webkit-line-clamp: 2;
			line-clamp: 2;
			overflow-wrap: anywhere;
		}
		.actions {
			flex-wrap: nowrap;
			flex: none;
		}
		.bar {
			padding-top: 14px;
			transition: padding-top 0.22s ease;
		}
		.collapsed .bar {
			padding-top: 10px;
		}
		.tabs {
			padding: 0 20px;
		}
	}
</style>
