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

	it('sends a project’s icon only when there is one: a server without project_icons refuses the field', () => {
		const p = { id: 'p', spaceId: 's', name: 'Thesis', updatedAt: 'x', baseRevision: 2 };
		expect(requestBody({ since: 0, projects: [p] }).projects).toEqual([{ id: 'p', space_id: 's', name: 'Thesis', updated_at: 'x', base_revision: 2 }]);
		expect(requestBody({ since: 0, projects: [{ ...p, icon: '' }] }).projects).toEqual([
			{ id: 'p', space_id: 's', name: 'Thesis', updated_at: 'x', base_revision: 2, icon: '' }
		]);
		expect(requestBody({ since: 0, projects: [{ ...p, icon: 'school' }] }).projects).toMatchObject([{ icon: 'school' }]);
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

	it('a project’s icon: absent or null leaves the one here (null), empty takes it off', () => {
		const project = (more: Record<string, unknown>) => ({ id: 'p', space_id: 's', name: 'Thesis', updated_at: 'u', revision: 3, ...more });
		const d = deltaOf({ revision: 3, next_since: 3, projects: [project({}), project({ icon: null }), project({ icon: '' }), project({ icon: 'school' })] });
		expect(d.projects.map((p) => p.icon)).toEqual([null, null, '', 'school']);
	});

	it('the look of a shared space goes only when there is one, and comes as none, unknown or chosen', () => {
		const s = { id: 'x', name: 'Casa', palette: 2, prompt: '', remoteId: 'r', updatedAt: 'u', empty: false, pending: true };
		const plain = { id: 'r', name: 'Casa', palette: 2, prompt: '', updated_at: 'u' };
		expect(requestBody({ since: 0, spaces: [s] }).spaces).toEqual([plain]);
		expect(requestBody({ since: 0, spaces: [{ ...s, look: null }] }).spaces).toEqual([plain]);
		expect(requestBody({ since: 0, spaces: [{ ...s, look: { palette: 5, updatedAt: 'l' } }] }).spaces).toEqual([
			{ ...plain, look: { palette: 5, updated_at: 'l' } }
		]);
		const looks = (...all: object[]) =>
			deltaOf({ revision: 1, next_since: 1, spaces: { spaces: all.map((l) => ({ ...plain, role: 'member', ...l })) } }).spaces.spaces.map((x) => x.look);
		expect(looks({}, { look: null }, { look: { palette: 5, updated_at: 'l' } })).toEqual([undefined, null, { palette: 5, updatedAt: 'l' }]);
	});

	it('capabilities: protocol 1 without sync, the limits announced otherwise', () => {
		expect(capabilitiesOf({}).protocol).toBe(1);
		const c = capabilitiesOf({ sync: { protocol: 2, kinds: ['project', 'note', 'task'], sharing: true, versions: true, blobs: false, limits: { writes: 100 } } });
		expect(c).toMatchObject({ protocol: 2, kinds: ['project', 'note', 'task'], sharing: true, blobs: false, limits: { writes: 100, bodyBytes: 4 << 20 } });
		expect(c.projectIcons).toBe(false);
		expect(capabilitiesOf({ sync: { protocol: 2, project_icons: true } }).projectIcons).toBe(true);
		expect(capabilitiesOf({}).projectIcons).toBe(false);
		expect(c.spaceLooks).toBe(false);
		expect(capabilitiesOf({ sync: { protocol: 2, space_looks: true } }).spaceLooks).toBe(true);
		expect(c.passwordReset).toBe(false);
		expect(capabilitiesOf({ password_reset: true, sync: { protocol: 2 } }).passwordReset).toBe(true);
	});
});
