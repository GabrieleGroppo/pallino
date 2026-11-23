import { forgetPlaces } from '$lib/ui/notes/notePlace';
import type { AppContainer } from '$lib/app/AppContainer';
import type { PlaceId, ProjectId, SpaceId } from '$lib/data/ids';
import type { Place } from '$lib/data/places/Place';
import type { Project } from '$lib/data/projects/Project';
import { DEFAULT_SETTINGS, type AppSettings } from '$lib/data/settings/AppSettings';
import type { ImportSummary } from '$lib/data/transfer/TransferRepository';
import type { Person, Space } from '$lib/data/spaces/Space';
import { isoDate } from '$lib/logic/time';
import type { NoteFormat } from '$lib/data/transfer/NoteFiles';

export interface StorageInfo {
	where: string;
	persisted: boolean | null;
	usage: number | null;
	leader: boolean;
	sqlite: string;
}

export interface ProfileUiState {
	settings: AppSettings;
	spaces: Space[];
	projects: Project[];
	places: Place[];
	storage: StorageInfo | null;
}

/** Profile & settings (ui/profile/ProfileViewModel.kt): who you are, preferences, spaces, data in and out. */
export class ProfileViewModel {
	uiState = $state.raw<ProfileUiState>({ settings: DEFAULT_SETTINGS, spaces: [], projects: [], places: [], storage: null });
	private readonly stops: (() => void)[] = [];

	constructor(private readonly app: AppContainer) {
		const set = (patch: Partial<ProfileUiState>) => (this.uiState = { ...this.uiState, ...patch });
		this.stops.push(
			app.settings.observeSettings().subscribe((settings) => set({ settings })),
			app.spaces.observeSpaces().subscribe((spaces) => set({ spaces })),
			app.projects.observeProjects().subscribe((projects) => set({ projects })),
			app.places.observePlaces().subscribe((places) => set({ places }))
		);
		void this.loadStorage();
	}

	dispose() {
		this.stops.forEach((s) => s());
	}

	private async loadStorage() {
		const info = await this.app.ready;
		const persisted = (await navigator.storage?.persisted?.().catch(() => null)) ?? null;
		const estimate = await navigator.storage?.estimate?.().catch(() => null);
		this.uiState = {
			...this.uiState,
			storage: {
				where: info.storage === 'opfs-sahpool' ? "This browser's private storage (OPFS)" : 'Memory only: gone when the window closes',
				persisted,
				usage: estimate?.usage ?? null,
				leader: this.app.db.isLeader,
				sqlite: info.sqlite
			}
		};
	}

	async askPersistence() {
		await navigator.storage?.persist?.().catch(() => false);
		await this.loadStorage();
	}

	update(change: (s: AppSettings) => AppSettings) {
		return this.app.settings.update(change);
	}

	addSpace(name: string, palette: number) {
		return this.app.spaces.add(name, palette);
	}

	updateSpace(space: Space) {
		return this.app.spaces.update(space);
	}

	moveSpace(from: number, to: number) {
		return this.app.spaces.move(from, to);
	}

	updatePerson(space: SpaceId, name: string, person: Person) {
		return this.app.spaces.updatePerson(space, name, person);
	}

	/** What Move and delete does to the projects of [from], into [to]. */
	movePlan(from: SpaceId, to: SpaceId) {
		return this.app.spaces.movePlan(from, to);
	}

	deleteSpace(id: SpaceId, moveTo: SpaceId | null = null) {
		return this.app.spaces.delete(id, moveTo);
	}

	addPerson(space: SpaceId, person: Person) {
		return this.app.spaces.addPerson(space, person);
	}

	removePerson(space: SpaceId, name: string) {
		return this.app.spaces.removePerson(space, name);
	}

	renameProject(id: ProjectId, name: string) {
		return this.app.projects.rename(id, name);
	}

	deleteProject(id: ProjectId) {
		return this.app.projects.delete(id);
	}

	/** False when the space has its ten projects already. */
	async addProject(space: SpaceId, name: string): Promise<boolean> {
		return (await this.app.projects.ensure(space, name)) != null;
	}

	/** Puts back what went to the trash (a project, from its toast). */
	putBack(entry: number) {
		return this.app.trash.restore(entry);
	}

	addPlace(name: string) {
		return this.app.places.add(name);
	}

	removePlace(id: PlaceId) {
		return this.app.places.remove(id);
	}

	async backup(): Promise<{ name: string; text: string }> {
		return { name: `pallino-backup-${isoDate(this.app.clock.today())}.json`, text: await this.app.transfer.exportBackup() };
	}

	/** A backup added to what is here, as the phone's Import. */
	restore(text: string): Promise<ImportSummary> {
		return this.app.transfer.importBackup(text);
	}

	async loadDemo(): Promise<ImportSummary> {
		const demo = (await import('../../../../demo/pallino-demo.json?raw')).default;
		return this.app.transfer.importBackup(demo);
	}

	async exportNotes(format: NoteFormat): Promise<{ name: string; bytes: Uint8Array }> {
		return { name: `pallino-notes-${format}-${isoDate(this.app.clock.today())}.zip`, bytes: await this.app.transfer.exportNotes(format) };
	}

	importNotes(files: { name: string; bytes: Uint8Array }[], space: SpaceId) {
		return this.app.transfer.importNotes(files, space);
	}

	async databaseFile(): Promise<Uint8Array> {
		return this.app.db.exportFile();
	}

	/** Everything here goes, and this browser signs out of Pallino Cloud (the account stays), as on the phone. */
	async erase() {
		const signedIn = await new Promise<boolean>((resolve) => {
			let done = false;
			const stop = this.app.cloud.observeAccount().subscribe((a) => {
				if (done) return;
				done = true;
				resolve(a.kind !== 'signedOut');
			});
			queueMicrotask(stop);
		});
		if (signedIn) await this.app.cloud.signOut();
		// where its notes were left goes with them
		forgetPlaces();
		return this.app.transfer.eraseAll();
	}
}
