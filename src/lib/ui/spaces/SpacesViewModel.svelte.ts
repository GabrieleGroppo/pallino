import type { AppContainer } from '$lib/app/AppContainer';
import type { ProjectId, SpaceId } from '$lib/data/ids';
import type { Project } from '$lib/data/projects/Project';
import type { Person, Space } from '$lib/data/spaces/Space';
import type { SharedSpace } from '$lib/data/sync/local/SqliteSyncStore';
import { ME } from '$lib/data/tasks/Task';

export interface SpacesUiState {
	loaded: boolean;
	spaces: Space[];
	projects: Project[];
	/** How each space is shared on Pallino Cloud: none when the server doesn't share. */
	shared: SharedSpace[];
	/** The open tasks of each person, by space and name ([openKey]). */
	openByPerson: Map<string, number>;
}

/** A person of a space, as [SpacesUiState.openByPerson] knows them. */
export const openKey = (space: SpaceId, person: string) => `${space}|${person}`;

/** The spaces and what is in each: its name, colour, people and projects. */
export class SpacesViewModel {
	uiState = $state.raw<SpacesUiState>({ loaded: false, spaces: [], projects: [], shared: [], openByPerson: new Map() });
	private readonly stops: (() => void)[] = [];

	constructor(private readonly app: AppContainer) {
		const set = (patch: Partial<SpacesUiState>) => (this.uiState = { ...this.uiState, ...patch });
		let sharing: SharedSpace[] = [];
		let on = false;
		this.stops.push(
			app.spaces.observeSpaces().subscribe((spaces) => set({ spaces, loaded: true })),
			app.projects.observeProjects().subscribe((projects) => set({ projects })),
			app.cloud.observeSharing().subscribe((v) => {
				sharing = v;
				if (on) set({ shared: sharing });
			}),
			app.tasks.observeTasks().subscribe((tasks) => {
				const openByPerson = new Map<string, number>();
				for (const t of tasks) {
					if (t.done || !t.who || t.who === ME) continue;
					const key = openKey(t.space, t.who);
					openByPerson.set(key, (openByPerson.get(key) ?? 0) + 1);
				}
				set({ openByPerson });
			})
		);
		void app.cloud.capabilities().then((c) => {
			// out of reach of the server, as it last said
			on = c?.sharing !== false;
			if (on) set({ shared: sharing });
		});
	}

	dispose() {
		this.stops.forEach((s) => s());
	}

	update(space: Space) {
		return this.app.spaces.update(space);
	}

	/** The colour and shape of a space someone else shares, for this account alone. */
	setLook(id: SpaceId, palette: number) {
		return this.app.spaces.setLook(id, palette);
	}

	move(from: number, to: number) {
		return this.app.spaces.move(from, to);
	}

	/** What Move and delete does to the projects of [from], into [to]. */
	movePlan(from: SpaceId, to: SpaceId) {
		return this.app.spaces.movePlan(from, to);
	}

	delete(id: SpaceId, moveTo: SpaceId | null = null) {
		return this.app.spaces.delete(id, moveTo);
	}

	addPerson(space: SpaceId, person: Person) {
		return this.app.spaces.addPerson(space, person);
	}

	updatePerson(space: SpaceId, name: string, person: Person) {
		return this.app.spaces.updatePerson(space, name, person);
	}

	removePerson(space: SpaceId, name: string) {
		return this.app.spaces.removePerson(space, name);
	}

	/** False when the space has its ten projects already. */
	async addProject(space: SpaceId, name: string): Promise<boolean> {
		return (await this.app.projects.ensure(space, name)) != null;
	}

	setProjectIcon(id: ProjectId, icon: string) {
		return this.app.projects.setIcon(id, icon);
	}

	renameProject(id: ProjectId, name: string) {
		return this.app.projects.rename(id, name);
	}

	deleteProject(id: ProjectId) {
		return this.app.projects.delete(id);
	}

	/** Puts back what went to the trash (a project, a space), from its toast. */
	putBack(entry: number) {
		return this.app.trash.restore(entry);
	}
}
