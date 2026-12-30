import { ArrowDown, ArrowUp, Plus, Search, Trash2 } from 'lucide-react';
import type { AdminStopDto, AdminVisitDto } from '../api/types';
import { formatDistance } from '../utils/formatters';
import { parsePathPoints } from '../utils/pathPointsUtils';

export interface DirectionVisitsPanelProps {
  visits: AdminVisitDto[];
  loadingDirection: boolean;
  disabled: boolean;
  selectedSegmentIndex: number | null;
  onSelectSegment: (index: number) => void;
  onMoveVisit: (index: number, delta: -1 | 1) => void;
  onRemoveVisit: (index: number) => void;
  stopSearch: string;
  onStopSearchChange: (value: string) => void;
  searchingStops: boolean;
  stopResults: AdminStopDto[];
  onAppendStop: (stop: AdminStopDto) => void;
}

export function DirectionVisitsPanel({
  visits,
  loadingDirection,
  disabled,
  selectedSegmentIndex,
  onSelectSegment,
  onMoveVisit,
  onRemoveVisit,
  stopSearch,
  onStopSearchChange,
  searchingStops,
  stopResults,
  onAppendStop,
}: DirectionVisitsPanelProps) {
  return (
    <div className="flex flex-col gap-4 lg:col-span-5">
      <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white">
        <div className="border-b border-slate-100 px-4 py-3">
          <h2 className="text-sm font-semibold text-slate-900">
            Danh sách Lượt trạm ({visits.length})
          </h2>
          <p className="text-xs text-slate-500">
            Chọn lượt trạm từ #2 trở đi để chỉnh Đoạn hình dạng đi tới trạm đó.
          </p>
        </div>

        <div className="max-h-[420px] divide-y divide-slate-100 overflow-y-auto">
          {loadingDirection ? (
            <div className="px-4 py-8 text-center text-sm text-slate-500">
              Đang tải lượt trạm...
            </div>
          ) : visits.length === 0 ? (
            <div className="px-4 py-8 text-center text-sm text-slate-500">
              Chiều tuyến chưa có lượt trạm nào. Hãy tìm và thêm trạm bên dưới.
            </div>
          ) : (
            visits.map((visit, idx) => {
              const isSelected = selectedSegmentIndex === idx;
              const vertexCount = idx === 0 ? 0 : parsePathPoints(visit.pathPoints).length;
              return (
                <div
                  key={`${visit.stopId}-${idx}`}
                  className={`flex items-center justify-between gap-2 px-3.5 py-2.5 transition-colors ${
                    isSelected ? 'bg-amber-50/80' : 'hover:bg-slate-50'
                  }`}
                >
                  <button
                    type="button"
                    onClick={() => {
                      if (idx >= 1) onSelectSegment(idx);
                    }}
                    disabled={idx === 0 || disabled}
                    className="flex min-w-0 flex-1 items-start gap-2.5 text-left disabled:cursor-default"
                  >
                    <span
                      className={`mt-0.5 inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-xs font-bold ${
                        isSelected
                          ? 'bg-amber-600 text-white'
                          : 'bg-[#006B46] text-white'
                      }`}
                    >
                      {idx + 1}
                    </span>
                    <div className="min-w-0">
                      <div className="truncate text-sm font-semibold text-slate-900">
                        {visit.stopName}
                      </div>
                      <div className="text-xs text-slate-500">
                        {idx === 0
                          ? 'Trạm đầu chiều (không có đoạn hình dạng)'
                          : `Đoạn #${idx}: ${vertexCount} đỉnh · ${formatDistance(
                              visit.lengthMeters,
                            )}`}
                      </div>
                    </div>
                  </button>

                  <div className="flex shrink-0 items-center gap-1">
                    <button
                      type="button"
                      onClick={() => onMoveVisit(idx, -1)}
                      disabled={idx === 0 || disabled}
                      aria-label={`Di chuyển lên ${visit.stopName}`}
                      className="rounded-lg border border-slate-200 p-1 text-slate-600 hover:bg-slate-100 disabled:opacity-35"
                    >
                      <ArrowUp className="h-3.5 w-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => onMoveVisit(idx, 1)}
                      disabled={idx === visits.length - 1 || disabled}
                      aria-label={`Di chuyển xuống ${visit.stopName}`}
                      className="rounded-lg border border-slate-200 p-1 text-slate-600 hover:bg-slate-100 disabled:opacity-35"
                    >
                      <ArrowDown className="h-3.5 w-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => onRemoveVisit(idx)}
                      disabled={disabled}
                      aria-label={`Xoá lượt trạm ${visit.stopName}`}
                      className="rounded-lg border border-red-200 p-1 text-[#BA1A1A] hover:bg-red-50 disabled:opacity-35"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              );
            })
          )}
        </div>

        {/* Append Stop Search */}
        <div className="border-t border-slate-100 bg-slate-50/70 p-3.5">
          <label
            htmlFor="append-stop-search"
            className="mb-1.5 block text-xs font-semibold text-slate-700"
          >
            Thêm trạm vào cuối chiều tuyến
          </label>
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              id="append-stop-search"
              type="search"
              disabled={disabled}
              value={stopSearch}
              onChange={(e) => onStopSearchChange(e.target.value)}
              placeholder="Tìm tên trạm để thêm..."
              className="w-full rounded-xl border border-slate-300 bg-white py-2 pl-9 pr-3 text-sm outline-none focus:border-[#006B46] disabled:opacity-50"
            />
          </div>

          {searchingStops && (
            <div className="mt-2 text-xs text-slate-500">Đang tìm trạm...</div>
          )}

          {stopResults.length > 0 && (
            <ul className="mt-2 max-h-40 divide-y divide-slate-100 overflow-y-auto rounded-xl border border-slate-200 bg-white">
              {stopResults.map((stop) => (
                <li key={stop.id}>
                  <button
                    type="button"
                    disabled={disabled}
                    onClick={() => onAppendStop(stop)}
                    className="flex w-full items-center justify-between gap-2 px-3 py-2 text-left text-xs hover:bg-emerald-50 disabled:opacity-50"
                  >
                    <div className="min-w-0">
                      <div className="truncate font-semibold text-slate-800">{stop.name}</div>
                      <div className="truncate text-slate-500">{stop.address}</div>
                    </div>
                    <span className="inline-flex shrink-0 items-center gap-1 rounded-md bg-emerald-50 px-2 py-0.5 font-semibold text-[#006B46]">
                      <Plus className="h-3 w-3" />
                      Thêm
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </div>
  );
}
