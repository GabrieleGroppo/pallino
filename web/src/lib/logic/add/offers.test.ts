import { describe, expect, it } from 'vitest';
import type { ProjectId, SpaceId } from '$lib/data/ids';
import type { Project } from '$lib/data/projects/Project';
import type { Space } from '$lib/data/spaces/Space';
import { loadTaskCore } from '$lib/logic/core/sharedCore';
import { EVERYWHERE, Pool, type PoolPlace } from '$lib/logic/pool/Pool';
import { PoolLine } from '$lib/logic/pool/PoolLine';
import { atTime, dateOf } from '$lib/logic/time';
import { offersAt, taken } from './offers';

await loadTaskCore();

const now = atTime(dateOf(2026, 12, 23), 9 * 60);
const [uni, home, club] = ['uni', 'home', 'club'] as SpaceId[];
const space = (name: string, palette: number, id: SpaceId, people: string[] = []): Space => ({ id, name, palette, prompt: '', people: people.map((n) => ({ name: n, role: '' })) });
const project = (id: string, of: SpaceId, name: string): Project => ({ id: id as ProjectId, space: of, name, icon: '' });
const pool = new Pool(
	[space('Club', 2, club, ['Luca', 'Marta', 'Anna Maria']), space('University', 0, uni), space('Personal', 1, home)],
	[project('p1', uni, 'Thesis'), project('p2', club, 'Charity dinner'), project('p3', home, 'Charity dinner')],
	[],
	'Ada'
);
/** The offers in [text], the cursor where "|" is or at its end. */
function offers(text: string, place: PoolPlace = EVERYWHERE) {
	const at = text.indexOf('|');
	const line = new PoolLine(text.replace('|', ''), now);
	return offersAt(line, at < 0 ? line.text.length : at, pool, pool.targetOf(line, place)?.space ?? null, now);
}
const labels = (text: string, place?: PoolPlace) => offers(text, place)?.items.map((o) => o.label) ?? [];
const take = (text: string, i = 0) => taken(text.replace('|', ''), offers(text)!, offers(text)!.items[i]);

describe('what the word being typed may be', () => {
	it('is a project after "#", and after the older "&"', () => {
		expect(labels('Finish the chapter')).toEqual([]);
		expect(labels('Wine #cha')).toEqual(['#Charity-dinner']);
		expect(labels('Wine &cha')).toEqual(['#Charity-dinner']);
		expect(labels('Wine #').sort()).toEqual(['#Charity-dinner', '#Thesis']);
		// written whole, there is nothing to offer; a space after it, nothing is being typed
		expect(labels('Read #thesis')).toEqual([]);
		expect(labels('Read #the ')).toEqual([]);
		expect(labels('See page#the')).toEqual([]);
	});

	it('is a project once: a second "#" is a word', () => {
		expect(labels('Read #thesis #cha')).toEqual([]);
	});

	it('is a person after "@", of the space it goes to', () => {
		const inClub = { space: club, tag: null };
		expect(labels('Poster @', inClub)).toEqual(['@Luca', '@Marta', '@Anna Maria']);
		expect(labels('Poster @ma', inClub)).toEqual(['@Marta', '@Anna Maria']);
		// nobody is in it: anyone there is
		expect(labels('Poster @lu', { space: home, tag: null })).toEqual(['@Luca']);
	});

	it('is a reminder, a duration, a space', () => {
		expect(labels('Call ;tom')).toEqual(['Tomorrow morning', 'Tomorrow evening']);
		expect(labels('Call ~3').length).toBeGreaterThan(0);
		expect(labels('Buy milk /per')).toEqual(['Personal']);
		expect(labels('Buy 1/2')).toEqual([]);
	});

	it('is the word at the cursor, whole', () => {
		expect(labels('Wine #cha| for ten')).toEqual(['#Charity-dinner']);
		expect(labels('Wine #ch|a for ten')).toEqual([]);
	});

	it('takes its place, with the cursor after it', () => {
		expect(take('Wine #cha')).toEqual({ text: 'Wine #Charity-dinner ', cursor: 21 });
		expect(take('Wine #cha| for ten')).toEqual({ text: 'Wine #Charity-dinner for ten', cursor: 21 });
		expect(take('Poster @ann')).toEqual({ text: 'Poster @Anna ', cursor: 13 });
		// a space isn't a word of the task
		expect(take('Buy /per| milk')).toEqual({ text: 'Buy milk', cursor: 4 });
	});
});
