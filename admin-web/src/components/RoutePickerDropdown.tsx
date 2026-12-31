import { useEffect, useMemo, useRef, useState } from 'react';
import { Check, ChevronDown, Search } from 'lucide-react';
import type { AdminRouteDto } from '../api/types';

function normalizeText(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'd')
    .toLowerCase()
    .trim();
}

export interface RoutePickerDropdownProps {
  routes: AdminRouteDto[];
  selectedRouteId: number | null;
  disabled?: boolean;
  onSelect: (routeId: number) => void;
}

export function RoutePickerDropdown({
  routes,
  selectedRouteId,
  disabled = false,
  onSelect,
}: RoutePickerDropdownProps) {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState('');
  const containerRef = useRef<HTMLDivElement | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);

  const selectedRoute = useMemo(
    () => routes.find((r) => r.id === selectedRouteId) ?? null,
    [routes, selectedRouteId],
  );

  const filtered = useMemo(() => {
    const key = normalizeText(query);
    if (!key) return routes;
    return routes.filter((route) => {
      const no = normalizeText(route.routeNo);
      const name = normalizeText(route.name);
      return no.includes(key) || name.includes(key);
    });
  }, [routes, query]);

  useEffect(() => {
    if (!open) return;
    inputRef.current?.focus();
    const handleOutside = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false);
    };
    document.addEventListener('mousedown', handleOutside);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [open]);

  return (
    <div ref={containerRef} className="relative min-w-0 flex-1 sm:max-w-md">
      <button
        type="button"
        aria-label="Chọn Tuyến"
        aria-expanded={open}
        aria-haspopup="listbox"
        disabled={disabled || routes.length === 0}
        onClick={() => setOpen((prev) => !prev)}
        className="flex w-full items-center justify-between gap-2 rounded-full border border-[#BCCABC] bg-white px-3 py-1.5 text-left text-sm transition hover:border-[#0CA656] focus:border-[#0CA656] focus:outline-none focus:ring-2 focus:ring-[#0CA656]/20 disabled:opacity-50"
      >
        <div className="flex min-w-0 items-center gap-2">
          {selectedRoute ? (
            <>
              <span className="inline-flex shrink-0 items-center justify-center rounded-full bg-[#0CA656] px-2.5 py-0.5 text-xs font-bold text-white">
                {selectedRoute.routeNo}
              </span>
              <span className="truncate font-semibold text-[#161D17]">
                {selectedRoute.name}
              </span>
            </>
          ) : (
            <span className="px-1 text-[#3D4A3F]">Chọn tuyến...</span>
          )}
        </div>
        <ChevronDown
          className={`h-4 w-4 shrink-0 text-[#3D4A3F] transition-transform ${
            open ? 'rotate-180' : ''
          }`}
        />
      </button>

      {open && (
        <div
          role="listbox"
          className="absolute left-0 right-0 top-full z-[600] mt-1.5 overflow-hidden rounded-2xl border border-[#BCCABC] bg-white shadow-lg"
        >
          <div className="border-b border-[#E3EAE0] p-2">
            <div className="relative">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-[#6D7B6E]" />
              <input
                ref={inputRef}
                type="search"
                aria-label="Tìm nhanh tuyến"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Tìm số hoặc tên tuyến..."
                className="w-full rounded-full border border-[#BCCABC] bg-[#EEF6EB]/55 py-1.5 pl-8 pr-3 text-xs text-[#161D17] outline-none focus:border-[#0CA656] focus:bg-white"
              />
            </div>
          </div>

          <div className="max-h-72 divide-y divide-[#E3EAE0]/60 overflow-y-auto">
            {filtered.length === 0 ? (
              <div className="px-4 py-5 text-center text-xs text-[#3D4A3F]">
                Không tìm thấy tuyến.
              </div>
            ) : (
              filtered.map((route) => {
                const isSelected = route.id === selectedRouteId;
                return (
                  <button
                    key={route.id}
                    type="button"
                    role="option"
                    aria-selected={isSelected}
                    onClick={() => {
                      onSelect(route.id);
                      setOpen(false);
                      setQuery('');
                    }}
                    className={`flex w-full items-center justify-between gap-2 px-3 py-2 text-left text-xs transition-colors ${
                      isSelected
                        ? 'bg-[#BBEFC4]/45 text-[#1A4627]'
                        : 'text-[#161D17] hover:bg-[#F4FCF1]'
                    }`}
                  >
                    <div className="flex min-w-0 items-center gap-2">
                      <span className="inline-flex min-w-10 shrink-0 items-center justify-center rounded-full bg-[#0CA656] px-2 py-0.5 text-[11px] font-bold text-white">
                        {route.routeNo}
                      </span>
                      <span className="truncate font-medium">{route.name}</span>
                    </div>
                    {isSelected && <Check className="h-3.5 w-3.5 shrink-0 text-[#0CA656]" />}
                  </button>
                );
              })
            )}
          </div>
        </div>
      )}
    </div>
  );
}
