<script lang="ts">
	import type { Snippet } from 'svelte';
	import { page } from '$app/state';
	import { sectionOf } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import SpaceSelector from '$lib/ui/shell/SpaceSelector.svelte';

	/**
	 * The top of a page, on the frame: its title, its [actions], the [tabs] of its views, and [rows] of more chips. On a
	 * phone it is the Android app's header: the big title goes out of the way as the list scrolls ([collapsed]), and the
	 * space selector stays with the tabs.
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

	const selector = $derived(phone.current && sectionOf(page.url.pathname) != null);
</script>

<header class="head" class:collapsed>
	<div class="fold">
		<div class="top" class:with-lead={lead}>
			{#if lead}{@render lead()}{/if}
			<div class="titles">
				<h1>{title}</h1>
				{#if subtitle}<p>{subtitle}</p>{/if}
			</div>
			{#if actions}
				<div class="actions" role="group" aria-label="Filters">{@render actions()}</div>
			{/if}
		</div>
	</div>
	{#if tabs || selector}
		<div class="bar">
			{#if selector}<SpaceSelector look="pill" />{/if}
			{#if tabs}<div class="tabs scroll-row" role="group" aria-label="Views" bind:this={tabsEl}>{@render tabs()}</div>{/if}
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
	@media (max-width: 860px) {
		.head {
			padding: calc(16px + var(--safe-top)) 0 20px;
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
			padding: 0 20px 0 24px;
			gap: 12px;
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
			padding-left: 20px;
			padding-top: 18px;
			transition: padding-top 0.22s ease;
		}
		.collapsed .bar {
			padding-top: 0;
		}
		.tabs {
			padding-right: 20px;
			/* what is under the selector's side fades instead of being cut */
			mask-image: linear-gradient(90deg, transparent 0, #000 10px, #000 calc(100% - 24px), transparent 100%);
			margin-left: -8px;
			padding-left: 8px;
		}
	}
</style>
