/*
 * API keys of the Pallino Cloud account (the app's data/keys/ApiKey.kt; pallino-cloud's API.md, «Chiavi API»): a key
 * lets a program (an MCP server, a script) act for the account, within what it is granted, space by space and kind
 * by kind. Spaces are named here by their id in this browser; the account's ids stay in the data layer.
 */

/** A kind of content a key may reach, as the server names it, in the order to show them. */
export type KeyKind = 'task' | 'note' | 'project';
export const KEY_KINDS: KeyKind[] = ['task', 'note', 'project'];

/** What a key may do, space by space (this browser's ids) and kind by kind: a kind or a space left out is out of reach. */
export type KeyAccess = Record<string, Partial<Record<KeyKind, string[]>>>;

/**
 * A key as the account lists it, never with its secret. [access] covers the spaces in this browser; [otherSpaces] is
 * how many it reaches that aren't here (they stay as they are when its access changes here). An [expired] key is
 * refused until it is revoked; [lastUsedAt] moves at most once a minute.
 */
export interface ApiKey {
	id: string;
	name: string;
	createdAt: string;
	expiresAt: string | null;
	lastUsedAt: string | null;
	expired: boolean;
	access: KeyAccess;
	otherSpaces: number;
}

/** What the server lets keys be: at most [maxKeys] per account, and for each kind the actions, in order. */
export interface KeyOffer {
	maxKeys: number;
	actions: Partial<Record<KeyKind, string[]>>;
}
