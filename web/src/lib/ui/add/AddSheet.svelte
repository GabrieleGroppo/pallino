<script lang="ts">
	import { tick } from 'svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import LineField from '$lib/ui/pool/LineField.svelte';
	import SmallMenu from '$lib/ui/pool/SmallMenu.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import Offers from './Offers.svelte';
	import TaskChips from './TaskChips.svelte';

	/**
	 * Where a task is written on a phone, as on Android: its words, all it can have, and the space it goes to, over the
	 * keyboard. Enter adds the task and stays for another.
	 */
	const { vm, add } = shell();

	let field = $state<HTMLTextAreaElement>();
	let spaces = $state<{ anchor: HTMLElement; keys: boolean } | null>(null);
	/** Where it goes: chosen, else what the words call for. */
	const goes = $derived(add.target?.space ?? null);

	const close = () => (add.open = false);
	async function back() {
		await tick();
		const at = add.caret ?? add.text.length;
		field?.focus();
		field?.setSelectionRange(at, at);
	}
	function pick(space: typeof add.picked) {
		add.picked = space;
		spaces = null;
		void back();
	}
</script>

<Dialog open={add.open} label="New task" onclose={close}>
	<div class="new" role="group" aria-label="New task">
		<div class="words">
			<LineField
				bind:el={field}
				value={add.text}
				marks={add.line.marks}
				label="The new task"
				hint="What needs doing?"
				size={20}
				maxRows={5}
				autofocus
				onwrite={(t) => add.write(t)}
				ontyped={() => add.goSaid() && void back()}
				oncaret={(at) => (add.caret = at)}
				onenter={() => void add.addTask()}
			/>
			<button class="close" aria-label="Close" onclick={close}><Icon name="close" size={19} /></button>
		</div>
		<!-- what the word being typed may be comes where the chips are: nothing moves -->
		{#if add.offers}
			<Offers onback={back} />
		{:else}
			<TaskChips line={add.line} tags={vm.pool.tagsIn(vm.place)} space={goes} today={vm.today} now={vm.now} onwrite={(t) => add.put(t)} onback={back} />
		{/if}
		<div class="foot">
			{#if goes && vm.pool.spaces.length > 1}
				<button
					type="button"
					class="goes"
					style={spaceStyle(goes)}
					aria-label={`Goes in ${goes.name}`}
					aria-haspopup="menu"
					aria-expanded={spaces != null}
					onpointerdown={(e) => e.preventDefault()}
					onclick={(e) => (spaces = spaces ? null : { anchor: e.currentTarget, keys: e.detail === 0 })}
				>
					<SpaceIcon space={goes} size={16} />{goes.name}<Icon name="chevronDown" size={15} />
				</button>
			{/if}
			<span class="room"></span>
			<button class="add" aria-label="Add task" disabled={!add.ready} onpointerdown={(e) => e.preventDefault()} onclick={() => void add.addTask()}><Icon name="arrowUp" size={21} strokeWidth={2.4} /></button>
		</div>
	</div>
	{#if spaces}
		<SmallMenu
			anchor={spaces.anchor}
			label="Goes in"
			keys={spaces.keys}
			up
			choices={[
				...vm.pool.spaces.map((s) => ({ label: s.name, space: s, on: s.id === goes?.id, onpick: () => pick(s.id) })),
				...(add.picked == null ? [] : [{ label: 'Let Pallino choose', quiet: true, onpick: () => pick(null) }])
			]}
			onclose={() => (spaces = null)}
		/>
	{/if}
</Dialog>

<style>
	.new {
		display: flex;
		flex-direction: column;
		gap: 14px;
		padding: 18px 14px 14px 20px;
	}
	.words {
		display: flex;
		align-items: flex-start;
		gap: 8px;
		min-height: 34px;
	}
	.words :global(.field) {
		padding-top: 3px;
	}
	.close {
		width: 44px;
		height: 44px;
		margin: -6px -4px 0 0;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--muted);
		display: grid;
		place-items: center;
		flex: none;
	}
	.foot {
		display: flex;
		align-items: center;
		gap: 8px;
	}
	.goes {
		height: 44px;
		padding: 0 14px;
		border: 0;
		border-radius: 999px;
		background: var(--tint);
		color: var(--ink);
		font-size: 15px;
		font-weight: 600;
		display: flex;
		align-items: center;
		gap: 7px;
	}
	.room {
		flex: 1;
	}
	.add {
		width: 48px;
		height: 48px;
		border: 0;
		border-radius: 50%;
		background: var(--accent);
		color: var(--on-accent);
		display: grid;
		place-items: center;
	}
	.add:disabled {
		background: var(--chip);
		color: var(--faint);
	}
</style>
