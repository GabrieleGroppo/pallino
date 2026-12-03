<script lang="ts">
	import { dateLabel, dateOf, dayOfWeek, monthName, mondayOf, partsOf, plusMonths, weekdayName, type LocalDate } from '$lib/logic/time';
	import Icon from '$lib/ui/components/Icon.svelte';

	/**
	 * The days at the top of Timeline (DayPicker.kt): the week of the day [shown], from Monday, with arrows to the weeks
	 * before and after; the handle under it opens the month, with its arrows. A day picked is shown, and the month stays
	 * open to look at another one, until the handle closes it. A dot under a day: open tasks on it ([openOn]). The days
	 * gone by are quieter; today has a ring. As a [calendar] (beside the day, on a wide window) the month is always open,
	 * on the page's white or black instead of the frame.
	 */
	let {
		shown,
		today,
		openOn,
		onpick,
		calendar = false
	}: { shown: LocalDate; today: LocalDate; openOn: Map<LocalDate, number>; onpick: (day: LocalDate) => void; calendar?: boolean } = $props();

	// svelte-ignore state_referenced_locally (a picker is a calendar or not for as long as it is there)
	let monthly = $state(calendar);
	/** The Monday of the week in sight, and the first of the month in sight: they follow the day shown. */
	let monday = $state(0);
	let month = $state(0);
	$effect.pre(() => {
		monday = mondayOf(shown);
		month = firstOfMonth(shown);
	});

	function firstOfMonth(day: LocalDate): LocalDate {
		const { year, month } = partsOf(day);
		return dateOf(year, month, 1);
	}

	const week = $derived(Array.from({ length: 7 }, (_, i) => monday + i));
	/** Always six weeks: the height doesn't jump from a month to the next. */
	const monthDays = $derived(Array.from({ length: 42 }, (_, i) => mondayOf(month) + i));
	const monthTitle = $derived.by(() => {
		const { year, month: m } = partsOf(month);
		return `${monthName(m, true)} ${year}`;
	});
	const inMonth = (d: LocalDate) => partsOf(d).month === partsOf(month).month;
	const label = (d: LocalDate) => `${dateLabel(d)}, ${openOn.get(d) ?? 0} to do`;

	/** ← and → go a day, ↑ and ↓ a week (in the month) as in a calendar; the days in sight follow. */
	function onkeydown(e: KeyboardEvent) {
		const by = e.key === 'ArrowLeft' ? -1 : e.key === 'ArrowRight' ? 1 : monthly && e.key === 'ArrowUp' ? -7 : monthly && e.key === 'ArrowDown' ? 7 : 0;
		if (by === 0 || e.altKey || e.ctrlKey || e.metaKey) return;
		e.preventDefault();
		onpick(shown + by);
		requestAnimationFrame(() => (e.currentTarget as HTMLElement | null)?.querySelector<HTMLElement>('[aria-pressed="true"]')?.focus());
	}
</script>

