/*
 * The user as Pallino Cloud knows them, and this browser's connection to it (the app's data/account/CloudAccount.kt).
 * The server is the page's own origin: pallino-cloud serves the web app next to its API (connect-src 'self').
 */

export interface CloudProfile {
	id: string;
	username: string;
	email: string;
	firstName: string;
	lastName: string;
}

export type CloudAccount =
	| { kind: 'signedOut' }
	/** [profile] is the server's as last seen. */
	| { kind: 'signedIn'; server: string; profile: CloudProfile }
	/**
	 * The session has ended: 90 days without renewing it, a password changed, a sign-out elsewhere. Signing in again
	 * resumes the sync; nothing here was touched.
	 */
	| { kind: 'expired'; server: string; email: string };

export const SIGNED_OUT: CloudAccount = { kind: 'signedOut' };

/** Why a call to Pallino Cloud didn't work. */
export type CloudError =
	| { kind: 'wrongCredentials' }
	| { kind: 'emailTaken' }
	| { kind: 'usernameTaken' }
	| { kind: 'sessionEnded' }
	| { kind: 'tooManyAttempts' }
	/** The account's history isn't the one this browser was in step with: the sync starts again, nothing touched. */
	| { kind: 'resetRequired' }
	/** No answer: no network, or the server is down. */
	| { kind: 'unreachable' }
	/** The server refused what was sent, or failed: [code] and [message] are its own. */
	| { kind: 'rejected'; status: number; code: string; message: string };

export type CloudResult<T> = { ok: true; value: T } | { ok: false; error: CloudError };

export const ok = <T>(value: T): CloudResult<T> => ({ ok: true, value });
export const failed = <T = never>(error: CloudError): CloudResult<T> => ({ ok: false, error });

/** What a person reads of [error]. */
export function errorText(error: CloudError): string {
	switch (error.kind) {
		case 'wrongCredentials':
			return 'Wrong username, email or password.';
		case 'emailTaken':
			return 'An account with this email already exists.';
		case 'usernameTaken':
			return 'This username is taken.';
		case 'sessionEnded':
			return 'The session has ended: sign in again.';
		case 'tooManyAttempts':
			return 'Too many attempts: wait a minute and try again.';
		case 'resetRequired':
			return 'The server was restored: syncing again from the start.';
		case 'unreachable':
			return 'Pallino Cloud can’t be reached: check the connection.';
		case 'rejected':
			return error.message || `The server answered ${error.status}.`;
	}
}

/** What is said once a link to a new password has been asked for: the server doesn't tell whether there is an account. */
export const RESET_ASKED = 'If there is an account with that name, an email with a link to choose a new password is on its way. The link works for an hour.';

/** A session's tokens, as login and refresh give them. */
export interface SessionTokens {
	access: string;
	accessExpiresAt: string;
	refresh: string;
	refreshExpiresAt: string;
}

/** The session as it is kept: who, on which server, with which tokens (null once it has ended). */
export interface SavedSession {
	server: string;
	profile: CloudProfile;
	access: string | null;
	accessExpiresAt: string | null;
	refresh: string | null;
	refreshExpiresAt: string | null;
}
