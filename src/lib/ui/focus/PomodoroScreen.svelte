<script lang="ts">
	import { onDestroy } from 'svelte';
	import { BREAK_RANGE, FOCUS_RANGE, POMODORO_PRESETS } from '$lib/data/settings/PomodoroLengths';
	import { countdownLabel } from '$lib/logic/focus/pomodoro';
	import { clockLabel, localDateTimeOf, timeOfMoment } from '$lib/logic/time';
	import Chip from '$lib/ui/components/Chip.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import { askNotificationPermission } from '$lib/ui/notify/reminders';
	import { PomodoroViewModel } from './PomodoroViewModel.svelte';

	/**
	 * A focus, then a break (PomodoroScreen.kt): a ring that empties, the lengths, and Start, Pause, Skip, Stop. The end of
	 * each rings while Pallino is open; starting one asks for notifications once, and the page says when they are off.
	 */
	const { app } = shell();
	const vm = new PomodoroViewModel(app);
	onDestroy(() => vm.dispose());
	const s = $derived(vm.uiState);
	const going = $derived(s.phase != null);

	const R = 92;
	const ROUND = 2 * Math.PI * R;
	const progress = $derived(s.length === 0 ? 0 : Math.min(1, Math.max(0, 1 - s.left / s.length)));
	const time = (ms: number) => clockLabel(timeOfMoment(localDateTimeOf(new Date(ms))));
	const under = $derived(
		s.phase == null
			? `Then a ${s.lengths.breakMinutes} min break`
			: !s.running || s.endsAt == null
				? 'Paused'
				: s.phase === 'focus'
					? `Break at ${time(s.endsAt)}`
					: `Focus again at ${time(s.endsAt)}`
	);

	const allowed = () => typeof Notification !== 'undefined' && Notification.permission === 'granted';
	const canAsk = () => typeof Notification !== 'undefined' && Notification.permission !== 'denied';
	let notifies = $state(allowed());
	let asks = $state(canAsk());
	async function allow() {
		await askNotificationPermission();
		notifies = allowed();
		asks = canAsk();
	}
	function start() {
		vm.start();
		// asked once, as the first reminder does; refused, the page says so
		if (typeof Notification !== 'undefined' && Notification.permission === 'default') void allow();
	}
</script>

<svelte:head><title>{going ? `${countdownLabel(s.left)} · ` : ''}Pomodoro · Pallino</title></svelte:head>

