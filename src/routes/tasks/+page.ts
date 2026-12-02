import { redirect } from '@sveltejs/kit';
import { setTaskView, taskViewOf } from '$lib/ui/tasks/taskView.svelte';

// ?view=list|board|timeline chooses how Tasks shows its tasks, and is kept (from /timeline, G D, Timeline's links)
export function load({ url }) {
	const view = taskViewOf(url.searchParams.get('view'));
	if (!url.searchParams.has('view')) return;
	if (view) setTaskView(view);
	const search = new URLSearchParams(url.searchParams);
	search.delete('view');
	const q = search.toString();
	redirect(307, `/tasks${q ? `?${q}` : ''}`);
}
