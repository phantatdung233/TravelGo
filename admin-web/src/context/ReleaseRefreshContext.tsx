import { createContext, useContext } from 'react';

export interface ReleaseRefreshContextValue {
  activeVersion: string | null;
  setActiveVersion: (version: string | null) => void;
  refreshActiveVersion: () => Promise<void>;
}

const DEFAULT_VALUE: ReleaseRefreshContextValue = {
  activeVersion: null,
  setActiveVersion: () => {},
  refreshActiveVersion: async () => {},
};

export const ReleaseRefreshContext =
  createContext<ReleaseRefreshContextValue>(DEFAULT_VALUE);

export function useReleaseRefresh(): ReleaseRefreshContextValue {
  return useContext(ReleaseRefreshContext);
}
