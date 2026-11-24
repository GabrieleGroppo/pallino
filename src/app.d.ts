// See https://svelte.dev/docs/kit/types#app.d.ts
/// <reference types="vite-plugin-pwa/client" />
declare global {
	namespace App {
		// interface Error {}
		// interface Locals {}
		// interface PageData {}
		interface PageState {
			/** The note open over the list of notes. */
			note?: import('$lib/ui/navigation').NoteOver;
		}
		// interface Platform {}
	}
}

export {};
