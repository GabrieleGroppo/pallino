/*
 * Where the sync with Pallino Cloud keeps its state in Room's tables, with the app's names (RoomContentSyncStore,
 * RoomSpaceSyncStore), so that the two read the same.
 */

/** In `meta`: the account ("server|id") the ids in space_sync and project_sync are of. */
export const ACCOUNT = 'cloud_account';
/** In `meta`: the revision reached, whether the first sync finished, the history they belong to. */
export const CURSOR = 'sync_revision';
export const INITIALIZED = 'sync_initialized';
export const EPOCH = 'sync_epoch';
/** In `meta`: the contents kept in step ("note,project,task"), so that a kind new here starts from the beginning. */
export const KINDS = 'sync_kinds';
/** In `meta`: "1" once the texts with pictures sent before they declared them have gone again. */
export const PICTURES = 'sync_pictures';
/**
 * In `meta`: "1" while the account's server keeps a project's icon (sync.project_icons): an icon changed alone is then a
 * change to send, offline too (syncMarks.ts reads it).
 */
export const PROJECT_ICONS = 'sync_project_icons';
/** In `meta`: "1" while the account's server lets each member give a space a look of their own (sync.space_looks). */
export const SPACE_LOOKS = 'sync_space_looks';
/**
 * In `meta`: the looks this account chose for the spaces others share with it, by space: {"<id>": {"palette", "at",
 * "pending"}}; pending until the account has it. The space's row has the palette that is seen, as for any space.
 */
export const LOOKS = 'space_looks';
/** In `meta`: the spaces that had to take a number (the phone asks what to do with them; the web just says so). */
export const SPACE_CONFLICTS = 'space_conflicts';

/** Every key of `meta` that is the sync's. */
export const SYNC_META = [ACCOUNT, CURSOR, INITIALIZED, EPOCH, KINDS, PICTURES, PROJECT_ICONS, SPACE_LOOKS, LOOKS, SPACE_CONFLICTS];

/** The bookkeeping tables of the sync. */
export const SYNC_TABLES = ['space_sync', 'project_sync', 'note_sync', 'task_sync', 'blob_sync'];
