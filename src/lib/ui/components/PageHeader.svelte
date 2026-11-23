<script lang="ts">
	import type { Snippet } from 'svelte';
	import { page } from '$app/state';
	import { shell } from '$lib/ui/context';
	import { phone } from '$lib/ui/phone.svelte';
	import Icon from './Icon.svelte';

	/**
	 * The top of a page, on the frame: its title, its [actions], the [tabs] of its views, and [rows] of more chips. On a
	 * phone a bar over it has the side menu's button, Search and the [actions]; the big title under it goes out of the way
	 * as the list scrolls ([collapsed]), and the bar has it then, small.
	 */
	let {
		title,
		subtitle = '',
		collapsed = false,
		lead,
		tabs,
		actions,
		rows
	}: { title: string; subtitle?: string; collapsed?: boolean; lead?: Snippet; tabs?: Snippet; actions?: Snippet; rows?: Snippet } = $props();

	const { menu, openSearch } = shell();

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
			<button class="round" aria-label="Search" onclick={() => openSearch()}><Icon name="search" size={22} /></button>
			{@render pageActions()}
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
		font-size: 38px;
		line-height: 1.15;
		font-weight: 700;
		letter-spacing: -0.8px;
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
			padding: 10px 20px 0 24px;
			gap: 12px;
		}
		.collapsed .top {
			padding-top: 0;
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
			line-height: 44px;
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
			line-height: 1.15;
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
			padding-top: 16px;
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
