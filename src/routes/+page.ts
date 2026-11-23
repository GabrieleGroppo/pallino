import { redirect } from '@sveltejs/kit';
import { lastSection } from '$lib/ui/navigation';

// Pallino opens where it was last (Tasks the first time), keeping what the address says (a fixed day for the demo)
export function load({ url }) {
	redirect(307, `/${lastSection()}${url.search}`);
}
