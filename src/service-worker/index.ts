import { version } from '$app/env';
import { immutable } from '$app/manifest';
import revisions from 'virtual:static-revisions';
import { cleanupOutdatedCaches, createHandlerBoundToURL, precacheAndRoute } from 'workbox-precaching';
import { NavigationRoute, registerRoute } from 'workbox-routing';

/*
 * The app's service worker (docs/WEB.md §3): the app opens from the cache, offline too; every route is index.html,
 * as the single-page app wants. A new version waits until the user says "Reload" (UpdatePrompt), so the database is
 * never opened by two versions at once. Push and notification clicks are here for phase 4.
 */

declare const self: ServiceWorkerGlobalScope;

/** What the app opens from: its code, styles, fonts and WebAssembly, the icons and Mermaid; not the licences' texts. */
const KEPT = /\.(js|css|html|ico|png|svg|woff2|wasm|webmanifest)$/;

precacheAndRoute([
	// a built file's name has its content's hash: one already here is never asked for again
	...immutable.filter((f) => KEPT.test(f.path)).map((f) => ({ url: `/${f.path}`, revision: null })),
	...Object.entries(revisions).filter(([path]) => KEPT.test(path)).map(([path, revision]) => ({ url: `/${path}`, revision })),
	{ url: '/index.html', revision: version }
]);
// the cache of an earlier version, where the Kotlin/JS core was optional and cached apart
self.addEventListener('activate', (event) => {
	event.waitUntil(caches.delete('pallino-optional-cores'));
});
cleanupOutdatedCaches();

// every page of the app is index.html; /v1 is the server's API and never comes from the cache
registerRoute(new NavigationRoute(createHandlerBoundToURL('/index.html'), { denylist: [/^\/v1\//, /^\/health\//] }));

self.addEventListener('message', (event) => {
	if (event.data?.type === 'SKIP_WAITING') void self.skipWaiting();
});

// phase 4: a push from pallino-cloud shows a reminder (the payload is encrypted for this browser, RFC 8291)
self.addEventListener('push', (event) => {
	const data = (() => {
		try {
			return event.data?.json() as { title?: string; body?: string; taskId?: string } | undefined;
		} catch {
			return undefined;
		}
	})();
	if (!data?.title) return;
	event.waitUntil(
		self.registration.showNotification(data.title, {
			body: data.body ?? '',
			tag: data.taskId,
			icon: '/icons/icon-192.png',
			data: { taskId: data.taskId }
		})
	);
});

// a click on a reminder opens the task, in a Pallino window already open if there is one
self.addEventListener('notificationclick', (event) => {
	event.notification.close();
	const taskId = (event.notification.data as { taskId?: string } | undefined)?.taskId ?? event.notification.tag;
	const url = taskId ? `/tasks?task=${encodeURIComponent(taskId)}` : '/tasks';
	event.waitUntil(
		(async () => {
			const windows = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
			const open = windows.find((w) => new URL(w.url).origin === self.location.origin);
			if (open) {
				await open.focus();
				await open.navigate(url);
			} else await self.clients.openWindow(url);
		})()
	);
});
