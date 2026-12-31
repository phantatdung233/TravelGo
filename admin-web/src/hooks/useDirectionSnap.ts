import { useCallback, useState, type Dispatch, type MutableRefObject, type SetStateAction } from 'react';
import { getApiErrorMessage, type AdminApiClient } from '../api/client';
import type { AdminVisitDto } from '../api/types';
import { formatDistance } from '../utils/formatters';

const BATCH_SNAP_DELAY_MS = 200;

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => window.setTimeout(resolve, ms));
}

interface UseDirectionSnapParams {
  api: AdminApiClient;
  visits: AdminVisitDto[];
  selectedSegmentIndex: number | null;
  sessionRef: MutableRefObject<number>;
  setVisits: Dispatch<SetStateAction<AdminVisitDto[]>>;
  setIsDirty: (dirty: boolean) => void;
  setError: (message: string | null) => void;
  setWarningToast: (message: string | null) => void;
  setNotice: (message: string | null) => void;
}

export function useDirectionSnap({
  api,
  visits,
  selectedSegmentIndex,
  sessionRef,
  setVisits,
  setIsDirty,
  setError,
  setWarningToast,
  setNotice,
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
    setError(null);
    setWarningToast(null);
    setNotice(null);

    try {
      const result = await api.snapRoute({
        points: [
          { lat: fromVisit.lat, lng: fromVisit.lng },
          { lat: toVisit.lat, lng: toVisit.lng },
        ],
      });
      if (sessionRef.current !== session) return;

      setVisits((prev) =>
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
      setIsDirty(true);

      if (!result.snapped || result.warning) {
        setWarningToast(result.warning ?? 'Đã dùng đường thẳng dự phòng.');
      } else {
        setNotice(`Đã bám đường đoạn #${targetIndex} (${formatDistance(result.lengthMeters)}).`);
      }
    } catch (err) {
      if (sessionRef.current !== session) return;
      setError(getApiErrorMessage(err, 'Auto-snap thất bại.'));
    } finally {
      if (sessionRef.current === session) {
        setSnappingSegment(false);
      }
    }
  }, [
    api,
    visits,
    selectedSegmentIndex,
    sessionRef,
    setVisits,
    setIsDirty,
    setError,
    setWarningToast,
    setNotice,
  ]);

  const snapAllSegments = useCallback(async () => {
    if (visits.length < 2) return;
    const session = sessionRef.current;

    setSnappingAll(true);
    setError(null);
    setWarningToast(null);
    setNotice(null);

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

      setVisits(updated);
      setIsDirty(true);

      if (stoppedAtSegment !== null) {
        setWarningToast(
          `Dừng tại đoạn #${stoppedAtSegment} (${snappedCount}/${updated.length - 1}): ${stoppedReason}`,
        );
      } else {
        setNotice(`Đã bám đường ${updated.length - 1} đoạn.`);
      }
    } catch (err) {
      if (sessionRef.current !== session) return;
      if (snappedCount > 0) {
        setVisits(updated);
        setIsDirty(true);
      }
      setError(getApiErrorMessage(err, 'Auto-snap toàn chiều thất bại.'));
    } finally {
      if (sessionRef.current === session) {
        setSnappingAll(false);
      }
    }
  }, [
    api,
    visits,
    sessionRef,
    setVisits,
    setIsDirty,
    setError,
    setWarningToast,
    setNotice,
  ]);

  return {
    snappingSegment,
    snappingAll,
    resetSnapping,
    snapSelectedSegment,
    snapAllSegments,
  };
}
