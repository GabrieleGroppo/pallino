<script lang="ts">
	import type { Snippet } from 'svelte';
	import { page } from '$app/state';
	import { ALL } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import WorkspaceBar from '$lib/ui/shell/WorkspaceBar.svelte';

	let {
		title,
		subtitle = '',
		lead,
		tabs,
		actions,
		rows
	}: {
		title: string;
		subtitle?: string;
		lead?: Snippet;
		tabs?: Snippet;
		actions?: Snippet;
		rows?: Snippet;
	} = $props();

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

<WorkspaceBar scope={ALL} section="home" utility={page.url.pathname.split('/')[1]} />

<header class="head">
	{#if phone.current && !lead}
		<div class="appbar">
			<div class="small">
				<h1>{title}</h1>
				{#if subtitle}<p>{subtitle}</p>{/if}
			</div>
			{@render pageActions()}
		</div>
	{:else}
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
	{/if}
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
	/* a phone's title, in its bar: one line, the subtitle smaller under it */
	.small {
		flex: 1;
		min-width: 0;
		padding: 0 4px;
		display: flex;
		flex-direction: column;
		justify-content: center;
	}
	.small h1 {
		font-family: inherit;
		font-size: 20px;
		line-height: 1.3;
		font-weight: 700;
		letter-spacing: 0;
		padding: 0;
	}
	.small p {
		font-size: 12.5px;
		line-height: 1.3;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	@media (max-width: 860px) {
		.head {
			padding: 10px 0 12px;
			gap: 0;
		}
		.top {
			min-height: 0;
			overflow: hidden;
			flex-wrap: nowrap;
			align-items: flex-start;
			padding: 10px 20px 4px 24px;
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
			padding-top: 12px;
		}
		.tabs {
			padding: 0 20px;
		}
	}
</style>
