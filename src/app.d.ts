// See https://svelte.dev/docs/kit/types#app.d.ts
declare global {
	namespace App {
		// interface Error {}
		// interface Locals {}
		// interface PageData {}
		interface PageState {
			fromNotes?: boolean;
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
