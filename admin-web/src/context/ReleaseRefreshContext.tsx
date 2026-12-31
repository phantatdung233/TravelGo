import { createContext, useContext } from 'react';

interface ReleaseRefreshContextValue {
  setActiveVersion: (version: string | null) => void;
  refreshActiveVersion: () => Promise<void>;
}

const DEFAULT_VALUE: ReleaseRefreshContextValue = {
  setActiveVersion: () => {},
  refreshActiveVersion: async () => {},
};

export const ReleaseRefreshContext =
  createContext<ReleaseRefreshContextValue>(DEFAULT_VALUE);

export function useReleaseRefresh(): ReleaseRefreshContextValue {
  return useContext(ReleaseRefreshContext);
}
