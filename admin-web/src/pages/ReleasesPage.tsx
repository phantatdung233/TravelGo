import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  History,
  PackageCheck,
  RotateCcw,
  ShieldCheck,
} from 'lucide-react';
import { isApiError } from '../api/client';
import type {
  AdminReleaseDto,
  SemVerBump,
  ValidationReportDto,
} from '../api/types';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { useApiClient } from '../context/ApiContext';
import { useReleaseRefresh } from '../context/ReleaseRefreshContext';
import { formatBytes, formatDateTime, shortSha256 } from '../utils/formatters';

const BUMP_OPTIONS: Array<{ value: SemVerBump; label: string; hint: string }> = [
  { value: 'patch', label: 'Patch (x.y.Z)', hint: 'Sửa nhỏ' },
  { value: 'minor', label: 'Minor (x.Y.0)', hint: 'Thêm tuyến / đổi lộ trình' },
  { value: 'major', label: 'Major (X.0.0)', hint: 'Thay đổi lớn' },
];

export function ReleasesPage() {
  const api = useApiClient();
  const { setActiveVersion, refreshActiveVersion } = useReleaseRefresh();

  const [releases, setReleases] = useState<AdminReleaseDto[]>([]);
  const [loadingReleases, setLoadingReleases] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [validating, setValidating] = useState(false);
  const [validationReport, setValidationReport] = useState<ValidationReportDto | null>(null);

  const [bump, setBump] = useState<SemVerBump>('patch');
  const [notes, setNotes] = useState('');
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
      setError(isApiError(err) ? err.message : 'Không tải được lịch sử phát hành.');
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
      setError(isApiError(err) ? err.message : 'Kiểm định thất bại.');
    } finally {
      setValidating(false);
    }
  };

  const handlePublish = async (event: FormEvent) => {
    event.preventDefault();
    setPublishing(true);
    setError(null);
    setNotice(null);
    try {
      const created = await api.publishRelease({
        bump,
        notes: notes.trim() || undefined,
      });
      setNotes('');
      setActiveVersion(created.version);
      void refreshActiveVersion();
      setNotice(`Đã phát hành v${created.version}.`);
      await fetchReleases();
    } catch (err) {
      if (isApiError(err) && err.status === 422 && err.report) {
        setValidationReport(err.report);
        setError('Phát hành bị chặn do dữ liệu chưa vượt qua kiểm định.');
      } else {
        setError(isApiError(err) ? err.message : 'Phát hành thất bại.');
      }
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
      setError(isApiError(err) ? err.message : 'Rollback thất bại.');
    } finally {
      setRollingBack(false);
    }
  };

  return (
    <div className="mx-auto max-w-7xl space-y-4">
      <div className="flex items-center gap-2.5">
        <h1 className="text-2xl font-bold tracking-tight text-[#161D17]">Phát hành</h1>
        {releases.length > 0 && (
          <span className="rounded-full bg-[#BBEFC4] px-2.5 py-0.5 text-xs font-semibold text-[#1A4627]">
            {releases.length} phiên bản
          </span>
        )}
      </div>

      {notice && (
        <div
          role="status"
          className="flex items-center justify-between rounded-2xl border border-[#0CA656]/25 bg-[#BBEFC4]/45 px-4 py-2.5 text-sm text-[#1A4627]"
        >
          <span>{notice}</span>
          <button
            type="button"
            onClick={() => setNotice(null)}
            className="text-xs font-semibold underline"
          >
            Ẩn
          </button>
        </div>
      )}

      {error && (
        <div
          role="alert"
          className="flex items-start gap-2 rounded-2xl border border-red-200 bg-red-50 px-4 py-2.5 text-sm text-[#BA1A1A]"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
        {/* Validation Card */}
        <section className="space-y-4 rounded-2xl border border-[#BCCABC]/70 bg-white p-5 lg:col-span-7">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2.5">
              <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-[#BBEFC4] text-[#1A4627]">
                <ShieldCheck className="h-5 w-5" />
              </div>
              <h2 className="text-base font-semibold text-[#161D17]">Kiểm định dữ liệu</h2>
            </div>

            <button
              type="button"
              onClick={() => void handleValidate()}
              disabled={validating}
              className="inline-flex items-center gap-2 rounded-full border border-[#0CA656] bg-white px-4 py-2 text-sm font-semibold text-[#0CA656] hover:bg-[#EEF6EB] disabled:opacity-50"
            >
              <ShieldCheck className="h-4 w-4" />
              <span>{validating ? 'Đang kiểm...' : 'Kiểm định dữ liệu'}</span>
            </button>
          </div>

          {validationReport && (
            <div className="space-y-3.5">
              {/* Counts Summary */}
              <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
                <div className="rounded-2xl bg-[#EEF6EB] p-3">
                  <div className="text-xs text-[#3D4A3F]">Tuyến</div>
                  <div className="mt-0.5 text-xl font-bold text-[#161D17]">
                    {validationReport.counts.routes}
                  </div>
                </div>
                <div className="rounded-2xl bg-[#EEF6EB] p-3">
                  <div className="text-xs text-[#3D4A3F]">Chiều</div>
                  <div className="mt-0.5 text-xl font-bold text-[#161D17]">
                    {validationReport.counts.directions}
                  </div>
                </div>
                <div className="rounded-2xl bg-[#EEF6EB] p-3">
                  <div className="text-xs text-[#3D4A3F]">Trạm</div>
                  <div className="mt-0.5 text-xl font-bold text-[#161D17]">
                    {validationReport.counts.stops}
                  </div>
                </div>
                <div className="rounded-2xl bg-[#EEF6EB] p-3">
                  <div className="text-xs text-[#3D4A3F]">Lượt trạm</div>
                  <div className="mt-0.5 text-xl font-bold text-[#161D17]">
                    {validationReport.counts.stopVisits}
                  </div>
                </div>
              </div>

              {validationReport.valid ? (
                <div className="flex items-center gap-2 rounded-2xl border border-[#0CA656]/25 bg-[#BBEFC4]/45 px-4 py-3 text-sm font-medium text-[#1A4627]">
                  <CheckCircle2 className="h-5 w-5 shrink-0 text-[#0CA656]" />
                  <span>Dữ liệu hợp lệ — Sẵn sàng phát hành phiên bản mới.</span>
                </div>
              ) : (
                <div className="space-y-2 rounded-2xl border border-red-200 bg-red-50/70 p-3.5">
                  <div className="flex items-center gap-2 text-sm font-semibold text-[#BA1A1A]">
                    <AlertCircle className="h-4 w-4 shrink-0" />
                    <span>{validationReport.errors.length} lỗi</span>
                  </div>
                  <ul className="max-h-60 space-y-2 overflow-y-auto">
                    {validationReport.errors.map((issue, idx) => (
                      <li
                        key={`${issue.code}-${idx}`}
                        className="rounded-xl border border-red-200 bg-white p-2.5 text-xs"
                      >
                        <div className="flex flex-wrap items-center gap-1.5 font-semibold text-[#161D17]">
                          <span className="rounded-full bg-red-100 px-2 py-0.5 font-mono text-[11px] text-[#BA1A1A]">
                            {issue.code}
                          </span>
                          {issue.routeNo && (
                            <span className="rounded-full bg-[#EEF6EB] px-2 py-0.5">
                              Tuyến {issue.routeNo}
                            </span>
                          )}
                          {issue.directionId && (
                            <span className="rounded-full bg-[#EEF6EB] px-2 py-0.5 font-mono">
                              {issue.directionId}
                            </span>
                          )}
                          {issue.stationOrder !== undefined && (
                            <span className="rounded-full bg-[#EEF6EB] px-2 py-0.5">
                              Lượt trạm #{issue.stationOrder}
                            </span>
                          )}
                          {issue.routeId !== undefined && (() => {
                            const dirMatch = issue.directionId?.match(/:(\d+)$/);
                            const dirParam = dirMatch ? `&direction=${dirMatch[1]}` : '';
                            return (
                              <Link
                                to={`/directions?routeId=${issue.routeId}${dirParam}`}
                                className="ml-auto font-semibold text-[#0CA656] hover:underline"
                              >
                                Mở lộ trình
                              </Link>
                            );
                          })()}
                        </div>
                        <p className="mt-1 text-[#3D4A3F]">{issue.message}</p>
                      </li>
                    ))}
                  </ul>
                </div>
              )}

              {validationReport.warnings.length > 0 && (
                <div className="space-y-1.5 rounded-2xl border border-amber-200 bg-amber-50 p-3.5">
                  <div className="flex items-center gap-2 text-sm font-semibold text-amber-900">
                    <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" />
                    <span>Cảnh báo ({validationReport.warnings.length})</span>
                  </div>
                  <ul className="space-y-1 text-xs text-amber-900">
                    {validationReport.warnings.map((w, idx) => (
                      <li key={`${w.code}-${idx}`}>
                        <span className="font-mono font-semibold">{w.code}</span>: {w.message}
                      </li>
                    ))}
                  </ul>
                </div>
              )}
            </div>
          )}
        </section>

        {/* Publish Form Card */}
        <section className="rounded-2xl border border-[#BCCABC]/70 bg-white p-5 lg:col-span-5">
          <div className="mb-4 flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-[#0CA656] text-white">
              <PackageCheck className="h-5 w-5" />
            </div>
            <h2 className="text-base font-semibold text-[#161D17]">Phát hành mới</h2>
          </div>

          <form onSubmit={handlePublish} className="space-y-4">
            <fieldset className="space-y-2">
              <legend className="text-xs font-semibold text-[#3D4A3F]">Phiên bản</legend>
              {BUMP_OPTIONS.map((option) => (
                <label
                  key={option.value}
                  className={`flex cursor-pointer items-center justify-between gap-2.5 rounded-2xl border px-3.5 py-2.5 transition-colors ${
                    bump === option.value
                      ? 'border-[#0CA656] bg-[#EEF6EB]'
                      : 'border-[#E3EAE0] hover:bg-[#F4FCF1]'
                  }`}
                >
                  <div className="flex items-center gap-2.5">
                    <input
                      type="radio"
                      name="semver-bump"
                      value={option.value}
                      checked={bump === option.value}
                      onChange={() => setBump(option.value)}
                      className="accent-[#0CA656]"
                    />
                    <span className="text-sm font-semibold text-[#161D17]">{option.label}</span>
                  </div>
                  <span className="text-xs text-[#3D4A3F]/80">{option.hint}</span>
                </label>
              ))}
            </fieldset>

            <div>
              <label
                htmlFor="release-notes"
                className="mb-1 block text-xs font-semibold text-[#3D4A3F]"
              >
                Ghi chú phát hành
              </label>
              <textarea
                id="release-notes"
                rows={2}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder="Ghi chú thay đổi..."
                className="w-full rounded-2xl border border-[#BCCABC] px-3 py-2 text-sm text-[#161D17] outline-none focus:border-[#0CA656] focus:ring-2 focus:ring-[#0CA656]/20"
              />
            </div>

            <button
              type="submit"
              disabled={publishing}
              className="inline-flex w-full items-center justify-center gap-2 rounded-full bg-[#0CA656] px-4 py-2.5 text-sm font-semibold text-white hover:bg-[#0A8F49] disabled:opacity-60"
            >
              <PackageCheck className="h-4 w-4" />
              <span>{publishing ? 'Đang phát hành...' : 'Phát hành phiên bản mới'}</span>
            </button>
          </form>
        </section>
      </div>

      {/* Release History Table */}
      <section className="overflow-hidden rounded-2xl border border-[#BCCABC]/70 bg-white">
        <div className="flex items-center gap-2 border-b border-[#E3EAE0] px-5 py-3.5">
          <History className="h-4 w-4 text-[#0CA656]" />
          <h2 className="text-base font-semibold text-[#161D17]">Lịch sử phát hành</h2>
        </div>

        <div className="overflow-x-auto">
          <table className="min-w-full divide-y divide-[#E3EAE0] text-left text-sm">
            <thead className="bg-[#EEF6EB]/75 text-xs font-semibold uppercase tracking-wide text-[#3D4A3F]">
              <tr>
                <th className="px-4 py-3">Phiên bản</th>
                <th className="px-4 py-3">Thời điểm</th>
                <th className="px-4 py-3">Dữ liệu</th>
                <th className="px-4 py-3">Gói</th>
                <th className="px-4 py-3">Ghi chú</th>
                <th className="px-4 py-3 text-right">Thao tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#E3EAE0]/70">
              {loadingReleases ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-[#3D4A3F]">
                    Đang tải...
                  </td>
                </tr>
              ) : releases.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-[#3D4A3F]">
                    Chưa có phiên bản nào.
                  </td>
                </tr>
              ) : (
                releases.map((rel) => (
                  <tr key={rel.version} className="hover:bg-[#F4FCF1]">
                    <td className="px-4 py-3 align-top whitespace-nowrap">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span className="font-mono text-sm font-bold text-[#161D17]">
                          v{rel.version}
                        </span>
                        {rel.isActive && (
                          <span className="rounded-full bg-[#BBEFC4] px-2 py-0.5 text-[11px] font-semibold text-[#1A4627]">
                            Đang dùng
                          </span>
                        )}
                      </div>
                      {rel.rollbackFromVersion && (
                        <div className="mt-1 inline-flex items-center gap-1 rounded-full bg-amber-50 px-2 py-0.5 text-[11px] font-medium text-amber-800">
                          <RotateCcw className="h-3 w-3" />
                          <span>Rollback từ v{rel.rollbackFromVersion}</span>
                        </div>
                      )}
                    </td>

                    <td className="px-4 py-3 align-top whitespace-nowrap text-xs text-[#3D4A3F]">
                      {formatDateTime(rel.releasedAt)}
                    </td>

                    <td className="px-4 py-3 align-top text-xs text-[#161D17]">
                      <div>
                        {rel.counts.routes} tuyến · {rel.counts.stops} trạm
                      </div>
                    </td>

                    <td className="px-4 py-3 align-top text-xs">
                      <div className="font-medium text-[#161D17]">
                        {formatBytes(rel.sizeBytes)}
                      </div>
                      <div className="font-mono text-[11px] text-[#3D4A3F]/80" title={rel.sha256}>
                        {shortSha256(rel.sha256)}
                      </div>
                    </td>

                    <td className="px-4 py-3 align-top text-xs text-[#3D4A3F]">
                      {rel.notes || <span className="text-[#6D7B6E]">—</span>}
                    </td>

                    <td className="px-4 py-3 align-top text-right whitespace-nowrap">
                      {!rel.isActive ? (
                        <button
                          type="button"
                          onClick={() => {
                            setRollbackTarget(rel);
                            setRollbackNotes(`Rollback về dữ liệu v${rel.version}`);
                          }}
                          className="inline-flex items-center gap-1.5 rounded-full border border-amber-300 bg-amber-50 px-3 py-1.5 text-xs font-semibold text-amber-900 hover:bg-amber-100"
                        >
                          <RotateCcw className="h-3.5 w-3.5" />
                          <span>Rollback</span>
                        </button>
                      ) : (
                        <span className="text-xs text-[#6D7B6E]">Hiện tại</span>
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>

      {/* Rollback Confirmation Dialog */}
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
        <div>
          <label
            htmlFor="rollback-notes"
            className="mb-1 block text-xs font-medium text-[#3D4A3F]"
          >
            Ghi chú
          </label>
          <input
            id="rollback-notes"
            type="text"
            value={rollbackNotes}
            onChange={(e) => setRollbackNotes(e.target.value)}
            className="w-full rounded-xl border border-[#BCCABC] px-3 py-2 text-sm text-[#161D17] outline-none focus:border-[#0CA656]"
          />
        </div>
      </ConfirmDialog>
    </div>
  );
}
