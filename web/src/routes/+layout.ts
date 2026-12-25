// A single-page app: nothing is rendered on a server, every route opens from index.html (and the service worker).
export const ssr = false;
export const prerender = false;
export const trailingSlash = 'never';
