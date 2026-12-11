import { redirect } from '@sveltejs/kit';

// a kind of notes once, now notes like the others (a list is written as Markdown in a note): the address kept by a
// bookmark or a shortcut leads to Notes
export function load({ url }) {
	const search = new URLSearchParams(url.searchParams);
	search.delete('kind');
	redirect(307, `/notes${search.size > 0 ? `?${search}` : ''}`);
}
