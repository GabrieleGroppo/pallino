<script lang="ts">
	import type { Snippet } from 'svelte';
	import { shell } from '$lib/ui/context';
	import Icon from './Icon.svelte';

	let { title, subtitle = '', actions }: { title: string; subtitle?: string; actions?: Snippet } = $props();
	const { toggleMenu } = shell();
</script>

<header class="head">
	<button class="menu" aria-label="Menu" onclick={toggleMenu}><Icon name="lists" /></button>
	<div class="titles">
		<h1>{title}</h1>
		{#if subtitle}<p>{subtitle}</p>{/if}
	</div>
	{#if actions}
		<div class="actions" role="group" aria-label="Filters">{@render actions()}</div>
	{/if}
</header>

<style>
	.head {
		padding: 36px 40px 32px;
		display: flex;
		flex-wrap: wrap;
		align-items: flex-end;
		justify-content: space-between;
		gap: 20px;
		flex: none;
	}
	.titles {
		min-width: 0;
		flex: 1 1 280px;
	}
	h1 {
		margin: 0;
		font-size: 52px;
		line-height: 1.05;
		font-weight: 700;
		letter-spacing: -1px;
		color: var(--frame-title);
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	p {
		margin: 8px 0 0;
		font-size: 17px;
		color: var(--frame-muted);
	}
	.actions {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 8px;
	}
	.menu {
		display: none;
		width: 44px;
		height: 44px;
		border-radius: 50%;
		border: 0;
		background: var(--frame-raised);
		color: var(--frame-title);
		align-items: center;
		justify-content: center;
		align-self: flex-start;
	}
	@media (max-width: 860px) {
		.head {
			padding: 20px 16px 20px;
		}
		.menu {
			display: flex;
		}
		h1 {
			font-size: 36px;
		}
	}
</style>
