<script lang="ts" generics="T extends string | number">
	/** A filter's choices as chips, the chosen one filled (Chips.kt, FilterChoices): what can be chosen is all in sight. */
	let { title, choices, value, onpick }: { title: string; choices: { value: T; label: string }[]; value: T; onpick: (v: T) => void } = $props();
	const id = $props.id();
</script>

<div class="choices" role="radiogroup" aria-labelledby={id}>
	<span class="title" {id}>{title}</span>
	<div class="wrap">
		{#each choices as c (c.value)}
			<button type="button" role="radio" aria-checked={c.value === value} onclick={() => onpick(c.value)}>{c.label}</button>
		{/each}
	</div>
</div>

<style>
	.choices {
		display: flex;
		flex-direction: column;
		gap: 8px;
	}
	.title {
		font-size: 13.5px;
		font-weight: 500;
		color: var(--muted);
	}
	.wrap {
		display: flex;
		flex-wrap: wrap;
		gap: 7px;
	}
	button {
		height: 34px;
		padding: 0 13px;
		border-radius: 9px;
		border: 1px solid var(--handle);
		background: var(--elevated);
		color: var(--text);
		font-size: 14px;
		font-weight: 500;
	}
	button:hover {
		border-color: var(--pick, var(--accent));
	}
	button[aria-checked='true'] {
		background: var(--pick, var(--accent));
		border-color: var(--pick, var(--accent));
		color: var(--on-pick, var(--on-accent));
	}
	@media (max-width: 860px) {
		button {
			height: 42px;
			padding: 0 16px;
			border-radius: 12px;
		}
	}
</style>
