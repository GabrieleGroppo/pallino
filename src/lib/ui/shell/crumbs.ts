import type { Pool, PoolPlace } from '$lib/logic/pool/Pool';
import { placeHref, type Section } from '$lib/ui/navigation';
import type { Crumb } from './PathHeader.svelte';

/** The path to [place] in a section: "tasks / University / #thesis". */
export function crumbsOf(section: Section, place: PoolPlace, pool: Pool): Crumb[] {
	const space = pool.space(place.space);
	const tag = pool.tag(place.tag);
	return [
		{ label: section, href: placeHref(section) },
		...(space ? [{ label: space.name, href: placeHref(section, { space: space.id, tag: null }), space }] : []),
		...(tag ? [{ label: `#${tag.slug}` }] : [])
	];
}
