import type { ReactNode } from 'react';

interface CardProps {
  as?: 'div' | 'section';
  className?: string;
  children: ReactNode;
}

export function Card({ as = 'div', className = '', children }: CardProps) {
  const Component = as;
  return (
    <Component
      className={`rounded-2xl border border-outline/70 bg-white ${className}`.trim()}
    >
      {children}
    </Component>
  );
}
