import type { Flow } from '$lib/data/Flow';
import type { AppSettings } from './AppSettings';

export interface SettingsRepository {
	observeSettings(): Flow<AppSettings>;
	/** Every saved row, for the preferences the screens keep (filters) and for backups. */
	observeValues(): Flow<Record<string, string>>;
	update(change: (s: AppSettings) => AppSettings): Promise<void>;
	setValues(values: Record<string, string>): Promise<void>;
}
