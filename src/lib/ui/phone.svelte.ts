import { MediaQuery } from 'svelte/reactivity';

/**
 * A window as narrow as a phone (or a tablet held upright): the frame is the Android app's, with the sections at the
 * bottom, instead of the sidebar. The same width is in the styles: `@media (max-width: 860px)`.
 */
export const phone = new MediaQuery('max-width: 860px', false);
