import { Minus, Plus, Wand2 } from 'lucide-react';
import type { AdminVisitDto, LatLng } from '../api/types';
import { formatDistance } from '../utils/formatters';
import { computePolylineMeters } from '../utils/pathPointsUtils';

export interface DirectionSegmentPanelProps {
  segmentIndex: number;
  previousVisit: AdminVisitDto;
  selectedVisit: AdminVisitDto;
  selectedVertices: LatLng[];
  snappingSegment: boolean;
  disabled: boolean;
  newVertexLat: string;
  newVertexLng: string;
  onNewVertexLatChange: (value: string) => void;
  onNewVertexLngChange: (value: string) => void;
  onSnapSegment: () => void;
  onResetStraightLine: () => void;
  onManualAddVertex: () => void;
  onRemoveVertex: (vertexIndex: number) => void;
}

export function DirectionSegmentPanel({
  segmentIndex,
  previousVisit,
  selectedVisit,
  selectedVertices,
  snappingSegment,
  disabled,
  newVertexLat,
  newVertexLng,
  onNewVertexLatChange,
  onNewVertexLngChange,
  onSnapSegment,
  onResetStraightLine,
  onManualAddVertex,
  onRemoveVertex,
}: DirectionSegmentPanelProps) {
  return (
    <div className="rounded-2xl border border-amber-200 bg-white p-4 space-y-3">
      <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="text-xs font-semibold uppercase tracking-wide text-amber-700">
            Đoạn hình dạng #{segmentIndex}
          </div>
          <div className="text-sm font-semibold text-slate-900">
            {previousVisit.stopName} → {selectedVisit.stopName}
          </div>
          <div className="text-xs text-slate-500">
            {selectedVertices.length} đỉnh ·{' '}
            {formatDistance(
              selectedVisit.lengthMeters || computePolylineMeters(selectedVertices),
            )}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={onSnapSegment}
            disabled={snappingSegment || disabled}
            className="inline-flex items-center gap-1.5 rounded-xl bg-[#006B46] px-3.5 py-2 text-xs font-semibold text-white hover:bg-[#005738] disabled:opacity-50"
          >
            <Wand2 className="h-3.5 w-3.5" />
            <span>
              {snappingSegment ? 'Đang bám đường...' : 'Auto-snap bám đường bộ'}
            </span>
          </button>

          <button
            type="button"
            onClick={onResetStraightLine}
            disabled={disabled}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
          >
            <Minus className="h-3.5 w-3.5" />
            <span>Đường thẳng</span>
          </button>
        </div>
      </div>

      {/* Manual Vertex Editor Controls */}
      <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3 space-y-2.5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <span className="text-xs font-semibold text-slate-700">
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
              placeholder="Lat (VD: 10.775)"
              className="w-32 rounded-lg border border-slate-300 bg-white px-2 py-1 text-xs outline-none focus:border-[#006B46] disabled:opacity-50"
            />
            <input
              type="number"
              step="any"
              aria-label="Kinh độ đỉnh mới"
              disabled={disabled}
              value={newVertexLng}
              onChange={(e) => onNewVertexLngChange(e.target.value)}
              placeholder="Lng (VD: 106.701)"
              className="w-32 rounded-lg border border-slate-300 bg-white px-2 py-1 text-xs outline-none focus:border-[#006B46] disabled:opacity-50"
            />
            <button
              type="button"
              disabled={disabled}
              onClick={onManualAddVertex}
              className="inline-flex items-center gap-1 rounded-lg bg-amber-600 px-2.5 py-1 text-xs font-semibold text-white hover:bg-amber-700 disabled:opacity-50"
            >
              <Plus className="h-3 w-3" />
              <span>Chèn đỉnh</span>
            </button>
          </div>
        </div>

        <div className="flex max-h-24 flex-wrap gap-1.5 overflow-y-auto">
          {selectedVertices.map((pt, vIdx) => (
            <span
              key={`${vIdx}-${pt.lat}-${pt.lng}`}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2 py-1 font-mono text-[11px] text-slate-700"
            >
              <span>
                #{vIdx + 1}: {pt.lng},{pt.lat}
              </span>
              <button
                type="button"
                onClick={() => onRemoveVertex(vIdx)}
                disabled={selectedVertices.length <= 2 || disabled}
                aria-label={`Xoá đỉnh ${vIdx + 1}`}
                className="rounded text-slate-400 hover:text-[#BA1A1A] disabled:opacity-30"
              >
                ×
              </button>
            </span>
          ))}
        </div>
      </div>
    </div>
  );
}
