import type { ReactNode } from 'react';

export const FIELD_INPUT_CLASS =
  'w-full rounded-xl border border-outline bg-white px-3 py-2 text-sm text-ink outline-none transition focus:border-brand focus:ring-2 focus:ring-brand/20';

export const FIELD_INPUT_COMPACT_CLASS =
  'w-full rounded-xl border border-outline bg-white px-3 py-1.5 text-sm text-ink outline-none transition focus:border-brand focus:ring-2 focus:ring-brand/20';

interface FormFieldProps {
  htmlFor: string;
  label: string;
  labelClassName?: string;
  className?: string;
  children: ReactNode;
}

export function FormField({
  htmlFor,
  label,
  labelClassName = 'mb-1 block text-xs font-medium text-ink-muted',
  className,
  children,
}: FormFieldProps) {
  return (
    <div className={className}>
      <label htmlFor={htmlFor} className={labelClassName}>
        {label}
      </label>
      {children}
    </div>
  );
}
