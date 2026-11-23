import { redirect } from '@sveltejs/kit';

// a kind of notes now, seen with Notes' filter: the address kept by a bookmark or a shortcut leads there
export function load({ url }) {
	const search = new URLSearchParams(url.searchParams);
	search.set('kind', 'bookmarks');
	redirect(307, `/notes?${search}`);
}
