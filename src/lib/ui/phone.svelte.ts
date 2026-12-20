import { MediaQuery } from 'svelte/reactivity';

/** A phone or a narrow window. Keep this in sync with the styles. */
export const PHONE_QUERY = '(max-width: 860px)';
export const phone = new MediaQuery(PHONE_QUERY, false);
