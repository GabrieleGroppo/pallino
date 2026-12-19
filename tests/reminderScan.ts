import type { SpaceId, TaskId } from '$lib/data/ids';
import { emptyTask, type Task } from '$lib/data/tasks/Task';
import { kotlinCore } from '$lib/logic/add/kotlinCore';
import { reminderWindow } from '$lib/logic/tasks/reminderWindow';
import { alarms, webReminders } from '$lib/logic/tasks/reminders';
import { dateOf, dateOfMoment } from '$lib/logic/time';

// Runs in a browser, without loading the UI, the database or the Notification API.
export function measure() {
	const today = dateOf(2026, 12, 18);
	const tasks = Array.from({ length: 10_000 }, (_, i): Task => {
		const day = today + (i % 21) - 10;
		return {
			...emptyTask('s' as SpaceId), id: String(i) as TaskId, day,
			time: i % 3 === 0 ? '10:00 AM' : '12:01 PM',
			done: i % 4 === 0, who: i % 4 === 1 ? 'Luca' : i % 4 === 2 ? 'me' : '',
			reminders: [{ kind: 'before', minutes: 60 }, { kind: 'at', time: day * 1440 + 540 }]
		};
	});
	const since = dateOfMoment(today * 1440 + 540).getTime() - 1000;
	const expected = tasks.filter(t => t.day === today && !t.done && t.who !== 'Luca').map(t => t.id).join(',');
	const variants = [false, true].flatMap(reuse => [webReminders, kotlinCore.reminders].map(core => ({
		engine: core === webReminders ? 'TypeScript' : 'Kotlin/JS', core, reuse,
		scan: reminderWindow(tasks), samples: [] as number[]
	})));
	for (let round = -5; round < 40; round++) {
		for (const v of variants) {
			const start = performance.now();
			const due = (v.reuse ? v.scan : reminderWindow(tasks))(v.core, 60, since, since + 20_000);
			const elapsed = performance.now() - start;
			if (due.map(t => t.id).join(',') !== expected) throw Error(v.engine + ' returned unexpected tasks');
			if (round >= 0) v.samples.push(elapsed);
		}
		variants.reverse();
	}
	return {
		alarms: alarms(tasks, 60).length, due: expected.split(',').length,
		timings: variants.map(({ engine, reuse, samples }) => {
			samples.sort((a, b) => a - b);
			const percentile = (p: number) => Number(samples[Math.ceil(p * samples.length) - 1].toFixed(2));
			return { engine, reuse, medianMs: percentile(0.5), p95Ms: percentile(0.95) };
		})
	};
}
