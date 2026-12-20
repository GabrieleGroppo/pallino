import { redirect } from '@sveltejs/kit';
import { POMODORO_ENABLED } from '$lib/ui/navigation';

export function load() {
	if (!POMODORO_ENABLED) redirect(307, '/home');
}
