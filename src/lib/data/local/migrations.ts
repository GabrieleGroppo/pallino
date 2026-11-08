/*
 * Room's migrations, by the version they start from: MIGRATIONS[7] takes a database from 7 to 8. They follow the
 * app's (data/local/PallinoDatabase.kt): when Room's schema moves on, copy its new <n>.json to schema/room/, run
 * `npm run gen:schema`, and put the same SQL here. A browser always starts at the newest version, so the steps
 * before 7 are never needed.
 */
export const MIGRATIONS: Record<number, string[]> = {};
