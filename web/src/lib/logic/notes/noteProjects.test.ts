import { describe, expect, it } from 'vitest';
import type { ProjectId, SpaceId } from '$lib/data/ids';
import type { Project } from '$lib/data/projects/Project';
import { inNoProject, inProject, projectOfNote } from './noteProjects';

const HOME = 'home' as SpaceId;
const project = (id: string, name: string, space = HOME): Project => ({ id: id as ProjectId, space, name, icon: '' });
const [trip, garden] = [project('t', 'Trip'), project('g', 'Garden')];
const all = [trip, garden, project('w', 'Work', 'office' as SpaceId)];

describe('the project of a note', () => {
	it('is the one chosen, else the first its tags call up in its space', () => {
		expect(projectOfNote(HOME, garden.id, ['trip'], all)).toBe(garden);
		expect(projectOfNote(HOME, null, ['work', 'idea', 'garden', 'trip'], all)).toBe(garden);
		expect(projectOfNote(HOME, null, ['idea'], all)).toBeNull();
	});

	it('chosen, takes the place of the others and leaves the text', () => {
		const body = 'Seeds for the #garden';
		expect(inProject({ projectId: null, tags: ['garden', 'idea'], body }, trip, all)).toEqual({ projectId: trip.id, tags: ['garden', 'idea'], body });
		expect(inProject({ projectId: garden.id, tags: ['trip', 'idea'], body: 'x' }, garden, all)).toEqual({ projectId: garden.id, tags: ['idea'], body: 'x' });
	});

	it('none: the words of the text stay, without their "#"', () => {
		const none = inNoProject({ projectId: trip.id, tags: ['garden', 'idea'], body: 'Seeds for the #garden, an #idea' }, all);
		expect(none).toEqual({ projectId: null, tags: ['idea'], body: 'Seeds for the garden, an #idea' });
		expect(projectOfNote(HOME, none.projectId, none.tags, all)).toBeNull();
	});
});
