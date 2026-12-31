import { useCallback, useEffect, useState } from 'react';
import { getApiErrorMessage, isApiError } from '../api/client';
import type {
  AdminReleaseDto,
  PublishReleaseInputDto,
  ValidationReportDto,
} from '../api/types';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { PublishReleaseCard } from '../components/releases/PublishReleaseCard';
import { ReleaseHistoryTable } from '../components/releases/ReleaseHistoryTable';
import { ValidationCard } from '../components/releases/ValidationCard';
import { FIELD_INPUT_CLASS, FormField } from '../components/ui/FormField';
import { StatusBanner } from '../components/ui/StatusBanner';
import { useApiClient } from '../context/ApiContext';
import { useReleaseRefresh } from '../context/ReleaseRefreshContext';

export function ReleasesPage() {
  const api = useApiClient();
  const { setActiveVersion, refreshActiveVersion } = useReleaseRefresh();

  const [releases, setReleases] = useState<AdminReleaseDto[]>([]);
  const [loadingReleases, setLoadingReleases] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [validating, setValidating] = useState(false);
  const [validationReport, setValidationReport] = useState<ValidationReportDto | null>(null);

  const [publishing, setPublishing] = useState(false);
  const [rollbackTarget, setRollbackTarget] = useState<AdminReleaseDto | null>(null);
  const [rollbackNotes, setRollbackNotes] = useState('');
  const [rollingBack, setRollingBack] = useState(false);

  const fetchReleases = useCallback(async () => {
    setLoadingReleases(true);
    try {
      const res = await api.listReleases();
      setReleases(res.items);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Không tải được lịch sử phát hành.'));
    } finally {
      setLoadingReleases(false);
    }
  }, [api]);

  useEffect(() => {
    void fetchReleases();
  }, [fetchReleases]);

  const handleValidate = async () => {
    setValidating(true);
    setError(null);
    setNotice(null);
    try {
      const report = await api.validateRelease();
      setValidationReport(report);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Kiểm định thất bại.'));
    } finally {
      setValidating(false);
    }
  };

  const handlePublish = async (input: PublishReleaseInputDto): Promise<boolean> => {
    setPublishing(true);
    setError(null);
    setNotice(null);
    try {
      const created = await api.publishRelease(input);
      setActiveVersion(created.version);
      void refreshActiveVersion();
      setNotice(`Đã phát hành v${created.version}.`);
      await fetchReleases();
      return true;
    } catch (err) {
      if (isApiError(err) && err.status === 422 && err.report) {
        setValidationReport(err.report);
        setError('Phát hành bị chặn do dữ liệu chưa vượt qua kiểm định.');
      } else {
        setError(getApiErrorMessage(err, 'Phát hành thất bại.'));
      }
      return false;
    } finally {
      setPublishing(false);
    }
  };

  const handleConfirmRollback = async () => {
    if (!rollbackTarget) return;
    setRollingBack(true);
    setError(null);
    setNotice(null);
    try {
      const created = await api.rollbackRelease(rollbackTarget.version, {
        notes: rollbackNotes.trim() || undefined,
      });
      setRollbackTarget(null);
      setRollbackNotes('');
      setActiveVersion(created.version);
      void refreshActiveVersion();
      setNotice(`Đã rollback về v${rollbackTarget.version} (bản mới v${created.version}).`);
      await fetchReleases();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Rollback thất bại.'));
    } finally {
      setRollingBack(false);
    }
  };

  return (
    <div className="mx-auto max-w-7xl space-y-4">
      <div className="flex items-center gap-2.5">
        <h1 className="text-2xl font-bold tracking-tight text-ink">Phát hành</h1>
        {releases.length > 0 && (
          <span className="rounded-full bg-brand-soft px-2.5 py-0.5 text-xs font-semibold text-brand-ink">
            {releases.length} phiên bản
          </span>
        )}
      </div>

      {notice && (
        <StatusBanner
          variant="success"
          message={notice}
          onDismiss={() => setNotice(null)}
        />
      )}

      {error && <StatusBanner variant="error" message={error} />}

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
        <ValidationCard
          report={validationReport}
          validating={validating}
          onValidate={() => void handleValidate()}
        />
        <PublishReleaseCard publishing={publishing} onPublish={handlePublish} />
      </div>

      <ReleaseHistoryTable
        releases={releases}
        loading={loadingReleases}
        onRequestRollback={(rel) => {
          setRollbackTarget(rel);
          setRollbackNotes(`Rollback về dữ liệu v${rel.version}`);
        }}
      />

      <ConfirmDialog
        open={rollbackTarget !== null}
        title={rollbackTarget ? `Rollback về dữ liệu v${rollbackTarget.version}?` : ''}
        description={
          rollbackTarget
            ? `Phát hành bản mới từ dữ liệu v${rollbackTarget.version}.`
            : undefined
        }
        confirmLabel="Xác nhận Rollback"
        variant="amber"
        busy={rollingBack}
        onConfirm={() => void handleConfirmRollback()}
        onClose={() => setRollbackTarget(null)}
      >
        <FormField htmlFor="rollback-notes" label="Ghi chú">
          <input
            id="rollback-notes"
            type="text"
            value={rollbackNotes}
            onChange={(e) => setRollbackNotes(e.target.value)}
            className={FIELD_INPUT_CLASS}
          />
        </FormField>
      </ConfirmDialog>
    </div>
  );
}
