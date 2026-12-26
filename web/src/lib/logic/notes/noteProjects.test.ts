import { describe, expect, it } from 'vitest';
import contract from '$core/contracts/note-projects.json';
import type { ProjectId, SpaceId } from '$lib/data/ids';
import type { Project } from '$lib/data/projects/Project';
import { inNoProject, inProject, outOfProjects, projectOfNote, type NotePlaces } from './noteProjects';

const HOME = contract.space as SpaceId;
const all = contract.projects.map((p) => ({ ...p, icon: '' }) as unknown as Project);
const here = all.filter((p) => p.space === HOME);
const places = (p: { project: string | null; tags: string[]; body: string }): NotePlaces => ({ projectId: p.project as ProjectId | null, tags: p.tags, body: p.body });

/** The cases the Android app is checked with too (NoteProjectsTest.kt). */
describe('the project of a note', () => {
	it.each(contract.cases)('$name', (c) => {
		const note = places(c.note);
		expect(projectOfNote(HOME, note.projectId, note.tags, all)?.id ?? null).toBe(c.is);
		if (!c.then) return;
		const chosen = here.find((p) => p.id === c.choose);
		expect(c.leaves ? outOfProjects(note, here) : chosen ? inProject(note, chosen, here) : inNoProject(note, here)).toEqual(places(c.then));
	});
});
