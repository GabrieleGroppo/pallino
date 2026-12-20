import type { Task } from '$lib/data/tasks/Task';
import { dateOfMoment } from '$lib/logic/time';
import type { ReminderCore } from '../core/TaskCore';
import { alarms, type Alarm } from './reminders';

/** One task snapshot. Keep only local minutes between checks so a change of time zone takes effect immediately. */
export function reminderWindow(tasks: Task[]) {
	let plan: { core: ReminderCore; lead: number | null; alarms: Alarm[] } | undefined;
	return (core: ReminderCore, lead: number | null, since: number, now: number): Task[] => {
		if (plan?.core !== core || plan.lead !== lead) {
			plan = { core, lead, alarms: alarms(tasks, lead, core) };
		}
		// Local order can reverse in a spring gap. Resolve the whole window and coalesce alerts for the same task.
		const due = new Map<Task['id'], number>();
		for (const alarm of plan.alarms) {
			const at = dateOfMoment(alarm.at).getTime();
			if (at > since && at <= now) due.set(alarm.taskId, Math.max(at, due.get(alarm.taskId) ?? at));
		}
		if (!due.size) return [];
		return tasks.filter(t => due.has(t.id)).sort((a, b) => due.get(a.id)! - due.get(b.id)!);
	};
}
