import { History, RotateCcw } from 'lucide-react';
import type { AdminReleaseDto } from '../../api/types';
import { formatBytes, formatDateTime, shortSha256 } from '../../utils/formatters';
import { Card } from '../ui/Card';

interface ReleaseHistoryTableProps {
  releases: AdminReleaseDto[];
  loading: boolean;
  onRequestRollback: (release: AdminReleaseDto) => void;
}

export function ReleaseHistoryTable({
  releases,
  loading,
  onRequestRollback,
}: ReleaseHistoryTableProps) {
  return (
    <Card as="section" className="overflow-hidden">
      <div className="flex items-center gap-2 border-b border-surface-high px-5 py-3.5">
        <History className="h-4 w-4 text-brand" />
        <h2 className="text-base font-semibold text-ink">Lịch sử phát hành</h2>
      </div>

      <div className="overflow-x-auto">
        <table className="min-w-full divide-y divide-surface-high text-left text-sm">
          <thead className="bg-surface-low/75 text-xs font-semibold uppercase tracking-wide text-ink-muted">
            <tr>
              <th className="px-4 py-3">Phiên bản</th>
              <th className="px-4 py-3">Thời điểm</th>
              <th className="px-4 py-3">Dữ liệu</th>
              <th className="px-4 py-3">Gói</th>
              <th className="px-4 py-3">Ghi chú</th>
              <th className="px-4 py-3 text-right">Thao tác</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-surface-high/70">
            {loading ? (
              <tr>
                <td colSpan={6} className="px-4 py-8 text-center text-ink-muted">
                  Đang tải...
                </td>
              </tr>
            ) : releases.length === 0 ? (
              <tr>
                <td colSpan={6} className="px-4 py-8 text-center text-ink-muted">
                  Chưa có phiên bản nào.
                </td>
              </tr>
            ) : (
              releases.map((rel) => (
                <tr key={rel.version} className="hover:bg-surface">
                  <td className="px-4 py-3 align-top whitespace-nowrap">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span className="font-mono text-sm font-bold text-ink">
                        v{rel.version}
                      </span>
                      {rel.isActive && (
                        <span className="rounded-full bg-brand-soft px-2 py-0.5 text-[11px] font-semibold text-brand-ink">
                          Đang dùng
                        </span>
                      )}
                    </div>
                    {rel.rollbackFromVersion && (
                      <div className="mt-1 inline-flex items-center gap-1 rounded-full bg-amber-50 px-2 py-0.5 text-[11px] font-medium text-amber-800">
                        <RotateCcw className="h-3 w-3" />
                        <span>Rollback từ v{rel.rollbackFromVersion}</span>
                      </div>
                    )}
                  </td>

                  <td className="px-4 py-3 align-top whitespace-nowrap text-xs text-ink-muted">
                    {formatDateTime(rel.releasedAt)}
                  </td>

                  <td className="px-4 py-3 align-top text-xs text-ink">
                    <div>
                      {rel.counts.routes} tuyến · {rel.counts.stops} trạm
                    </div>
                  </td>

                  <td className="px-4 py-3 align-top text-xs">
                    <div className="font-medium text-ink">
                      {formatBytes(rel.sizeBytes)}
                    </div>
                    <div className="font-mono text-[11px] text-ink-muted/80" title={rel.sha256}>
                      {shortSha256(rel.sha256)}
                    </div>
                  </td>

                  <td className="px-4 py-3 align-top text-xs text-ink-muted">
                    {rel.notes || <span className="text-ink-subtle">—</span>}
                  </td>

                  <td className="px-4 py-3 align-top text-right whitespace-nowrap">
                    {!rel.isActive ? (
                      <button
                        type="button"
                        onClick={() => onRequestRollback(rel)}
                        className="inline-flex items-center gap-1.5 rounded-full border border-amber-300 bg-amber-50 px-3 py-1.5 text-xs font-semibold text-amber-900 hover:bg-amber-100"
                      >
                        <RotateCcw className="h-3.5 w-3.5" />
                        <span>Rollback</span>
                      </button>
                    ) : (
                      <span className="text-xs text-ink-subtle">Hiện tại</span>
                    )}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </Card>
  );
}
