import { redirect } from '@sveltejs/kit';

// Pallino opens on Tasks, keeping what the address says (a fixed day for the demo, for one)
export function load({ url }) {
	redirect(307, `/tasks${url.search}`);
}
