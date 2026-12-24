<script lang="ts">
	import { shell } from '$lib/ui/context';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { phone } from '$lib/ui/phone.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import LineField from './LineField.svelte';
	import SmallMenu from './SmallMenu.svelte';
	import Suggestions from './Suggestions.svelte';
	import TaskChips from './TaskChips.svelte';

	/**
	 * Where a task is written: its words, all it can have, and the space it goes to. It has the same words as the line:
	 * what was looked for there is here, and what is left here is there. Enter adds the task and stays for another.
	 */
	const { vm, line } = shell();

	let field = $state<HTMLTextAreaElement>();
	let spaces = $state<{ anchor: HTMLElement; keys: boolean } | null>(null);
	/** Where it goes: chosen, else what the words call for. */
	const goes = $derived(line.target?.space ?? null);

	const close = () => (line.adding = false);
	const back = () => field?.focus();
</script>

<div class="new" role="group" aria-label="New task">
	<div class="words">
		<LineField
			bind:el={field}
			value={line.text}
			marks={line.line.marks}
			label="The new task"
			hint="What needs doing?"
			size={phone.current ? 20 : 19}
			maxRows={5}
			autofocus
			onwrite={(t) => line.write(t)}
			onenter={() => void line.enter()}
		/>
		<button class="close" aria-label="Close" title="Close (Esc)" onclick={close}><Icon name="close" size={19} /></button>
	</div>
	<!-- what a "#" or an "@" being typed may be comes where the chips are: nothing moves -->
	{#if line.typed.length > 0}
		<Suggestions onback={back} />
	{:else}
		<TaskChips line={line.line} tags={vm.pool.tagsIn(line.place)} space={goes} today={vm.today} now={vm.now} up={phone.current} onwrite={(t) => (line.text = t)} onback={back} />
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
		<button class="add" aria-label="Add task" title="Add task (Enter)" disabled={!line.writing} onpointerdown={(e) => e.preventDefault()} onclick={() => void line.enter()}><Icon name="arrowUp" size={21} strokeWidth={2.4} /></button>
	</div>
</div>
{#if spaces}
	<SmallMenu
		anchor={spaces.anchor}
		label="Goes in"
		keys={spaces.keys}
		up={phone.current}
		choices={[
			...vm.pool.spaces.map((s) => ({
				label: s.name,
				space: s,
				on: s.id === goes?.id,
				onpick: () => {
					line.picked = s.id;
					spaces = null;
					back();
				}
			})),
			...(line.picked == null
				? []
				: [
						{
							label: 'Let Pallino choose',
							quiet: true,
							onpick: () => {
								line.picked = null;
								spaces = null;
								back();
							}
						}
					])
		]}
		onclose={() => (spaces = null)}
	/>
{/if}

<style>
	.new {
		display: flex;
		flex-direction: column;
		gap: 12px;
		padding: 14px 14px 12px 20px;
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
		width: 34px;
		height: 34px;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--muted);
		display: grid;
		place-items: center;
		flex: none;
	}
	.close:hover {
		background: var(--chip);
	}
	.foot {
		display: flex;
		align-items: center;
		gap: 8px;
		min-height: 40px;
	}
	.goes {
		height: 34px;
		padding: 0 10px 0 11px;
		border: 0;
		border-radius: 999px;
		background: var(--tint);
		color: var(--ink);
		font-size: 14px;
		font-weight: 600;
		display: flex;
		align-items: center;
		gap: 7px;
	}
	.room {
		flex: 1;
	}
	.add {
		width: 40px;
		height: 40px;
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
	@media (max-width: 860px) {
		.new {
			gap: 14px;
			padding: 18px 14px 14px 20px;
		}
		.close {
			width: 44px;
			height: 44px;
			margin: -6px -4px 0 0;
		}
		.goes {
			height: 42px;
			padding: 0 14px;
			font-size: 15px;
		}
		.add {
			width: 48px;
			height: 48px;
		}
	}
</style>
