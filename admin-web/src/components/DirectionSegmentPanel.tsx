import { ChevronLeft, ChevronRight, Minus, Pencil, Plus, Wand2 } from 'lucide-react';
import type { AdminVisitDto, LatLng } from '../api/types';
import { formatDistance } from '../utils/formatters';
import { computePolylineMeters } from '../utils/pathPointsUtils';

export interface DirectionSegmentPanelProps {
  segmentIndex: number;
  totalSegments: number;
  previousVisit: AdminVisitDto;
  selectedVisit: AdminVisitDto;
  selectedVertices: LatLng[];
  editMode: boolean;
  snappingSegment: boolean;
  disabled: boolean;
  newVertexLat: string;
  newVertexLng: string;
  onToggleEditMode: () => void;
  onSelectSegment: (index: number) => void;
  onNewVertexLatChange: (value: string) => void;
  onNewVertexLngChange: (value: string) => void;
  onSnapSegment: () => void;
  onResetStraightLine: () => void;
  onManualAddVertex: () => void;
  onRemoveVertex: (vertexIndex: number) => void;
}

export function DirectionSegmentPanel({
  segmentIndex,
  totalSegments,
  previousVisit,
  selectedVisit,
  selectedVertices,
  editMode,
  snappingSegment,
  disabled,
  newVertexLat,
  newVertexLng,
  onToggleEditMode,
  onSelectSegment,
  onNewVertexLatChange,
  onNewVertexLngChange,
  onSnapSegment,
  onResetStraightLine,
  onManualAddVertex,
  onRemoveVertex,
}: DirectionSegmentPanelProps) {
  const canPrev = segmentIndex > 1;
  const canNext = segmentIndex < totalSegments;

  return (
    <div className="space-y-2.5 rounded-3xl border border-[#BCCABC] bg-white/95 p-3.5 shadow-lg backdrop-blur-xs">
      {/* Row 1: Prev / Segment Summary / Next */}
      <div className="flex items-center gap-2">
        <button
          type="button"
          onClick={() => onSelectSegment(segmentIndex - 1)}
          disabled={!canPrev || disabled}
          aria-label="Đoạn trước"
          className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-[#BCCABC] bg-white text-[#3D4A3F] hover:bg-[#EEF6EB] disabled:opacity-35"
        >
          <ChevronLeft className="h-4 w-4" />
        </button>

        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-1.5">
            <span className="rounded-full bg-amber-100 px-2 py-0.5 text-[11px] font-bold text-amber-800">
              Đoạn #{segmentIndex}/{totalSegments}
            </span>
            <span className="text-xs font-medium text-[#3D4A3F]">
              {formatDistance(
                selectedVisit.lengthMeters || computePolylineMeters(selectedVertices),
              )}{' '}
              · {selectedVertices.length} đỉnh
            </span>
          </div>
          <div className="mt-0.5 truncate text-sm font-semibold text-[#161D17]">
            {previousVisit.stopName} → {selectedVisit.stopName}
          </div>
        </div>

        <button
          type="button"
          onClick={() => onSelectSegment(segmentIndex + 1)}
          disabled={!canNext || disabled}
          aria-label="Đoạn tiếp"
          className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-[#BCCABC] bg-white text-[#3D4A3F] hover:bg-[#EEF6EB] disabled:opacity-35"
        >
          <ChevronRight className="h-4 w-4" />
        </button>
      </div>

      {/* Row 2: Quick Action Pills */}
      <div className="flex flex-wrap items-center gap-1.5">
        <button
          type="button"
          onClick={onSnapSegment}
          disabled={snappingSegment || disabled}
          className="inline-flex items-center gap-1.5 rounded-full bg-[#0CA656] px-3.5 py-1.5 text-xs font-semibold text-white transition hover:bg-[#0A8F49] disabled:opacity-50"
        >
          <Wand2 className="h-3.5 w-3.5" />
          <span>{snappingSegment ? 'Đang snap...' : 'Auto-snap bám đường bộ'}</span>
        </button>

        <button
          type="button"
          onClick={onResetStraightLine}
          disabled={disabled}
          className="inline-flex items-center gap-1.5 rounded-full border border-[#BCCABC] bg-white px-3 py-1.5 text-xs font-semibold text-[#3D4A3F] transition hover:bg-[#EEF6EB] disabled:opacity-50"
        >
          <Minus className="h-3.5 w-3.5" />
          <span>Đường thẳng</span>
        </button>

        <button
          type="button"
          onClick={onToggleEditMode}
          disabled={disabled}
          aria-pressed={editMode}
          className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-semibold transition disabled:opacity-50 ${
            editMode
              ? 'border-[#F59E0B] bg-[#F59E0B] text-white'
              : 'border-[#BCCABC] bg-white text-[#3D4A3F] hover:bg-[#EEF6EB]'
          }`}
        >
          <Pencil className="h-3.5 w-3.5" />
          <span>{editMode ? 'Xong chỉnh tay' : 'Chỉnh tay'}</span>
        </button>
      </div>

      {/* Collapsible Manual Vertex Drawer (chỉ mở khi bấm Chỉnh tay) */}
      {editMode && (
        <div className="space-y-2 rounded-2xl border border-[#E3EAE0] bg-[#EEF6EB]/75 p-2.5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="text-xs font-semibold text-[#3D4A3F]">
              Chỉnh tay đỉnh polyline ({selectedVertices.length} đỉnh)
            </span>
            <div className="flex flex-wrap items-center gap-1.5">
              <input
                type="number"
                step="any"
                aria-label="Vĩ độ đỉnh mới"
                disabled={disabled}
                value={newVertexLat}
                onChange={(e) => onNewVertexLatChange(e.target.value)}
                placeholder="Lat"
                className="w-24 rounded-full border border-[#BCCABC] bg-white px-2.5 py-1 text-xs text-[#161D17] outline-none focus:border-[#0CA656] disabled:opacity-50"
              />
              <input
                type="number"
                step="any"
                aria-label="Kinh độ đỉnh mới"
                disabled={disabled}
                value={newVertexLng}
                onChange={(e) => onNewVertexLngChange(e.target.value)}
                placeholder="Lng"
                className="w-24 rounded-full border border-[#BCCABC] bg-white px-2.5 py-1 text-xs text-[#161D17] outline-none focus:border-[#0CA656] disabled:opacity-50"
              />
              <button
                type="button"
                disabled={disabled}
                onClick={onManualAddVertex}
                className="inline-flex items-center gap-1 rounded-full bg-[#F59E0B] px-2.5 py-1 text-xs font-semibold text-white hover:bg-[#D97706] disabled:opacity-50"
              >
                <Plus className="h-3 w-3" />
                <span>Chèn đỉnh</span>
              </button>
            </div>
          </div>

          <div className="flex max-h-20 flex-wrap gap-1 overflow-y-auto">
            {selectedVertices.map((pt, vIdx) => (
              <span
                key={`${vIdx}-${pt.lat}-${pt.lng}`}
                className="inline-flex items-center gap-1 rounded-full border border-[#BCCABC]/80 bg-white px-2 py-0.5 font-mono text-[11px] text-[#3D4A3F]"
              >
                <span>
                  #{vIdx + 1}: {pt.lng},{pt.lat}
                </span>
                <button
                  type="button"
                  onClick={() => onRemoveVertex(vIdx)}
                  disabled={selectedVertices.length <= 2 || disabled}
                  aria-label={`Xoá đỉnh ${vIdx + 1}`}
                  className="rounded-full text-[#6D7B6E] hover:text-[#BA1A1A] disabled:opacity-30"
                >
                  ×
                </button>
              </span>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
