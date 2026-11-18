import { describe, expect, it } from 'vitest';
import { capabilitiesOf, deltaOf, requestBody } from './SyncApi';

/* POST /v1/sync as it travels (the app's SyncDtos): what goes, what is read of the answer. */

describe('the request', () => {
	it('with nothing to send is only where this browser has reached', () => {
		expect(requestBody({ since: 12, epoch: 'e' })).toEqual({ since: 12, epoch: 'e' });
		expect(requestBody({ since: 0 })).toEqual({ since: 0 });
	});

	it('sends notes and tasks only when there are some, deletions with their kind, links as null', () => {
		const body = requestBody({
			since: 3,
			page: 'p',
			deletedNotes: [{ id: 'n', deletedAt: '2026-11-16T10:00:00Z', baseRevision: 4 }],
			tasks: [{ id: 't', spaceId: 's', projectId: null, noteId: null, parentId: null, updatedAt: 'x', baseRevision: 0, data: { title: 'T' } }]
		});
		expect(body.page).toBe('p');
		expect(body.notes).toBeUndefined();
		expect(body.deleted).toEqual([{ kind: 'note', id: 'n', deleted_at: '2026-11-16T10:00:00Z', base_revision: 4 }]);
		expect(body.tasks).toEqual([{ id: 't', space_id: 's', project_id: null, note_id: null, parent_id: null, updated_at: 'x', base_revision: 0, data: { title: 'T' } }]);
	});
});

describe('the answer', () => {
	it('tells deletions apart by kind, keeps the page only with more, and reads shared spaces', () => {
		const d = deltaOf({
			epoch: 'e',
			revision: 9,
			until: 8,
			next_since: 3,
			more: true,
			page: 'p2',
			spaces: {
				revision: 9,
				spaces: [
					{
						id: 's',
						name: 'Casa',
						palette: 2,
						prompt: '',
						updated_at: '2026-11-16T10:00:00.123456Z',
						role: 'member',
						membership_id: 'm',
						owner: 'gabriele',
						members: [{ id: 'm', name: 'Anna', role: 'member' }]
					}
				],
				deleted: [{ id: 'x', deleted_at: '2026-11-16T10:00:00Z', reason: 'left' }],
				rejected: []
			},
			projects: [],
			notes: [{ id: 'n', space_id: 's', project_id: null, updated_at: 'u', revision: 5, data: { type: 'list' }, text_revision: 4 }],
			tasks: [],
			deleted: [
				{ id: 'p', deleted_at: 'd', revision: 6 },
				{ kind: 'note', id: 'n2', space_id: 's', deleted_at: 'd', revision: 7 },
				{ kind: 'task', id: 't', space_id: 's', deleted_at: 'd', revision: 8 }
			],
			outcomes: [{ kind: 'note', id: 'n', code: 'settled', missing_blobs: ['ABC'] }]
		});
		expect(d).toMatchObject({ epoch: 'e', revision: 9, until: 8, more: true, page: 'p2' });
		expect(d.deleted.map((x) => x.id)).toEqual(['p']);
		expect(d.deletedNotes.map((x) => x.id)).toEqual(['n2']);
		expect(d.deletedTasks.map((x) => x.id)).toEqual(['t']);
		expect(d.notes[0]).toMatchObject({ text: null, textRevision: 4, data: { type: 'list' } });
		expect(d.spaces.spaces[0]).toMatchObject({ owned: false, sharing: { membershipId: 'm', owner: 'gabriele' } });
		expect(d.spaces.deleted[0].reason).toBe('left');
		expect(d.outcomes[0].missingBlobs).toEqual(['abc']);
		expect(() => deltaOf({ revision: 'nine' })).toThrow();
	});

	it('capabilities: protocol 1 without sync, the limits announced otherwise', () => {
		expect(capabilitiesOf({}).protocol).toBe(1);
		const c = capabilitiesOf({ sync: { protocol: 2, kinds: ['project', 'note', 'task'], sharing: true, versions: true, blobs: false, limits: { writes: 100 } } });
		expect(c).toMatchObject({ protocol: 2, kinds: ['project', 'note', 'task'], sharing: true, blobs: false, limits: { writes: 100, bodyBytes: 4 << 20 } });
	});
});
