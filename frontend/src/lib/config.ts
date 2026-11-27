import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { PublicConfig } from '../api/types';

let cached: Promise<PublicConfig> | null = null;

export function loadPublicConfig(): Promise<PublicConfig> {
  cached ??= api<PublicConfig>('/api/public/config').catch((e) => {
    cached = null;
    throw e;
  });
  return cached;
}

export function usePublicConfig(): PublicConfig | undefined {
  const [config, setConfig] = useState<PublicConfig>();
  useEffect(() => {
    let active = true;
    loadPublicConfig().then((c) => active && setConfig(c)).catch(() => undefined);
    return () => { active = false; };
  }, []);
  return config;
}
