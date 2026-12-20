import { redirect } from '@sveltejs/kit';
import { lastSection, lastSpace } from '$lib/ui/navigation';

// Pallino opens where it was last (Tasks of all spaces the first time), keeping what the address says (a fixed day for
// the demo)
export function load({ url }) {
	const search = new URLSearchParams(url.searchParams);
	const section = lastSection();
	const space = lastSpace();
	if (space && !search.has('space')) search.set('space', space);
	const q = search.toString();
	redirect(307, `/${section}${q ? `?${q}` : ''}`);
}
