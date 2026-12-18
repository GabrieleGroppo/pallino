import { webCore, type TaskCore } from './TaskCore';

// One SPA tab. No persistence, network, or diagnostics on the typing path.
class ActiveCore {
	current = $state.raw<TaskCore>(webCore);
	failed = $state<string | null>(null);

	use(core: TaskCore) {
		this.current = core;
		this.failed = null;
	}
}
export const activeCore = new ActiveCore();

export const parseTask: TaskCore['parse'] = (text, places, now, parts) => {
	const core = activeCore.current;
	if (core === webCore) return core.parse(text, places, now, parts);
	try {
		return core.parse(text, places, now, parts);
	} catch {
		// A parse may run inside a Svelte derivation. Defer the UI change, keep the draft usable.
		queueMicrotask(() => {
			if (activeCore.current === core) {
				activeCore.use(webCore);
				activeCore.failed = core.name;
			}
		});
		return webCore.parse(text, places, now, parts);
	}
};
