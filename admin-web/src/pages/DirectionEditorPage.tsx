import { Save, Sparkles } from 'lucide-react';
import { DirectionMapEditor } from '../components/DirectionMapEditor';
import { DirectionSegmentPanel } from '../components/DirectionSegmentPanel';
import { DirectionVisitsPanel } from '../components/DirectionVisitsPanel';
import { RoutePickerDropdown } from '../components/RoutePickerDropdown';
import { Card } from '../components/ui/Card';
import { StatusBanner } from '../components/ui/StatusBanner';
import { useDirectionEditor } from '../hooks/useDirectionEditor';

export function DirectionEditorPage() {
  const editor = useDirectionEditor();
  const switchingDisabled = editor.snappingAll || editor.saving;
  const controlsDisabled = editor.snappingAll || editor.snappingSegment || editor.saving;

  return (
    <div className="flex flex-col gap-3 lg:h-[calc(100vh-2rem)]">
      <Card className="flex shrink-0 flex-wrap items-center gap-2.5 px-3.5 py-2.5">
        <RoutePickerDropdown
          routes={editor.routes}
          selectedRouteId={editor.selectedRouteId}
          disabled={editor.loadingRoutes || switchingDisabled}
          onSelect={(id) => editor.updateRouteSelection(id, editor.activeDirection)}
        />

        <div className="inline-flex rounded-full bg-surface-high p-1" role="tablist">
          {([0, 1] as const).map((dir) => {
            const selected = editor.activeDirection === dir;
            return (
              <button
                key={dir}
                type="button"
                role="tab"
                disabled={switchingDisabled}
                aria-selected={selected}
                onClick={() => {
                  if (editor.selectedRouteId !== null) {
                    editor.updateRouteSelection(editor.selectedRouteId, dir);
                  }
                }}
                className={`inline-flex items-center gap-1.5 rounded-full px-3.5 py-1 text-xs font-semibold transition-colors disabled:opacity-50 ${
                  selected
                    ? 'bg-brand text-white'
                    : 'text-ink-muted hover:text-ink'
                }`}
              >
                <span
                  className={`h-2 w-2 rounded-full border ${
                    dir === 0 ? 'bg-outbound' : 'bg-return'
                  } ${selected ? 'border-white/90' : 'border-white'}`}
                />
                <span>{dir === 0 ? 'Chiều đi' : 'Chiều về'}</span>
              </button>
            );
          })}
        </div>

        <div className="ml-auto flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => void editor.snapAllSegments()}
            disabled={controlsDisabled || editor.visits.length < 2}
            className="inline-flex items-center gap-1.5 rounded-full border border-amber-300 bg-amber-50 px-3 py-1.5 text-xs font-semibold text-amber-900 transition hover:bg-amber-100 disabled:opacity-50"
          >
            <Sparkles className="h-3.5 w-3.5" />
            <span>{editor.snappingAll ? 'Đang snap...' : 'Auto-snap toàn chiều'}</span>
          </button>

          <button
            type="button"
            onClick={() => void editor.saveDirection()}
            disabled={controlsDisabled || !editor.directionId}
            className="inline-flex items-center gap-1.5 rounded-full bg-brand px-4 py-1.5 text-xs font-semibold text-white transition hover:bg-brand-hover disabled:opacity-50"
          >
            <Save className="h-3.5 w-3.5" />
            <span>
              {editor.saving
                ? 'Đang lưu...'
                : editor.isDirty
                  ? 'Lưu chiều tuyến *'
                  : 'Lưu chiều tuyến'}
            </span>
          </button>
        </div>
      </Card>

      {editor.warningToast && (
        <StatusBanner
          variant="warning"
          message={editor.warningToast}
          onDismiss={editor.clearWarningToast}
          compact
          className="shrink-0"
        />
      )}

      {editor.notice && (
        <StatusBanner
          variant="success"
          message={editor.notice}
          onDismiss={editor.clearNotice}
          compact
          className="shrink-0"
        />
      )}

      {editor.error && (
        <StatusBanner variant="error" message={editor.error} compact className="shrink-0" />
      )}

      <div className="grid min-h-0 flex-1 grid-cols-1 gap-3 lg:grid-cols-12">
        <DirectionVisitsPanel
          visits={editor.visits}
          loading={editor.loadingDirection}
          disabled={controlsDisabled}
          selectedSegmentIndex={editor.selectedSegmentIndex}
          actions={editor.visitActions}
        />

        <div className="min-h-[520px] lg:col-span-8 xl:col-span-9">
          <DirectionMapEditor
            directionKey={editor.directionId ?? 'none'}
            visits={editor.visits}
            selectedSegmentIndex={editor.selectedSegmentIndex}
            editMode={editor.editMode}
            disabled={controlsDisabled}
            focusSignal={editor.focusSignal}
            actions={editor.mapActions}
            bottomOverlay={
              editor.selectedSegment ? (
                <DirectionSegmentPanel
                  segment={editor.selectedSegment}
                  editMode={editor.editMode}
                  snapping={editor.snappingSegment}
                  disabled={controlsDisabled}
                  actions={editor.segmentActions}
                />
              ) : undefined
            }
          />
        </div>
      </div>
    </div>
  );
}