<PageHeader title="Pomodoro" subtitle="A focus, then a break">
	<!-- lengths in one click, in the row other pages have their chips in; not while one goes, as the − and + under it -->
	{#snippet tabs()}
		{#each POMODORO_PRESETS as p (p.focusMinutes)}
			<Chip
				pressed={s.loaded && s.lengths.focusMinutes === p.focusMinutes && s.lengths.breakMinutes === p.breakMinutes}
				label={`${p.focusMinutes} min focus, ${p.breakMinutes} min break`}
				disabled={going}
				onclick={() => void vm.setLengths(p)}>{p.focusMinutes} / {p.breakMinutes}</Chip
			>
		{/each}
	{/snippet}
</PageHeader>

<div class="panel">
	{#if s.loaded}
		<div class="page" class:break={s.phase === 'break'}>
			<div class="ring" role="timer" aria-label={`${s.phase === 'break' ? 'Break' : 'Focus'}: ${countdownLabel(s.left)} left`}>
				<svg viewBox="0 0 200 200" aria-hidden="true">
					<circle class="track" cx="100" cy="100" r={R} />
					<circle class="left" cx="100" cy="100" r={R} stroke-dasharray={ROUND} stroke-dashoffset={ROUND * progress} transform="rotate(-90 100 100)" />
				</svg>
				<div class="inside">
					<span class="phase">{s.phase === 'break' ? 'Break' : 'Focus'}</span>
					<span class="time">{countdownLabel(s.left)}</span>
					<span class="under">{under}</span>
				</div>
			</div>

			<div class="controls">
				{#if !going}
					<button class="main" onclick={start}><Icon name="play" size={20} />Start</button>
				{:else}
					<button class="round" aria-label="Stop the pomodoro" title="Stop" onclick={() => vm.stop()}><Icon name="stop" size={22} /></button>
					{#if s.running}
						<button class="main" onclick={() => vm.pause()}><Icon name="pause" size={20} />Pause</button>
					{:else}
						<button class="main" onclick={() => vm.resume()}><Icon name="play" size={20} />Resume</button>
					{/if}
					<button class="round" aria-label={s.phase === 'focus' ? 'Skip to the break' : 'Skip the break'} title={s.phase === 'focus' ? 'Skip to the break' : 'Skip the break'} onclick={() => vm.skip()}>
						<Icon name="skip" size={22} />
					</button>
				{/if}
			</div>

			<div class="lengths" role="group" aria-label="Lengths">
				{@render length('Focus', s.lengths.focusMinutes, FOCUS_RANGE, (by) => vm.changeFocus(by))}
				{@render length('Break', s.lengths.breakMinutes, BREAK_RANGE, (by) => vm.changeBreak(by))}
			</div>

			{#if !notifies}
				<p class="warning">
					<Icon name="bell" size={18} />
					<span>Notifications are off: the end is said in Pallino's window only.</span>
					{#if asks}<button onclick={allow}>Allow</button>{/if}
				</p>
			{/if}
			<p class="help">It goes on while Pallino is closed, but rings only while it is open in a tab. It stays on this computer.</p>
		</div>
	{/if}
</div>

{#snippet length(label: string, minutes: number, range: readonly [number, number], change: (by: number) => void)}
	<div class="length">
		<span class="label">{label}</span>
		<button aria-label={`Shorter ${label.toLowerCase()}`} disabled={going || minutes <= range[0]} onclick={() => change(-1)}><Icon name="minus" size={18} /></button>
		<span class="minutes" class:off={going}>{minutes} min</span>
		<button aria-label={`Longer ${label.toLowerCase()}`} disabled={going || minutes >= range[1]} onclick={() => change(1)}><Icon name="plus" size={18} /></button>
	</div>
{/snippet}

<style>
	.panel {
		overflow-y: auto;
	}
	.page {
		/* the tomato's red for the focus, its leaves' green for the break */
		--phase: #e5483b;
		margin: auto;
		width: min(100%, 420px);
		padding: 28px 24px 36px;
		display: flex;
		flex-direction: column;
		align-items: center;
		gap: 24px;
	}
	.page.break {
		--phase: #34a853;
	}
	:global(:root[data-colour='low']) .page {
		--phase: var(--accent);
	}
	.ring {
		position: relative;
		width: min(300px, 80%);
		aspect-ratio: 1;
	}
	.ring svg {
		width: 100%;
		height: 100%;
		fill: none;
	}
	.track,
	.left {
		stroke-width: 9;
	}
	.track {
		stroke: var(--chip);
	}
	.left {
		stroke: var(--phase);
		stroke-linecap: round;
		transition: stroke 0.3s ease;
	}
	.inside {
		position: absolute;
		inset: 0;
		display: flex;
		flex-direction: column;
		align-items: center;
		justify-content: center;
		gap: 4px;
	}
	.phase {
		font-size: 18px;
		font-weight: 500;
		color: var(--muted);
	}
	.time {
		font-size: 60px;
		line-height: 64px;
		font-weight: 500;
		letter-spacing: -1px;
		font-variant-numeric: tabular-nums;
	}
	.under {
		font-size: 14px;
		color: var(--muted);
	}
	.controls {
		width: 100%;
		display: flex;
		align-items: center;
		justify-content: center;
		gap: 14px;
	}
	.main {
		flex: 1;
		max-width: 260px;
		height: 56px;
		border: 0;
		border-radius: 999px;
		background: var(--accent);
		color: var(--on-accent);
		font-size: 17px;
		font-weight: 700;
		display: flex;
		align-items: center;
		justify-content: center;
		gap: 10px;
	}
	.round {
		width: 56px;
		height: 56px;
		border: 0;
		border-radius: 50%;
		background: var(--chip);
		color: var(--text);
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.round:hover {
		background: var(--neutral-container);
	}
	.lengths {
		width: 100%;
		padding: 8px 16px;
		border-radius: 24px;
		background: var(--chip);
	}
	.length {
		display: flex;
		align-items: center;
		height: 54px;
		font-size: 16px;
		font-weight: 500;
	}
	.label {
		flex: 1;
	}
	.length button {
		width: 40px;
		height: 40px;
		border: 0;
		border-radius: 50%;
		background: var(--surface);
		color: var(--text);
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.length button:disabled {
		opacity: 0.35;
	}
	.minutes {
		min-width: 84px;
		text-align: center;
		font-weight: 700;
		font-variant-numeric: tabular-nums;
	}
	.off {
		opacity: 0.6;
	}
	.warning {
		width: 100%;
		margin: 0;
		padding: 12px 16px;
		border-radius: 18px;
		background: var(--chip);
		display: flex;
		align-items: center;
		gap: 10px;
		font-size: 14px;
	}
	.warning span {
		flex: 1;
	}
	.warning button {
		border: 0;
		background: none;
		color: inherit;
		font-weight: 700;
	}
	.help {
		margin: 0;
		font-size: 13px;
		color: var(--faint);
		text-align: center;
	}
</style>
