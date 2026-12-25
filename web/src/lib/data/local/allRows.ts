import type { Database } from './Database';
import type { SqlValue } from './protocol';

/** [select], whose columns are [columns], as one row: every row of it, in its order, in a JSON list. */
export function asOneRow(select: string, columns: number): string {
	const names = Array.from({ length: columns }, (_, i) => `c${i}`).join(', ');
	return `WITH r(${names}) AS (${select}) SELECT json_group_array(json_array(${names})) FROM r`;
}

/**
 * Every row of [select], in one go. What takes time in reading a whole table is each value passing from SQLite to the
 * page on its own: for 10,000 tasks of 22 columns, ten times the reading itself.
 */
export async function allRows(db: Pick<Database, 'query'>, select: string, columns: number): Promise<SqlValue[][]> {
	const { rows } = await db.query(asOneRow(select, columns));
	return JSON.parse(String(rows[0][0])) as SqlValue[][];
}
