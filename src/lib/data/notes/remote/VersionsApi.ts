import type { CloudResult } from '$lib/data/account/CloudAccount';
import { CloudHttp, list, num, optStr, str } from '$lib/data/account/remote/CloudHttp';

/*
 * The versions of a note's text on Pallino Cloud (API.md, «Versioni»; the app's VersionsApi): what lost or was
 * replaced, kept by the server. Nothing of them is kept here; they are asked for when someone opens a note's History.
 */

export interface NoteVersion {
	id: string;
	title: string;
	/** Only when one version is asked for. */
	body: string | null;
	bytes: number;
	textUpdatedAt: string;
	savedAt: string;
	reason: 'overwritten' | 'lost' | string;
	author: { memberId: string | null; name: string };
}

function versionOf(o: unknown): NoteVersion {
	const author = (o as Record<string, unknown>).author;
	return {
		id: str(o, 'id'),
		title: optStr(o, 'title') ?? '',
		body: optStr(o, 'body'),
		bytes: typeof (o as Record<string, unknown>).bytes === 'number' ? num(o, 'bytes') : 0,
		textUpdatedAt: str(o, 'text_updated_at'),
		savedAt: str(o, 'saved_at'),
		reason: optStr(o, 'reason') ?? '',
		author: { memberId: optStr(author, 'member_id'), name: optStr(author, 'name') ?? '' }
	};
}

export class VersionsApi {
	constructor(private readonly http = new CloudHttp()) {}

	list(server: string, token: string, note: string): Promise<CloudResult<NoteVersion[]>> {
		return this.http.call(server, 'GET', `/v1/notes/${note}/versions`, { token, read: (o) => (Array.isArray(o) ? o : list(o, 'versions')).map(versionOf) });
	}

	get(server: string, token: string, note: string, version: string): Promise<CloudResult<NoteVersion>> {
		return this.http.call(server, 'GET', `/v1/notes/${note}/versions/${version}`, { token, read: versionOf });
	}

	restore(server: string, token: string, note: string, version: string): Promise<CloudResult<void>> {
		return this.http.call(server, 'POST', `/v1/notes/${note}/versions/${version}/restore`, { token });
	}
}
