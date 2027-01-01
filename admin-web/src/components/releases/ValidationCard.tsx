import { Link } from 'react-router-dom';
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  ShieldCheck,
} from 'lucide-react';
import type { ValidationReportDto } from '../../api/types';
import { Card } from '../ui/Card';

interface ValidationCardProps {
  report: ValidationReportDto | null;
  validating: boolean;
  onValidate: () => void;
}

function buildDirectionLink(routeId: number, directionId?: string): string {
  const dirMatch = directionId?.match(/:(\d+)$/);
  const dirParam = dirMatch ? `&direction=${dirMatch[1]}` : '';
  return `/directions?routeId=${routeId}${dirParam}`;
}

export function ValidationCard({
  report,
  validating,
  onValidate,
}: ValidationCardProps) {
  const countItems = report
    ? [
        { label: 'Tuyến', value: report.counts.routes },
        { label: 'Chiều', value: report.counts.directions },
        { label: 'Trạm', value: report.counts.stops },
        { label: 'Lượt trạm', value: report.counts.stopVisits },
      ]
    : [];

  return (
    <Card as="section" className="space-y-4 p-5 lg:col-span-7">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-brand-soft text-brand-ink">
            <ShieldCheck className="h-5 w-5" />
          </div>
          <h2 className="text-base font-semibold text-ink">Kiểm định dữ liệu</h2>
        </div>

        <button
          type="button"
          onClick={onValidate}
          disabled={validating}
          className="inline-flex items-center gap-2 rounded-full border border-brand bg-white px-4 py-2 text-sm font-semibold text-brand hover:bg-surface-low disabled:opacity-50"
        >
          <ShieldCheck className="h-4 w-4" />
          <span>{validating ? 'Đang kiểm...' : 'Kiểm định dữ liệu'}</span>
        </button>
      </div>

      {report && (
        <div className="space-y-3.5">
          <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
            {countItems.map((item) => (
              <div key={item.label} className="rounded-2xl bg-surface-low p-3">
                <div className="text-xs text-ink-muted">{item.label}</div>
                <div className="mt-0.5 text-xl font-bold text-ink">{item.value}</div>
              </div>
            ))}
          </div>

          {report.valid ? (
            <div className="flex items-center gap-2 rounded-2xl border border-brand/25 bg-brand-soft/45 px-4 py-3 text-sm font-medium text-brand-ink">
              <CheckCircle2 className="h-5 w-5 shrink-0 text-brand" />
              <span>Dữ liệu hợp lệ — Sẵn sàng phát hành phiên bản mới.</span>
            </div>
          ) : (
            <div className="space-y-2 rounded-2xl border border-red-200 bg-red-50/70 p-3.5">
              <div className="flex items-center gap-2 text-sm font-semibold text-danger">
                <AlertCircle className="h-4 w-4 shrink-0" />
                <span>{report.errors.length} lỗi</span>
              </div>
              <ul className="max-h-60 space-y-2 overflow-y-auto">
                {report.errors.map((issue, idx) => (
                  <li
                    key={`${issue.code}-${idx}`}
                    className="rounded-xl border border-red-200 bg-white p-2.5 text-xs"
                  >
                    <div className="flex flex-wrap items-center gap-1.5 font-semibold text-ink">
                      <span className="rounded-full bg-red-100 px-2 py-0.5 font-mono text-[11px] text-danger">
                        {issue.code}
                      </span>
                      {issue.routeNo && (
                        <span className="rounded-full bg-surface-low px-2 py-0.5">
                          Tuyến {issue.routeNo}
                        </span>
                      )}
                      {issue.directionId && (
                        <span className="rounded-full bg-surface-low px-2 py-0.5 font-mono">
                          {issue.directionId}
                        </span>
                      )}
                      {issue.stationOrder !== undefined && (
                        <span className="rounded-full bg-surface-low px-2 py-0.5">
                          Lượt trạm #{issue.stationOrder}
                        </span>
                      )}
                      {issue.routeId !== undefined && (
                        <Link
                          to={buildDirectionLink(issue.routeId, issue.directionId)}
                          className="ml-auto font-semibold text-brand hover:underline"
                        >
                          Mở lộ trình
                        </Link>
                      )}
                    </div>
                    <p className="mt-1 text-ink-muted">{issue.message}</p>
                  </li>
                ))}
              </ul>
            </div>
          )}

          {report.warnings.length > 0 && (
            <div className="space-y-1.5 rounded-2xl border border-amber-200 bg-amber-50 p-3.5">
              <div className="flex items-center gap-2 text-sm font-semibold text-amber-900">
                <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" />
                <span>Cảnh báo ({report.warnings.length})</span>
              </div>
              <ul className="space-y-1 text-xs text-amber-900">
                {report.warnings.map((w, idx) => (
                  <li key={`${w.code}-${idx}`}>
                    <span className="font-mono font-semibold">{w.code}</span>: {w.message}
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      )}
    </Card>
  );
}
