import type { SpaceId } from '$lib/data/ids';
import { isoDate, isoDateTime } from '../time';
import { webCore, type TaskCore } from './TaskCore';

/** One explicit import per experiment. No discovery, warmup or benchmarking on startup. */
export const options: { name: string; load: () => Promise<TaskCore> }[] = [
	{ name: webCore.name, load: async () => webCore },
	{ name: 'Kotlin/JS', load: async () => (await import('./kotlinCore')).kotlinCore }
];

type Input = Parameters<TaskCore['parse']>;

/** No persistence or Tidy. The only task made here is an in-memory draft. */
function snapshot(core: TaskCore, input: Input) {
	const p = core.parse(...input);
	const t = p.toTask('' as SpaceId);
	return {
		Title: t.title,
		Day: t.day == null ? null : isoDate(t.day),
		Time: t.time,
		Deadline: t.deadline == null ? null : isoDate(t.deadline),
		'Deadline time': t.deadlineTime,
		Priority: t.prio,
		Project: p.projectToken,
		Tags: t.tags,
		Person: t.who,
		Place: t.location,
		Minutes: t.durationMinutes,
		Repeat: t.recurrence,
		...(t.recurrence && t.day != null
			? { 'Next if on time': isoDate(core.recurrence.next(t.recurrence, t.day, t.day)) }
			: {}),
		Reminders: t.reminders,
		...(t.reminders.length ? { 'Explicit reminders at': core.reminders.times(t, null).map(isoDateTime).join(', ') } : {}),
		Chips: p.chips,
		Highlights: p.marks,
		'Written tags': p.tagsWritten
	};
}

/** Run only on an explicit click. Limit the synchronous work on slower machines. */
export function compare(cores: TaskCore[], ...input: Input) {
	const readings = cores.map((core) => snapshot(core, input));
	const fields = ([...new Set(readings.flatMap(r => Object.keys(r)))] as (keyof ReturnType<typeof snapshot>)[]).map((field) => {
		const values = readings.map((r) => r[field]);
		const same = values.every((v) => JSON.stringify(v) === JSON.stringify(values[0]));
		return { field, same, values: values.map((v) => v == null || v === '' ? '—' :
			typeof v === 'string' ? v : JSON.stringify(v)) };
	});
	const times = cores.map((core) => {
		const start = performance.now();
		let n = 0;
		do {
			core.parse(...input).toTask('' as SpaceId);
			n++;
		} while (n < 100 && performance.now() - start < 8);
		return { name: core.name, n, ms: (performance.now() - start) / n };
	});
	return { fields, times, differences: fields.filter((f) => !f.same).length };
}
