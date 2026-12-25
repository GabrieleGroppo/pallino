// See https://svelte.dev/docs/kit/types#app.d.ts
declare global {
	/** The version in package.json (vite.config.ts). */
	const __APP_VERSION__: string;
	namespace App {
		// interface Error {}
		// interface Locals {}
		// interface PageData {}
		interface PageState {
			/** The search is open over the page. */
			search?: boolean;
			/** A task was opened over the list, on a phone. */
			task?: boolean;
		}
		// interface Platform {}
	}
}

declare module 'virtual:static-revisions' {
	/** The files of static/ (vite.config.ts), each with a hash of what it holds. */
	const revisions: Record<string, string>;
	export default revisions;
}

export {};
