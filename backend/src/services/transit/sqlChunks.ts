import type { SqlExecutor, SqlParam } from "../../db/database.js";

export const DEFAULT_SQL_IN_CHUNK_SIZE = 500;

export async function queryAllInChunks<TRow, TId extends SqlParam>(
  executor: SqlExecutor,
  ids: readonly TId[],
  buildSql: (placeholders: string) => string,
  chunkSize: number = DEFAULT_SQL_IN_CHUNK_SIZE,
): Promise<TRow[]> {
  if (ids.length === 0) {
    return [];
  }
  const size = Math.max(1, Math.floor(chunkSize));
  const uniqueIds = [...new Set(ids)];
  const rows: TRow[] = [];
  for (let offset = 0; offset < uniqueIds.length; offset += size) {
    const chunk = uniqueIds.slice(offset, offset + size);
    const placeholders = chunk.map(() => "?").join(", ");
    const chunkRows = await executor.queryAll<TRow>(buildSql(placeholders), chunk);
    rows.push(...chunkRows);
  }
  return rows;
}
