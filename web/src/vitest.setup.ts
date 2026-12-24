import { loadTaskCore } from '$lib/logic/core/sharedCore';

// the app waits for the shared task core with its data (ShellViewModel): the tests do too
await loadTaskCore();
