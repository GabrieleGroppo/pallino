/// <reference types="@sveltejs/kit" />
/// <reference no-default-lib="true"/>
/// <reference lib="esnext" />
/// <reference lib="webworker" />
import { cleanupOutdatedCaches, createHandlerBoundToURL, precacheAndRoute } from 'workbox-precaching';
import { NavigationRoute, registerRoute } from 'workbox-routing';

/*
 * The app's service worker (docs/WEB.md §3): the app opens from the cache, offline too; every route is index.html,
 * as the single-page app wants. A new version waits until the user says "Reload" (UpdatePrompt), so the database is
 * never opened by two versions at once. Push and notification clicks are here for phase 4.
 */

declare const self: ServiceWorkerGlobalScope;

// The parser lab is optional. Only cache its hashed files after a user asks for them.
// Keep the original application available offline even if Kotlin has never been fetched.
const manifest = self.__WB_MANIFEST;
const extras = new Set<string>();
precacheAndRoute(manifest.filter((entry) => {
	const url = new URL(typeof entry === 'string' ? entry : entry.url, self.location.href);
	if (!/\/(?:CoreChooser|kotlinCore)\.[^/]+\.(?:js|css)$/.test(url.pathname)) return true;
	extras.add(url.href);
	return false;
}));
const coreCache = 'pallino-optional-cores';
registerRoute(({ url }) => extras.has(url.href), async ({ request }) => {
	const cache = await caches.open(coreCache);
	const hit = await cache.match(request);
	if (hit) return hit;
	const response = await fetch(request);
	if (response.ok && !response.headers.get('content-type')?.includes('text/html')) {
		await cache.put(request, response.clone()).catch(() => {});
	}
	return response;
});
self.addEventListener('activate', (event) => {
	event.waitUntil((async () => {
		const cache = await caches.open(coreCache);
		for (const request of await cache.keys()) if (!extras.has(request.url)) await cache.delete(request);
	})());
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
