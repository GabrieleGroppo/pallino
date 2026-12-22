import type { Database as SqliteDb } from '@sqlite.org/sqlite-wasm';
import type { ChangeListener, Database } from '$lib/data/local/Database';
import { NothingToChange, type ChangeHint, type SqlValue, type Statement } from '$lib/data/local/protocol';

/** The page's Database over an SQLite in memory: what the worker does, without the worker. */
export function memoryDatabase(sql: SqliteDb): Database {
	const listeners = new Set<ChangeListener>();
	const fake = {
		async query(q: string, bind?: SqlValue[]) {
			const rows: SqlValue[][] = [];
			const columns: string[] = [];
			sql.exec({ sql: q, bind: bind as never, rowMode: 'array', resultRows: rows as never, columnNames: columns });
			return { columns, rows };
		},
		async transaction(statements: Statement[], hints?: ChangeHint[]) {
			let changes = 0;
			try {
				sql.transaction(() => {
					for (const st of statements) {
						sql.exec({ sql: st.sql, bind: st.bind as never });
						const n = sql.changes() as number;
						if (st.must && n === 0) throw new NothingToChange();
						changes += n;
					}
				});
			} catch (e) {
				if (e instanceof NothingToChange) return { changes: 0 };
				throw e;
			}
			const tables = new Set(statements.map((st) => /(?:INTO|UPDATE|FROM)\s+[`"]?(\w+)/i.exec(st.sql)?.[1]?.toLowerCase() ?? ''));
			for (const l of listeners) l(tables, hints);
			return { changes };
		},
		onChange(listener: ChangeListener) {
			listeners.add(listener);
			return () => listeners.delete(listener);
		}
	};
	return fake as unknown as Database;
}
