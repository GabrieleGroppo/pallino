<script lang="ts">
	import Icon from './Icon.svelte';

	/** Takes a list back to its top, on its bottom left, once it has scrolled (common/ListButtons.kt). On a phone. */
	let { shown, onclick }: { shown: boolean; onclick: () => void } = $props();
</script>

<button class="top" class:shown aria-label="Back to the top" tabindex={shown ? 0 : -1} aria-hidden={!shown} {onclick}><Icon name="chevronUp" size={22} /></button>

<style>
	.top {
		position: absolute;
		left: 16px;
		bottom: 18px;
		z-index: 4;
		width: 44px;
		height: 44px;
		border: 0;
		border-radius: 50%;
		background: var(--elevated);
		color: var(--text);
		box-shadow: var(--shadow-float);
		display: none;
		align-items: center;
		justify-content: center;
		opacity: 0;
		transform: scale(0.6);
		pointer-events: none;
		transition:
			opacity 0.18s ease,
			transform 0.18s ease;
	}
	.shown {
		opacity: 1;
		transform: none;
		pointer-events: auto;
	}
	@media (max-width: 860px) {
		.top {
			display: flex;
		}
	}
</style>
