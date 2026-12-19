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

/** Choose once for a pure calculation. Writes and other effects must stay outside this callback. */
export function withTaskCore<T>(calculate: (core: TaskCore) => T): T {
	const core = activeCore.current;
	if (core === webCore) return calculate(webCore);
	try {
		return calculate(core);
	} catch {
		// A calculation may run inside a Svelte derivation. Defer the UI change.
		queueMicrotask(() => {
			if (activeCore.current === core) {
				activeCore.use(webCore);
				activeCore.failed = core.name;
			}
		});
		return calculate(webCore);
	}
}

export const parseTask: TaskCore['parse'] = (...input) => withTaskCore(core => core.parse(...input));
