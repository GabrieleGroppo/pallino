import { describe, expect, it } from 'vitest';
import type { ProjectId, SpaceId } from '$lib/data/ids';
import { goTo, matching, ownFolders, PLACES, placeOf } from './places';
import type { SidebarSpace } from './ShellViewModel.svelte';

const space = (id: string, name: string, projects: [string, string][]): SidebarSpace => ({
	space: { id: id as SpaceId, name, palette: 0, people: [], prompt: '' },
	count: 0,
	counts: { tasks: 0, notes: 0 },
	projects: projects.map(([pid, n]) => ({ id: pid as ProjectId, name: n, icon: '', count: 0 })),
	inbox: 0
});
const spaces = [space('u', 'University', [['t', 'Thesis'], ['e', 'Exams']]), space('p', 'Personal', [['n', 'Notes to self']])];
const paths = (items: { path: string }[]) => items.map((x) => x.path);

describe('the folders of Go to folder', () => {
	it('has a space, its Loose and its projects, in the section asked for', () => {
		expect(paths(ownFolders(spaces, 'tasks'))).toEqual([
			'~/tasks/University/',
			'~/tasks/University/Loose/',
			'~/tasks/University/Thesis/',
			'~/tasks/University/Exams/',
			'~/tasks/Personal/',
			'~/tasks/Personal/Loose/',
			'~/tasks/Personal/Notes to self/'
		]);
		expect(ownFolders(spaces)).toHaveLength(14);
		const thesis = ownFolders(spaces, 'notes')[2];
		expect(thesis.href).toBe('/notes?space=u&project=t');
		expect(thesis.parent).toBe('~/notes/University/');
		expect(ownFolders(spaces, 'tasks')[1].href).toBe('/tasks?space=u&noProject=1');
	});

	it('finds each word in the path, however it is written', () => {
		const own = ownFolders(spaces, 'tasks');
		expect(paths(matching(own, 'uni the'))).toEqual(['~/tasks/University/Thesis/']);
		expect(paths(matching(own, '~/tasks/university/thesis/'))).toEqual(['~/tasks/University/Thesis/']);
		expect(matching(own, ' ~/ ')).toBe(own);
		expect(matching(own, 'nowhere')).toEqual([]);
	});

	it('puts first what starts with the last word, then what is higher up', () => {
		expect(goTo(spaces, 'tasks', 'notes').best?.path).toBe('~/notes/');
		expect(goTo(spaces, 'tasks', 'per').best?.path).toBe('~/tasks/Personal/');
		expect(goTo(spaces, 'tasks', 'uni').own[0].name).toBe('University');
	});

	it('looks in the other section only for words that are in none of this one', () => {
		expect(goTo(spaces, 'tasks', 'thesis').own.map((x) => x.path)).toEqual(['~/tasks/University/Thesis/']);
		expect(goTo(spaces, 'tasks', 'notes/uni/thesis').own.map((x) => x.path)).toEqual(['~/notes/University/Thesis/']);
		expect(goTo(spaces, 'notes', '').places).toHaveLength(PLACES.length);
		expect(goTo(spaces, 'notes', 'nowhere')).toEqual({ places: [], own: [], best: null });
	});

	it('knows a place by its name', () => {
		expect(placeOf('Tasks')?.href).toBe('/tasks');
		expect(placeOf('University')).toBeNull();
	});
});
