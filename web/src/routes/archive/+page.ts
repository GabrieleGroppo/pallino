import { redirect } from '@sveltejs/kit';

// a page of earlier versions: what it had is among the notes
export function load() {
	redirect(307, '/notes');
}
