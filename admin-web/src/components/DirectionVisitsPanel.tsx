import { useEffect, useRef, useState } from 'react';
import { ArrowDown, ArrowUp, Plus, Search, Trash2, X } from 'lucide-react';
import type { AdminStopDto, AdminVisitDto } from '../api/types';
import { formatDistance } from '../utils/formatters';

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
  const [showAddStop, setShowAddStop] = useState(false);
  const addInputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (showAddStop) {
      addInputRef.current?.focus();
    }
  }, [showAddStop]);

  return (
    <div className="flex min-h-0 flex-col overflow-hidden rounded-2xl border border-[#BCCABC]/70 bg-white lg:col-span-4 xl:col-span-3">
      {/* Panel Header */}
      <div className="flex shrink-0 items-center justify-between gap-2 border-b border-[#E3EAE0] px-3.5 py-2.5">
        <div className="flex items-center gap-2">
          <h2 className="text-sm font-bold text-[#161D17]">Lượt trạm</h2>
          <span className="rounded-full bg-[#BBEFC4] px-2 py-0.5 text-xs font-semibold text-[#1A4627]">
            {visits.length}
          </span>
        </div>

        <button
          type="button"
          disabled={disabled}
          onClick={() => {
            setShowAddStop((prev) => {
              if (prev) onStopSearchChange('');
              return !prev;
            });
          }}
          className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-xs font-semibold transition disabled:opacity-50 ${
            showAddStop
              ? 'bg-[#E3EAE0] text-[#3D4A3F]'
              : 'bg-[#EEF6EB] text-[#0CA656] hover:bg-[#BBEFC4]/70'
          }`}
        >
          {showAddStop ? <X className="h-3.5 w-3.5" /> : <Plus className="h-3.5 w-3.5" />}
          <span>{showAddStop ? 'Đóng' : 'Thêm trạm'}</span>
        </button>
      </div>

      {/* Collapsible Quick Append Stop Drawer */}
      {showAddStop && (
        <div className="shrink-0 border-b border-[#E3EAE0] bg-[#EEF6EB]/65 p-2.5">
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-[#6D7B6E]" />
            <input
              ref={addInputRef}
              id="append-stop-search"
              type="search"
              aria-label="Tìm trạm để thêm"
              disabled={disabled}
              value={stopSearch}
              onChange={(e) => onStopSearchChange(e.target.value)}
              placeholder="Tìm trạm để thêm cuối tuyến..."
              className="w-full rounded-full border border-[#BCCABC] bg-white py-1.5 pl-8 pr-3 text-xs text-[#161D17] outline-none focus:border-[#0CA656] disabled:opacity-50"
            />
          </div>

          {searchingStops && <div className="mt-1.5 text-xs text-[#3D4A3F]">Đang tìm...</div>}

          {stopResults.length > 0 && (
            <ul className="mt-2 max-h-40 divide-y divide-[#E3EAE0]/70 overflow-y-auto rounded-2xl border border-[#BCCABC]/70 bg-white">
              {stopResults.map((stop) => (
                <li key={stop.id}>
                  <button
                    type="button"
                    disabled={disabled}
                    onClick={() => onAppendStop(stop)}
                    className="flex w-full items-center justify-between gap-2 px-3 py-1.5 text-left text-xs hover:bg-[#EEF6EB] disabled:opacity-50"
                  >
                    <div className="min-w-0">
                      <div className="truncate font-semibold text-[#161D17]">{stop.name}</div>
                      <div className="truncate text-[11px] text-[#3D4A3F]/80">{stop.address}</div>
                    </div>
                    <span className="inline-flex shrink-0 items-center gap-0.5 rounded-full bg-[#0CA656] px-2 py-0.5 font-semibold text-white">
                      <Plus className="h-3 w-3" />
                      Thêm
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}

      {/* Connected Stop Timeline */}
      <div className="min-h-0 flex-1 overflow-y-auto py-1">
        {loadingDirection ? (
          <div className="px-4 py-8 text-center text-sm text-[#3D4A3F]">Đang tải...</div>
        ) : visits.length === 0 ? (
          <div className="px-4 py-8 text-center text-sm text-[#3D4A3F]">Chưa có trạm.</div>
        ) : (
          visits.map((visit, idx) => {
            const isSelected = selectedSegmentIndex === idx;
            const isFirst = idx === 0;
            const isLast = idx === visits.length - 1;
            return (
              <div
                key={`${visit.stopId}-${idx}`}
                className={`group relative flex items-center justify-between gap-1.5 px-3 py-2 transition-colors ${
                  isSelected ? 'bg-amber-50/90' : 'hover:bg-[#F4FCF1]'
                }`}
              >
                {/* Vertical timeline rail */}
                {!isFirst && (
                  <span
                    aria-hidden="true"
                    className={`pointer-events-none absolute left-[23px] top-0 h-1/2 w-0.5 ${
                      isSelected ? 'bg-[#F59E0B]' : 'bg-[#0CA656]/35'
                    }`}
                  />
                )}
                {!isLast && (
                  <span
                    aria-hidden="true"
                    className={`pointer-events-none absolute bottom-0 left-[23px] h-1/2 w-0.5 ${
                      selectedSegmentIndex === idx + 1 ? 'bg-[#F59E0B]' : 'bg-[#0CA656]/35'
                    }`}
                  />
                )}

                <button
                  type="button"
                  onClick={() => {
                    if (idx >= 1) onSelectSegment(idx);
                  }}
                  disabled={idx === 0 || disabled}
                  className="relative z-10 flex min-w-0 flex-1 items-center gap-2.5 text-left disabled:cursor-default"
                >
                  <span
                    className={`inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[11px] font-bold text-white ring-2 ring-white ${
                      isSelected
                        ? 'bg-[#F59E0B]'
                        : isLast && visits.length > 1
                          ? 'bg-[#161D17]'
                          : 'bg-[#0CA656]'
                    }`}
                  >
                    {idx + 1}
                  </span>
                  <div className="min-w-0">
                    <div className="truncate text-xs font-semibold text-[#161D17]">
                      {visit.stopName}
                    </div>
                    <div className="text-[11px] text-[#3D4A3F]/80">
                      {isFirst ? 'Trạm đầu' : formatDistance(visit.lengthMeters)}
                    </div>
                  </div>
                </button>

                <div className="relative z-10 flex shrink-0 items-center gap-0.5 opacity-65 transition-opacity group-hover:opacity-100">
                  <button
                    type="button"
                    onClick={() => onMoveVisit(idx, -1)}
                    disabled={isFirst || disabled}
                    aria-label={`Di chuyển lên ${visit.stopName}`}
                    className="rounded-full p-1 text-[#3D4A3F] hover:bg-[#E3EAE0] disabled:opacity-25"
                  >
                    <ArrowUp className="h-3.5 w-3.5" />
                  </button>
                  <button
                    type="button"
                    onClick={() => onMoveVisit(idx, 1)}
                    disabled={isLast || disabled}
                    aria-label={`Di chuyển xuống ${visit.stopName}`}
                    className="rounded-full p-1 text-[#3D4A3F] hover:bg-[#E3EAE0] disabled:opacity-25"
                  >
                    <ArrowDown className="h-3.5 w-3.5" />
                  </button>
                  <button
                    type="button"
                    onClick={() => onRemoveVisit(idx)}
                    disabled={disabled}
                    aria-label={`Xoá lượt trạm ${visit.stopName}`}
                    className="rounded-full p-1 text-[#BA1A1A] hover:bg-red-50 disabled:opacity-25"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>
            );
          })
        )}
      </div>
    </div>
  );
}
