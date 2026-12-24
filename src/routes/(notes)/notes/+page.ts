import { redirect } from '@sveltejs/kit';

// the archive and the templates were lists of Notes: they are pages of their own, from Profile
export function load({ url }) {
	if (url.searchParams.has('archived')) redirect(307, '/archive');
	if (url.searchParams.has('templates')) redirect(307, '/templates');
}
