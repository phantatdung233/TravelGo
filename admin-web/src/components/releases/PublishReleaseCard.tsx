import { useState, type FormEvent } from 'react';
import { PackageCheck } from 'lucide-react';
import type { PublishReleaseInputDto, SemVerBump } from '../../api/types';
import { Card } from '../ui/Card';
import { FormField } from '../ui/FormField';

const BUMP_OPTIONS: Array<{ value: SemVerBump; label: string; hint: string }> = [
  { value: 'patch', label: 'Patch (x.y.Z)', hint: 'Sửa nhỏ' },
  { value: 'minor', label: 'Minor (x.Y.0)', hint: 'Thêm tuyến / đổi lộ trình' },
  { value: 'major', label: 'Major (X.0.0)', hint: 'Thay đổi lớn' },
];

interface PublishReleaseCardProps {
  publishing: boolean;
  onPublish: (input: PublishReleaseInputDto) => Promise<boolean>;
}

export function PublishReleaseCard({
  publishing,
  onPublish,
}: PublishReleaseCardProps) {
  const [bump, setBump] = useState<SemVerBump>('patch');
  const [notes, setNotes] = useState('');

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    const ok = await onPublish({
      bump,
      notes: notes.trim() || undefined,
    });
    if (ok) {
      setNotes('');
    }
  };

  return (
    <Card as="section" className="p-5 lg:col-span-5">
      <div className="mb-4 flex items-center gap-2.5">
        <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-brand text-white">
          <PackageCheck className="h-5 w-5" />
        </div>
        <h2 className="text-base font-semibold text-ink">Phát hành mới</h2>
      </div>

      <form onSubmit={handleSubmit} className="space-y-4">
        <fieldset className="space-y-2">
          <legend className="text-xs font-semibold text-ink-muted">Phiên bản</legend>
          {BUMP_OPTIONS.map((option) => (
            <label
              key={option.value}
              className={`flex cursor-pointer items-center justify-between gap-2.5 rounded-2xl border px-3.5 py-2.5 transition-colors ${
                bump === option.value
                  ? 'border-brand bg-surface-low'
                  : 'border-surface-high hover:bg-surface'
              }`}
            >
              <div className="flex items-center gap-2.5">
                <input
                  type="radio"
                  name="semver-bump"
                  value={option.value}
                  checked={bump === option.value}
                  onChange={() => setBump(option.value)}
                  className="accent-brand"
                />
                <span className="text-sm font-semibold text-ink">{option.label}</span>
              </div>
              <span className="text-xs text-ink-muted/80">{option.hint}</span>
            </label>
          ))}
        </fieldset>

        <FormField
          htmlFor="release-notes"
          label="Ghi chú phát hành"
          labelClassName="mb-1 block text-xs font-semibold text-ink-muted"
        >
          <textarea
            id="release-notes"
            rows={2}
            value={notes}
            onChange={(e) => setNotes(e.target.value)}
            placeholder="Ghi chú thay đổi..."
            className="w-full rounded-2xl border border-outline px-3 py-2 text-sm text-ink outline-none focus:border-brand focus:ring-2 focus:ring-brand/20"
          />
        </FormField>

        <button
          type="submit"
          disabled={publishing}
          className="inline-flex w-full items-center justify-center gap-2 rounded-full bg-brand px-4 py-2.5 text-sm font-semibold text-white hover:bg-brand-hover disabled:opacity-60"
        >
          <PackageCheck className="h-4 w-4" />
          <span>{publishing ? 'Đang phát hành...' : 'Phát hành phiên bản mới'}</span>
        </button>
      </form>
    </Card>
  );
}
