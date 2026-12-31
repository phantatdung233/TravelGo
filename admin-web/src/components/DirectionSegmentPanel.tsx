import { useState } from 'react';
import { ChevronLeft, ChevronRight, Minus, Pencil, Plus, Wand2 } from 'lucide-react';
import type { AdminVisitDto, LatLng } from '../api/types';
import { formatDistance } from '../utils/formatters';
import { computePolylineMeters } from '../utils/pathPointsUtils';

interface SegmentSelection {
  index: number;
  total: number;
  previousVisit: AdminVisitDto;
  visit: AdminVisitDto;
  vertices: LatLng[];
}

interface SegmentEditorActions {
  onToggleEditMode: () => void;
  onSelectSegment: (index: number) => void;
  onSnapSegment: () => void;
  onResetStraightLine: () => void;
  onManualAddVertex: (latText: string, lngText: string) => boolean;
  onRemoveVertex: (vertexIndex: number) => void;
}

interface DirectionSegmentPanelProps {
  segment: SegmentSelection;
  editMode: boolean;
  snapping: boolean;
  disabled: boolean;
  actions: SegmentEditorActions;
}

export function DirectionSegmentPanel({
  segment,
  editMode,
  snapping,
  disabled,
  actions,
}: DirectionSegmentPanelProps) {
  const [newVertexLat, setNewVertexLat] = useState('');
  const [newVertexLng, setNewVertexLng] = useState('');

  const canPrev = segment.index > 1;
  const canNext = segment.index < segment.total;

  const handleAddClick = () => {
    if (actions.onManualAddVertex(newVertexLat, newVertexLng)) {
      setNewVertexLat('');
      setNewVertexLng('');
    }
  };

  return (
    <div className="space-y-2.5 rounded-3xl border border-outline bg-white/95 p-3.5 shadow-lg backdrop-blur-xs">
      <div className="flex items-center gap-2">
        <button
          type="button"
          onClick={() => actions.onSelectSegment(segment.index - 1)}
          disabled={!canPrev || disabled}
          aria-label="Đoạn trước"
          className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-outline bg-white text-ink-muted hover:bg-surface-low disabled:opacity-35"
        >
          <ChevronLeft className="h-4 w-4" />
        </button>

        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-1.5">
            <span className="rounded-full bg-amber-100 px-2 py-0.5 text-[11px] font-bold text-amber-800">
              Đoạn #{segment.index}/{segment.total}
            </span>
            <span className="text-xs font-medium text-ink-muted">
              {formatDistance(
                segment.visit.lengthMeters || computePolylineMeters(segment.vertices),
              )}{' '}
              · {segment.vertices.length} đỉnh
            </span>
          </div>
          <div className="mt-0.5 truncate text-sm font-semibold text-ink">
            {segment.previousVisit.stopName} → {segment.visit.stopName}
          </div>
        </div>

        <button
          type="button"
          onClick={() => actions.onSelectSegment(segment.index + 1)}
          disabled={!canNext || disabled}
          aria-label="Đoạn tiếp"
          className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-outline bg-white text-ink-muted hover:bg-surface-low disabled:opacity-35"
        >
          <ChevronRight className="h-4 w-4" />
        </button>
      </div>

      <div className="flex flex-wrap items-center gap-1.5">
        <button
          type="button"
          onClick={actions.onSnapSegment}
          disabled={snapping || disabled}
          className="inline-flex items-center gap-1.5 rounded-full bg-brand px-3.5 py-1.5 text-xs font-semibold text-white transition hover:bg-brand-hover disabled:opacity-50"
        >
          <Wand2 className="h-3.5 w-3.5" />
          <span>{snapping ? 'Đang snap...' : 'Auto-snap bám đường bộ'}</span>
        </button>

        <button
          type="button"
          onClick={actions.onResetStraightLine}
          disabled={disabled}
          className="inline-flex items-center gap-1.5 rounded-full border border-outline bg-white px-3 py-1.5 text-xs font-semibold text-ink-muted transition hover:bg-surface-low disabled:opacity-50"
        >
          <Minus className="h-3.5 w-3.5" />
          <span>Đường thẳng</span>
        </button>

        <button
          type="button"
          onClick={actions.onToggleEditMode}
          disabled={disabled}
          aria-pressed={editMode}
          className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-semibold transition disabled:opacity-50 ${
            editMode
              ? 'border-return bg-return text-white'
              : 'border-outline bg-white text-ink-muted hover:bg-surface-low'
          }`}
        >
          <Pencil className="h-3.5 w-3.5" />
          <span>{editMode ? 'Xong chỉnh tay' : 'Chỉnh tay'}</span>
        </button>
      </div>

      {editMode && (
        <div className="space-y-2 rounded-2xl border border-surface-high bg-surface-low/75 p-2.5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="text-xs font-semibold text-ink-muted">
              Chỉnh tay đỉnh polyline ({segment.vertices.length} đỉnh)
            </span>
            <div className="flex flex-wrap items-center gap-1.5">
              <input
                type="number"
                step="any"
                aria-label="Vĩ độ đỉnh mới"
                disabled={disabled}
                value={newVertexLat}
                onChange={(e) => setNewVertexLat(e.target.value)}
                placeholder="Lat"
                className="w-24 rounded-full border border-outline bg-white px-2.5 py-1 text-xs text-ink outline-none focus:border-brand disabled:opacity-50"
              />
              <input
                type="number"
                step="any"
                aria-label="Kinh độ đỉnh mới"
                disabled={disabled}
                value={newVertexLng}
                onChange={(e) => setNewVertexLng(e.target.value)}
                placeholder="Lng"
                className="w-24 rounded-full border border-outline bg-white px-2.5 py-1 text-xs text-ink outline-none focus:border-brand disabled:opacity-50"
              />
              <button
                type="button"
                disabled={disabled}
                onClick={handleAddClick}
                className="inline-flex items-center gap-1 rounded-full bg-return px-2.5 py-1 text-xs font-semibold text-white hover:bg-return-hover disabled:opacity-50"
              >
                <Plus className="h-3 w-3" />
                <span>Chèn đỉnh</span>
              </button>
            </div>
          </div>

          <div className="flex max-h-20 flex-wrap gap-1 overflow-y-auto">
            {segment.vertices.map((pt, vIdx) => (
              <span
                key={`${vIdx}-${pt.lat}-${pt.lng}`}
                className="inline-flex items-center gap-1 rounded-full border border-outline/80 bg-white px-2 py-0.5 font-mono text-[11px] text-ink-muted"
              >
                <span>
                  #{vIdx + 1}: {pt.lng},{pt.lat}
                </span>
                <button
                  type="button"
                  onClick={() => actions.onRemoveVertex(vIdx)}
                  disabled={segment.vertices.length <= 2 || disabled}
                  aria-label={`Xoá đỉnh ${vIdx + 1}`}
                  className="rounded-full text-ink-subtle hover:text-danger disabled:opacity-30"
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
