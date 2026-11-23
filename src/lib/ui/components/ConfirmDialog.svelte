<script lang="ts">
	import Dialog from './Dialog.svelte';

	/** A question with its answers; the first answer is the one Enter picks. */
	let {
		open,
		title,
		message = '',
		choices,
		onclose
	}: {
		open: boolean;
		title: string;
		message?: string;
		choices: { label: string; danger?: boolean; action: () => void }[];
		onclose: () => void;
	} = $props();
</script>

<Dialog {open} label={title} {onclose} width={440}>
	<div class="box">
		<h2>{title}</h2>
		{#if message}<p>{message}</p>{/if}
		<div class="choices">
			<button class="ghost" onclick={onclose}>Cancel</button>
			{#each choices as c, i (c.label)}
				<!-- svelte-ignore a11y_autofocus -->
				<button
					class:danger={c.danger}
					class="choice"
					autofocus={i === 0}
					onclick={() => {
						onclose();
						c.action();
					}}>{c.label}</button
				>
			{/each}
		</div>
	</div>
</Dialog>

<style>
	.box {
		padding: 24px 28px;
	}
	h2 {
		margin: 0 0 8px;
		font-size: 21px;
	}
	p {
		margin: 0 0 8px;
		color: var(--muted);
		font-size: 15px;
	}
	.choices {
		display: flex;
		flex-wrap: wrap;
		justify-content: flex-end;
		gap: 8px;
		margin-top: 18px;
	}
	button {
		height: 42px;
		padding: 0 18px;
		border-radius: 999px;
		border: 0;
		font-weight: 500;
		font-size: 15px;
	}
	.ghost {
		background: transparent;
		color: var(--muted);
	}
	.choice {
		background: var(--accent);
		color: var(--on-accent);
	}
	.danger {
		background: var(--danger);
		color: #fff;
	}
</style>
