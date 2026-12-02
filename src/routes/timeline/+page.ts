import { redirect } from '@sveltejs/kit';

// the timeline is a view of Tasks (List | Board | Timeline): the address kept by a bookmark, or G D, leads there
export function load({ url }) {
	const search = new URLSearchParams(url.searchParams);
	search.set('view', 'timeline');
	redirect(307, `/tasks?${search}`);
}
