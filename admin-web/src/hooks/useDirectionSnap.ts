import { useCallback, useState, type RefObject, type SetStateAction } from 'react';
import { getApiErrorMessage, type AdminApiClient } from '../api/client';
import type { AdminVisitDto } from '../api/types';
import { formatDistance } from '../utils/formatters';

const BATCH_SNAP_DELAY_MS = 200;

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => window.setTimeout(resolve, ms));
}

export interface DirectionSnapFeedback {
  clear: () => void;
  onError: (message: string) => void;
  onWarning: (message: string) => void;
  onNotice: (message: string) => void;
}

interface UseDirectionSnapParams {
  api: AdminApiClient;
  visits: AdminVisitDto[];
  selectedSegmentIndex: number | null;
  sessionRef: RefObject<number>;
  onApplyVisits: (updater: SetStateAction<AdminVisitDto[]>) => void;
  feedback: DirectionSnapFeedback;
}

export function useDirectionSnap({
  api,
  visits,
  selectedSegmentIndex,
  sessionRef,
  onApplyVisits,
  feedback,
}: UseDirectionSnapParams) {
  const [snappingSegment, setSnappingSegment] = useState(false);
  const [snappingAll, setSnappingAll] = useState(false);

  const resetSnapping = useCallback(() => {
    setSnappingSegment(false);
    setSnappingAll(false);
  }, []);

  const snapSelectedSegment = useCallback(async () => {
    if (selectedSegmentIndex === null || selectedSegmentIndex < 1) return;
    const fromVisit = visits[selectedSegmentIndex - 1];
    const toVisit = visits[selectedSegmentIndex];
    if (!fromVisit || !toVisit) return;

    const session = sessionRef.current;
    const targetIndex = selectedSegmentIndex;

    setSnappingSegment(true);
    feedback.clear();

    try {
      const result = await api.snapRoute({
        points: [
          { lat: fromVisit.lat, lng: fromVisit.lng },
          { lat: toVisit.lat, lng: toVisit.lng },
        ],
      });
      if (sessionRef.current !== session) return;

      onApplyVisits((prev) =>
        prev.map((visit, idx) =>
          idx === targetIndex
            ? {
                ...visit,
                pathPoints: result.pathPoints,
                lengthMeters: result.lengthMeters,
              }
            : visit,
        ),
      );

      if (!result.snapped || result.warning) {
        feedback.onWarning(result.warning ?? 'Đã dùng đường thẳng dự phòng.');
      } else {
        feedback.onNotice(`Đã bám đường đoạn #${targetIndex} (${formatDistance(result.lengthMeters)}).`);
      }
    } catch (err) {
      if (sessionRef.current !== session) return;
      feedback.onError(getApiErrorMessage(err, 'Auto-snap thất bại.'));
    } finally {
      if (sessionRef.current === session) {
        setSnappingSegment(false);
      }
    }
  }, [api, visits, selectedSegmentIndex, sessionRef, onApplyVisits, feedback]);

  const snapAllSegments = useCallback(async () => {
    if (visits.length < 2) return;
    const session = sessionRef.current;

    setSnappingAll(true);
    feedback.clear();

    const updated = [...visits];
    let snappedCount = 0;
    let stoppedReason: string | null = null;
    let stoppedAtSegment: number | null = null;

    try {
      for (let i = 1; i < updated.length; i += 1) {
        if (sessionRef.current !== session) return;
        if (i > 1) {
          await sleep(BATCH_SNAP_DELAY_MS);
          if (sessionRef.current !== session) return;
        }
        const fromVisit = updated[i - 1];
        const toVisit = updated[i];
        const res = await api.snapRoute({
          points: [
            { lat: fromVisit.lat, lng: fromVisit.lng },
            { lat: toVisit.lat, lng: toVisit.lng },
          ],
        });
        if (sessionRef.current !== session) return;

        updated[i] = {
          ...toVisit,
          pathPoints: res.pathPoints,
          lengthMeters: res.lengthMeters,
        };

        if (!res.snapped) {
          stoppedReason = res.warning ?? 'Dịch vụ định tuyến tạm lỗi.';
          stoppedAtSegment = i;
          break;
        }
        snappedCount += 1;
      }

      if (sessionRef.current !== session) return;

      onApplyVisits(updated);

      if (stoppedAtSegment !== null) {
        feedback.onWarning(
          `Dừng tại đoạn #${stoppedAtSegment} (${snappedCount}/${updated.length - 1}): ${stoppedReason}`,
        );
      } else {
        feedback.onNotice(`Đã bám đường ${updated.length - 1} đoạn.`);
      }
    } catch (err) {
      if (sessionRef.current !== session) return;
      if (snappedCount > 0) {
        onApplyVisits(updated);
      }
      feedback.onError(getApiErrorMessage(err, 'Auto-snap toàn chiều thất bại.'));
    } finally {
      if (sessionRef.current === session) {
        setSnappingAll(false);
      }
    }
  }, [api, visits, sessionRef, onApplyVisits, feedback]);

  return {
    snappingSegment,
    snappingAll,
    resetSnapping,
    snapSelectedSegment,
    snapAllSegments,
  };
}
