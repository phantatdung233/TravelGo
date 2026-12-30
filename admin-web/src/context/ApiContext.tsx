import { createContext, useContext, type ReactNode } from 'react';
import { defaultApiClient, type AdminApiClient } from '../api/client';

const ApiContext = createContext<AdminApiClient>(defaultApiClient);

export interface ApiProviderProps {
  client?: AdminApiClient;
  children: ReactNode;
}

export function ApiProvider({ client = defaultApiClient, children }: ApiProviderProps) {
  return <ApiContext.Provider value={client}>{children}</ApiContext.Provider>;
}

export function useApiClient(): AdminApiClient {
  return useContext(ApiContext);
}
