import type { CloudResult } from '$lib/data/account/CloudAccount';
import { CloudHttp, list, num, optStr, str } from '$lib/data/account/remote/CloudHttp';
import { spaceOf } from './SyncApi';
import type { RemoteSpace } from '../SyncExchange';

/* Invitations and members of a shared space (pallino-cloud's API.md, «Condivisione»; the app's SharingApi). */

export interface Invitation {
	id: string;
	link: string;
	expiresAt: string;
}

export interface InvitationStatus {
	id: string;
	status: 'pending' | 'accepted' | 'revoked' | 'expired' | string;
	createdAt: string;
	expiresAt: string;
	acceptedBy: string | null;
}

export interface InvitationPreview {
	spaceId: string;
	spaceName: string;
	palette: number;
	owner: { username: string; name: string };
	members: number;
	expiresAt: string;
	server: string;
}

export interface Member {
	id: string;
	userId: string;
	username: string;
	name: string;
	role: 'owner' | 'member' | string;
	joinedAt: string;
}

const joinErrors = (status: number, code: string) =>
	status === 410
		? ({ kind: 'rejected', status, code: 'gone', message: 'This invitation has expired, was used or was revoked.' } as const)
		: status === 404
			? ({ kind: 'rejected', status, code: 'not_found', message: 'This invitation doesn’t exist on this server.' } as const)
			: status === 409 && code === 'already_member'
				? ({ kind: 'rejected', status, code, message: 'You are already in this space.' } as const)
				: status === 409 && code === 'space_full'
					? ({ kind: 'rejected', status, code, message: 'This space is full.' } as const)
					: null;

export class SharingApi {
	constructor(private readonly http = new CloudHttp()) {}

	invite(server: string, token: string, space: string): Promise<CloudResult<Invitation>> {
		return this.http.call(server, 'POST', `/v1/spaces/${space}/invitations`, {
			token,
			errorFor: (status, code) => (status === 409 && code === 'space_full' ? { kind: 'rejected', status, code, message: 'Too many invitations or members in this space.' } : null),
			read: (o) => ({ id: str(o, 'id'), link: str(o, 'link'), expiresAt: str(o, 'expires_at') })
		});
	}

	invitations(server: string, token: string, space: string): Promise<CloudResult<InvitationStatus[]>> {
		return this.http.call(server, 'GET', `/v1/spaces/${space}/invitations`, {
			token,
			read: (o) =>
				(Array.isArray(o) ? o : list(o, 'invitations')).map((i) => ({
					id: str(i, 'id'),
					status: str(i, 'status'),
					createdAt: str(i, 'created_at'),
					expiresAt: str(i, 'expires_at'),
					acceptedBy: optStr(i, 'accepted_by')
				}))
		});
	}

	revoke(server: string, token: string, space: string, invitation: string): Promise<CloudResult<void>> {
		return this.http.call(server, 'DELETE', `/v1/spaces/${space}/invitations/${invitation}`, { token });
	}

	preview(server: string, token: string, secret: string): Promise<CloudResult<InvitationPreview>> {
		return this.http.call(server, 'POST', '/v1/invitations/preview', {
			token,
			body: { token: secret },
			errorFor: joinErrors,
			read: (o) => {
				const owner = (o as Record<string, unknown>).owner;
				return {
					spaceId: str(o, 'space_id'),
					spaceName: str(o, 'space_name'),
					palette: typeof (o as Record<string, unknown>).palette === 'number' ? num(o, 'palette') : 0,
					owner: { username: optStr(owner, 'username') ?? '', name: optStr(owner, 'name') ?? '' },
					members: typeof (o as Record<string, unknown>).members === 'number' ? num(o, 'members') : 0,
					expiresAt: str(o, 'expires_at'),
					server: optStr(o, 'server') ?? ''
				};
			}
		});
	}

	accept(server: string, token: string, secret: string, name: string): Promise<CloudResult<RemoteSpace>> {
		const body: Record<string, string> = { token: secret };
		if (name.trim()) body.name = name.trim();
		return this.http.call(server, 'POST', '/v1/invitations/accept', { token, body, errorFor: joinErrors, read: spaceOf });
	}

	members(server: string, token: string, space: string): Promise<CloudResult<Member[]>> {
		return this.http.call(server, 'GET', `/v1/spaces/${space}/members`, {
			token,
			read: (o) =>
				(Array.isArray(o) ? o : list(o, 'members')).map((m) => ({
					id: str(m, 'id'),
					userId: optStr(m, 'user_id') ?? '',
					username: optStr(m, 'username') ?? '',
					name: optStr(m, 'name') ?? '',
					role: optStr(m, 'role') ?? 'member',
					joinedAt: optStr(m, 'joined_at') ?? ''
				}))
		});
	}

	rename(server: string, token: string, space: string, member: string, name: string): Promise<CloudResult<void>> {
		return this.http.call(server, 'PATCH', `/v1/spaces/${space}/members/${member}`, { token, body: { name: name.trim() } });
	}

	/** The owner removes [member]; a member passing their own membership leaves. */
	remove(server: string, token: string, space: string, member: string): Promise<CloudResult<void>> {
		return this.http.call(server, 'DELETE', `/v1/spaces/${space}/members/${member}`, { token });
	}
}
