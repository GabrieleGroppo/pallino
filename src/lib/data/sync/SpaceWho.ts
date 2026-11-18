import { personKey } from '$lib/data/spaces/Space';
import { ME } from '$lib/data/tasks/Task';

/*
 * Who a task is for in one space, as the account has it and as this browser does (pallino-cloud's DATA.md, «who»; the
 * app's SpaceWho). On the account `who` is empty, the membership of a member of the space, or the name of a person
 * without an account; "me" never travels. Here it is "me", a person's name, or empty.
 */

/** A member of a shared space as space_sync.members keeps them; those who left stay as [LEFT], for their names. */
export interface MemberRow {
	id: string;
	name: string;
	role: string;
}

export const LEFT = 'left';

const MEMBERSHIP = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

export function readMembers(text: string | null | undefined): MemberRow[] {
	try {
		const v = JSON.parse(text ?? '[]');
		if (!Array.isArray(v)) return [];
		return v
			.filter((m) => m && typeof m.id === 'string' && typeof m.name === 'string')
			.map((m) => ({ id: m.id, name: m.name, role: typeof m.role === 'string' ? m.role : '' }));
	} catch {
		return [];
	}
}

/** The members now, then those of [before] who aren't any more, as [LEFT]. */
export function mergeMembers(before: MemberRow[], members: MemberRow[]): MemberRow[] {
	const ids = new Set(members.map((m) => m.id));
	return [...members, ...before.filter((m) => !ids.has(m.id)).map((m) => ({ ...m, role: LEFT }))];
}

export class SpaceWho {
	constructor(
		/** This account's membership in the space. */
		private readonly membership: string | null,
		private readonly members: MemberRow[]
	) {}

	/** [wire] as this browser has it: "me", a member's (last known) name, a name as written; empty for nobody or a stranger. */
	here(wire: string): string {
		if (wire === '') return '';
		const lower = wire.toLowerCase();
		if (this.membership != null && lower === this.membership.toLowerCase()) return ME;
		if (MEMBERSHIP.test(lower)) return this.members.find((m) => m.id.toLowerCase() === lower)?.name ?? '';
		return wire;
	}

	/** [local] as it travels: this account's membership for "me" (null while unknown), a member's for their name. */
	wire(local: string): string | null {
		if (local === '') return '';
		if (local === ME) return this.membership;
		const key = personKey(local);
		if (key === '') return local;
		const sorted = [...this.members].sort((a, b) => Number(a.role === LEFT) - Number(b.role === LEFT));
		return sorted.find((m) => personKey(m.name) === key)?.id ?? local;
	}
}
