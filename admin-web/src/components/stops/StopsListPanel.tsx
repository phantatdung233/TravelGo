import { ChevronLeft, ChevronRight, Search } from 'lucide-react';
import type { AdminStopDto } from '../../api/types';
import { Card } from '../ui/Card';

const PAGE_SIZE_OPTIONS = [
  { value: 200, label: '200 / trang' },
  { value: 500, label: '500 / trang' },
  { value: 1000, label: '1000 / trang' },
  { value: 5000, label: 'Tất cả (5000)' },
] as const;

interface StopsListPanelProps {
  stops: AdminStopDto[];
  total: number;
  loading: boolean;
  searchQuery: string;
  page: number;
  pageSize: number;
  selectedStopId: number | null;
  onSearchChange: (value: string) => void;
  onSelectStop: (stop: AdminStopDto) => void;
  onPageChange: (nextPage: number) => void;
  onPageSizeChange: (nextSize: number) => void;
}

export function StopsListPanel({
  stops,
  total,
  loading,
  searchQuery,
  page,
  pageSize,
  selectedStopId,
  onSearchChange,
  onSelectStop,
  onPageChange,
  onPageSizeChange,
}: StopsListPanelProps) {
  const rangeStart = total === 0 || stops.length === 0 ? 0 : page * pageSize + 1;
  const rangeEnd = total === 0 || stops.length === 0 ? 0 : page * pageSize + stops.length;
  const hasPrevPage = page > 0;
  const hasNextPage = (page + 1) * pageSize < total;

  return (
    <Card className="flex min-h-[220px] flex-1 flex-col overflow-hidden">
      <div className="shrink-0 border-b border-surface-high p-2.5">
        <div className="relative">
          <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-subtle" />
          <input
            type="search"
            aria-label="Tìm kiếm trạm"
            value={searchQuery}
            onChange={(e) => onSearchChange(e.target.value)}
            placeholder="Tìm trạm..."
            className="w-full rounded-full border border-outline bg-surface-low/45 py-1.5 pl-10 pr-4 text-sm text-ink outline-none transition focus:border-brand focus:bg-white focus:ring-2 focus:ring-brand/20"
          />
        </div>
      </div>

      <div className="min-h-0 flex-1 divide-y divide-surface-high/70 overflow-y-auto">
        {loading ? (
          <div className="px-4 py-6 text-center text-sm text-ink-muted">Đang tải...</div>
        ) : stops.length === 0 ? (
          <div className="px-4 py-6 text-center text-sm text-ink-muted">
            Không có trạm phù hợp.
          </div>
        ) : (
          stops.map((stop) => {
            const isSelected = selectedStopId === stop.id;
            return (
              <button
                key={stop.id}
                type="button"
                onClick={() => onSelectStop(stop)}
                className={`flex w-full items-start justify-between gap-2 px-3.5 py-2 text-left transition-colors ${
                  isSelected
                    ? 'bg-brand-soft/45 text-brand-ink'
                    : 'text-ink hover:bg-surface'
                }`}
              >
                <div className="min-w-0">
                  <div className="truncate text-sm font-semibold">{stop.name}</div>
                  <div className="truncate text-xs text-ink-muted/80">
                    {stop.address || '—'}
                  </div>
                </div>
                <span className="shrink-0 rounded-full bg-surface-low px-2 py-0.5 text-[11px] font-medium text-ink-muted">
                  #{stop.id}
                </span>
              </button>
            );
          })
        )}
      </div>

      <div className="shrink-0 space-y-2 border-t border-surface-high bg-surface-low/55 px-3 py-2">
        <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-ink-muted">
          <span>
            {total === 0
              ? 'Đang hiển thị 0 / 0 trạm'
              : `Đang hiển thị ${rangeStart}–${rangeEnd} / ${total} trạm`}
          </span>
          <select
            aria-label="Số trạm mỗi trang"
            value={pageSize}
            onChange={(e) => onPageSizeChange(Number(e.target.value))}
            className="rounded-full border border-outline bg-white px-2.5 py-0.5 text-xs font-medium text-ink-muted outline-none focus:border-brand"
          >
            {PAGE_SIZE_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </div>
        <div className="flex items-center justify-between gap-2">
          <button
            type="button"
            onClick={() => onPageChange(Math.max(0, page - 1))}
            disabled={!hasPrevPage || loading}
            className="inline-flex items-center gap-1 rounded-full border border-outline bg-white px-3 py-1 text-xs font-medium text-ink-muted hover:bg-surface disabled:opacity-45"
          >
            <ChevronLeft className="h-3.5 w-3.5" />
            <span>Trang trước</span>
          </button>
          <button
            type="button"
            onClick={() => onPageChange(page + 1)}
            disabled={!hasNextPage || loading}
            className="inline-flex items-center gap-1 rounded-full border border-outline bg-white px-3 py-1 text-xs font-medium text-ink-muted hover:bg-surface disabled:opacity-45"
          >
            <span>Trang sau</span>
            <ChevronRight className="h-3.5 w-3.5" />
          </button>
        </div>
      </div>
    </Card>
  );
}
