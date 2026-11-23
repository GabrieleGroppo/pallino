import type { Flow } from '$lib/data/Flow';
import type { LocalStore } from '$lib/data/local/LocalStore';
import { settingsFromRows, settingsToRows, type AppSettings } from '../AppSettings';
import type { SettingsRepository } from '../SettingsRepository';

/** The preferences, in Room's settings table under Android's keys, so a backup moves them between the two. */
export class SqliteSettingsRepository implements SettingsRepository {
	private readonly settings: Flow<AppSettings>;

	constructor(private readonly store: LocalStore) {
		this.settings = {
			subscribe: (collector) => this.store.settings.subscribe((rows) => collector(settingsFromRows(rows)))
		};
	}

	observeSettings() {
		return this.settings;
	}

	observeValues() {
		return this.store.settings;
	}

	async update(change: (s: AppSettings) => AppSettings): Promise<void> {
		const rows = await this.store.settings.current();
		await this.setValues(settingsToRows(change(settingsFromRows(rows))));
	}

	async setValues(values: Record<string, string>): Promise<void> {
		const rows = await this.store.settings.current();
		const changed = Object.entries(values).filter(([k, v]) => rows[k] !== v);
		if (changed.length === 0) return;
		await this.store.write(changed.map(([k, v]) => ({ sql: 'INSERT OR REPLACE INTO settings (key, value) VALUES (?, ?)', bind: [k, v] })));
	}
}
