import { redirect } from '@sveltejs/kit';

// a page of earlier versions: what it had is among the tasks
export function load({ url }) {
	const q = new URLSearchParams(url.searchParams);
	q.delete('view');
	redirect(307, `/tasks${q.size > 0 ? `?${q}` : ''}`);
}
