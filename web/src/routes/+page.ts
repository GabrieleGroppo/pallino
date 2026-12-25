import { redirect } from '@sveltejs/kit';

// Pallino opens on the tasks, with what the address says (a shared link's space, a fixed day for the demo)
export function load({ url }) {
	redirect(307, `/tasks${url.search}`);
}
