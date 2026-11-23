<script lang="ts">
	import Icon from '$lib/ui/components/Icon.svelte';

	/** The last row of a list of names: one more, with Enter or its +. */
	let { label, onadd }: { label: string; onadd: (name: string) => void } = $props();
	let name = $state('');
	let field = $state<HTMLInputElement>();
</script>

<form
	onsubmit={(e) => {
		e.preventDefault();
		const typed = name.trim();
		name = '';
		if (typed) onadd(typed);
		else field?.focus();
	}}
>
	<button class="plus" aria-label={label}><Icon name="plus" size={18} /></button>
	<input bind:this={field} bind:value={name} placeholder={label} aria-label={label} enterkeyhint="done" autocomplete="off" />
</form>

<style>
	form {
		display: flex;
		align-items: center;
		min-height: 44px;
	}
	.plus {
		width: 44px;
		height: 44px;
		border: 0;
		padding: 0;
		background: none;
		color: var(--faint);
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.plus:hover {
		color: var(--text);
	}
	input {
		flex: 1;
		min-width: 0;
		height: 44px;
		border: 0;
		padding: 0 12px 0 0;
		background: none;
		outline: none;
		font-size: 15px;
	}
</style>
