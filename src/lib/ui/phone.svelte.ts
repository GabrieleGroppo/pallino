import { MediaQuery } from 'svelte/reactivity';

/**
 * A window as narrow as a phone (or a tablet held upright): the frame is the Android app's, with the sections at the
 * bottom, instead of the sidebar. The same width is in the styles: `@media (max-width: 860px)`.
 */
export const phone = new MediaQuery('max-width: 860px', false);

/**
 * Whether the header of a page scrolled by [el] has its title out of the way, on a phone (CollapsingHeader.kt): it goes
 * as the list scrolls, and comes back when the list is at its top again. A list that barely scrolls keeps it, or the
 * room the title leaves would put the list back at its top.
 */
export function titleGone(el: HTMLElement, was: boolean): boolean {
	if (!phone.current) return false;
	if (was) return el.scrollTop > 0;
	return el.scrollTop > 28 && el.scrollHeight - el.clientHeight > 200;
}
