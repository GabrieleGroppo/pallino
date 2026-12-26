import type { CloudProfile, CloudResult, SessionTokens } from '../CloudAccount';
import { CloudHttp, optStr, str } from './CloudHttp';

/* The account's routes of Pallino Cloud (the app's CloudApi / HttpCloudApi). */

export interface SignedIn {
	profile: CloudProfile;
	tokens: SessionTokens;
}

export interface Registration {
	email: string;
	firstName: string;
	lastName: string;
	password: string;
	username?: string;
}

function profileOf(o: unknown): CloudProfile {
	return {
		id: str(o, 'id'),
		username: optStr(o, 'username') ?? '',
		email: str(o, 'email'),
		firstName: optStr(o, 'first_name') ?? '',
		lastName: optStr(o, 'last_name') ?? ''
	};
}

function tokensOf(o: unknown): SessionTokens {
	return {
		access: str(o, 'access_token'),
		accessExpiresAt: str(o, 'expires_at'),
		refresh: str(o, 'refresh_token'),
		refreshExpiresAt: str(o, 'refresh_expires_at')
	};
}

const credentials = (status: number, code: string) => (status === 401 && code === 'invalid_credentials' ? ({ kind: 'wrongCredentials' } as const) : null);

/** A username or an email, as the server wants either. */
const who = (login: string) => (login.includes('@') ? { email: login.trim() } : { username: login.trim().toLowerCase() });

export class CloudApi {
	constructor(private readonly http = new CloudHttp()) {}

	/** [login] is a username or an email. */
	login(server: string, login: string, password: string): Promise<CloudResult<SignedIn>> {
		return this.http.call(server, 'POST', '/v1/auth/login', {
			body: { ...who(login), password },
			errorFor: credentials,
			read: (o) => ({ profile: profileOf((o as Record<string, unknown>).user), tokens: tokensOf(o) })
		});
	}

	register(server: string, r: Registration): Promise<CloudResult<CloudProfile>> {
		const body: Record<string, string> = { email: r.email.trim(), first_name: r.firstName.trim(), last_name: r.lastName.trim(), password: r.password };
		if (r.username?.trim()) body.username = r.username.trim().toLowerCase();
		return this.http.call(server, 'POST', '/v1/auth/register', {
			body,
			errorFor: (status, code) =>
				status === 409 && code === 'email_exists' ? { kind: 'emailTaken' } : status === 409 && code === 'username_exists' ? { kind: 'usernameTaken' } : null,
			read: profileOf
		});
	}

	refresh(server: string, refreshToken: string): Promise<CloudResult<SessionTokens>> {
		return this.http.call(server, 'POST', '/v1/auth/refresh', { body: { refresh_token: refreshToken }, read: tokensOf });
	}

	logout(server: string, token: string): Promise<CloudResult<void>> {
		return this.http.call(server, 'POST', '/v1/auth/logout', { token });
	}

	me(server: string, token: string): Promise<CloudResult<CloudProfile>> {
		return this.http.call(server, 'GET', '/v1/users/me', { token, read: profileOf });
	}

	updateProfile(server: string, token: string, change: { username?: string; firstName?: string; lastName?: string }): Promise<CloudResult<CloudProfile>> {
		const body: Record<string, string> = {};
		if (change.username != null) body.username = change.username.trim().toLowerCase();
		if (change.firstName != null) body.first_name = change.firstName.trim();
		if (change.lastName != null) body.last_name = change.lastName.trim();
		return this.http.call(server, 'PATCH', '/v1/users/me', {
			token,
			body,
			errorFor: (status, code) => (status === 409 && code === 'username_exists' ? { kind: 'usernameTaken' } : null),
			read: profileOf
		});
	}

	changePassword(server: string, token: string, current: string, next: string): Promise<CloudResult<void>> {
		return this.http.call(server, 'POST', '/v1/users/me/password', {
			token,
			body: { current_password: current, new_password: next },
			errorFor: credentials
		});
	}

	/** Asks for a link to a new password, sent to the account's email. The server never says whether [login] has one. */
	forgotPassword(server: string, login: string): Promise<CloudResult<void>> {
		return this.http.call(server, 'POST', '/v1/auth/password/forgot', { body: who(login) });
	}

	/** Chooses the password with the [secret] of that link; `gone` when it no longer works. */
	resetPassword(server: string, secret: string, next: string): Promise<CloudResult<void>> {
		return this.http.call(server, 'POST', '/v1/auth/password/reset', { body: { token: secret, new_password: next } });
	}

	deleteAccount(server: string, token: string, password: string): Promise<CloudResult<void>> {
		return this.http.call(server, 'POST', '/v1/users/me/delete', { token, body: { password }, errorFor: credentials });
	}
}