<div class="picker" class:calendar>
	{#if monthly}
		<div class="month-head">
			<button class="arrow" aria-label="Previous month" onclick={() => (month = plusMonths(month, -1))}><Icon name="chevronLeft" size={20} /></button>
			<strong aria-live="polite">{monthTitle}</strong>
			<button class="arrow" aria-label="Next month" onclick={() => (month = plusMonths(month, 1))}><Icon name="chevronRight" size={20} /></button>
		</div>
		<div class="names" aria-hidden="true">
			{#each week as d (dayOfWeek(d))}<span>{weekdayName(d).slice(0, 1)}</span>{/each}
		</div>
		<!-- svelte-ignore a11y_no_noninteractive_element_interactions (the arrows move among its days) -->
		<div class="grid" role="group" aria-label={monthTitle} {onkeydown}>
			{#each monthDays as d (d)}
				<button
					class="cell"
					class:today={d === today}
					class:past={d < today}
					class:out={!inMonth(d)}
					aria-pressed={d === shown}
					aria-label={label(d)}
					tabindex={d === shown ? 0 : -1}
					onclick={() => onpick(d)}
				>
					<span class="num">{partsOf(d).dayOfMonth}</span>
					<span class="dot" class:on={(openOn.get(d) ?? 0) > 0}></span>
				</button>
			{/each}
		</div>
	{:else}
		<!-- svelte-ignore a11y_no_static_element_interactions -->
		<div class="week" {onkeydown}>
			<button class="arrow" aria-label="Previous week" onclick={() => (monday -= 7)}><Icon name="chevronLeft" size={20} /></button>
			<div class="days" role="group" aria-label={`Week of ${dateLabel(monday)}`}>
				{#each week as d (d)}
					<button
						class="day"
						class:today={d === today}
						class:past={d < today}
						aria-pressed={d === shown}
						aria-label={label(d)}
						tabindex={d === shown || (!week.includes(shown) && d === monday) ? 0 : -1}
						onclick={() => onpick(d)}
					>
						<span class="name">{weekdayName(d)}</span>
						<span class="num">{partsOf(d).dayOfMonth}</span>
						<span class="dot" class:on={(openOn.get(d) ?? 0) > 0}></span>
					</button>
				{/each}
			</div>
			<button class="arrow" aria-label="Next week" onclick={() => (monday += 7)}><Icon name="chevronRight" size={20} /></button>
		</div>
	{/if}
	{#if !calendar}
		<button class="handle" aria-expanded={monthly} aria-label={monthly ? 'Show the week' : 'Show the month'} title={monthly ? 'Show the week' : 'Show the month'} onclick={() => (monthly = !monthly)}
			><span></span></button
		>
	{/if}
</div>

<style>
	/* on the frame, under the title; as a calendar, on the page */
	.picker {
		--dp-ink: var(--frame-title);
		--dp-hover: var(--frame-hover);
		--dp-pill: var(--frame-pill);
		--dp-on-pill: var(--frame-on-pill);
		display: flex;
		flex-direction: column;
		gap: 4px;
		max-width: 620px;
		color: var(--dp-ink);
	}
	.picker.calendar {
		--dp-ink: var(--text);
		--dp-hover: var(--chip);
		--dp-pill: var(--accent);
		--dp-on-pill: var(--on-accent);
		max-width: none;
		gap: 6px;
	}
	.calendar .names,
	.calendar .grid {
		padding: 0;
	}
	.calendar .arrow {
		width: 32px;
		height: 32px;
	}
	.calendar .grid {
		row-gap: 2px;
	}
	.calendar .cell {
		width: min(100%, 52px);
		height: 34px;
		border-radius: 12px;
	}
	.calendar .cell .num {
		font-size: 15px;
	}
	.calendar .cell .dot {
		width: 5px;
		height: 5px;
	}
	.week,
	.month-head {
		display: flex;
		align-items: center;
		gap: 4px;
	}
	.days {
		flex: 1;
		min-width: 0;
		display: grid;
		grid-template-columns: repeat(7, 1fr);
		gap: 4px;
	}
	.arrow {
		width: 36px;
		height: 36px;
		flex: none;
		border: 0;
		border-radius: 50%;
		background: none;
		color: inherit;
		display: grid;
		place-items: center;
	}
	.arrow:hover,
	.handle:hover {
		background: var(--dp-hover);
	}
	.day,
	.cell {
		border: 0;
		background: none;
		color: inherit;
		display: flex;
		flex-direction: column;
		align-items: center;
		justify-content: center;
		gap: 2px;
		min-width: 0;
	}
	.day {
		padding: 7px 0 6px;
		border-radius: 18px;
	}
	.day:hover,
	.cell:hover {
		background: var(--dp-hover);
	}
	.name {
		font-size: 12px;
		opacity: 0.8;
	}
	.day .num {
		font-size: 18px;
		font-weight: 700;
		line-height: 1.2;
	}
	/* the days gone by, quieter; today in a ring; the day shown filled */
	.past:not([aria-pressed='true']) > span {
		opacity: 0.6;
	}
	.today:not([aria-pressed='true']) {
		box-shadow: inset 0 0 0 1.5px color-mix(in srgb, var(--dp-ink) 50%, transparent);
	}
	.day[aria-pressed='true'],
	.cell[aria-pressed='true'] {
		background: var(--dp-pill);
		color: var(--dp-on-pill);
	}
	.dot {
		width: 5px;
		height: 5px;
		border-radius: 50%;
	}
	.dot.on {
		background: currentColor;
	}
	.month-head strong {
		flex: 1;
		text-align: center;
		font-size: 17px;
	}
	.names,
	.grid {
		display: grid;
		grid-template-columns: repeat(7, 1fr);
		padding: 0 40px;
	}
	.names span {
		text-align: center;
		font-size: 12px;
		opacity: 0.7;
		padding: 2px 0;
	}
	.cell {
		height: 40px;
		width: 40px;
		justify-self: center;
		border-radius: 50%;
	}
	.cell .num {
		font-size: 15px;
		font-weight: 500;
	}
	.cell.today .num,
	.cell[aria-pressed='true'] .num {
		font-weight: 700;
	}
	.cell .dot {
		width: 4px;
		height: 4px;
	}
	.out:not([aria-pressed='true']) > span {
		opacity: 0.35;
	}
	.handle {
		align-self: center;
		width: 120px;
		height: 20px;
		border: 0;
		border-radius: 10px;
		background: none;
		display: grid;
		place-items: center;
	}
	.handle span {
		width: 36px;
		height: 4px;
		border-radius: 2px;
		background: color-mix(in srgb, var(--dp-ink) 35%, transparent);
	}
	@media (max-width: 860px) {
		/* under the chips of the header, with room between, as Notes' row under its own */
		.picker {
			padding: 10px 12px 0;
			max-width: none;
		}
		.arrow {
			width: 30px;
		}
		.names,
		.grid {
			padding: 0 6px;
		}
		.cell {
			width: 38px;
			height: 38px;
		}
	}
</style>
