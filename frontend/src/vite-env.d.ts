/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Public address of the storage bucket (same value as the services' public base URL); guild icons are under it. */
  readonly VITE_STORAGE_PUBLIC_URL?: string;
}
