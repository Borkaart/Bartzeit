import { ApiError } from "./errors";

/**
 * Empty base URL = same origin. In development Vite proxies /api to the backend, so the
 * session cookie is first-party. Set VITE_API_BASE_URL only to call another origin directly.
 */
const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? "").replace(/\/+$/, "");
const REQUEST_TIMEOUT_MS = 15_000;
const SAFE_METHODS = new Set(["GET", "HEAD", "OPTIONS"]);

let csrfToken: string | null = null;
let csrfRequest: Promise<string> | null = null;

type QueryValue = string | number | boolean | null | undefined;

export interface RequestOptions {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  body?: unknown;
  query?: Record<string, QueryValue>;
  signal?: AbortSignal;
}

/** Forget the cached CSRF token (e.g. after logout invalidates the session). */
export function resetCsrfToken() {
  csrfToken = null;
  csrfRequest = null;
}

async function getCsrfToken(): Promise<string> {
  if (csrfToken) return csrfToken;
  csrfRequest ??= send<{ token: string }>("/api/auth/csrf", { method: "GET" })
    .then((response) => {
      csrfToken = response.token;
      return response.token;
    })
    .finally(() => {
      csrfRequest = null;
    });
  return csrfRequest;
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? "GET";
  if (SAFE_METHODS.has(method)) {
    return send<T>(path, options);
  }
  try {
    return await send<T>(path, options, await getCsrfToken());
  } catch (error) {
    // A 403 on a write usually means the CSRF token belongs to an expired session: refresh once.
    if (error instanceof ApiError && error.status === 403 && error.code !== "FORBIDDEN") {
      resetCsrfToken();
      return send<T>(path, options, await getCsrfToken());
    }
    throw error;
  }
}

async function send<T>(path: string, options: RequestOptions, csrf?: string): Promise<T> {
  const controller = new AbortController();
  const timeout = window.setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
  const abortFromCaller = () => controller.abort();
  options.signal?.addEventListener("abort", abortFromCaller);

  try {
    const headers = new Headers({ Accept: "application/json" });
    if (options.body !== undefined) headers.set("Content-Type", "application/json");
    if (csrf) headers.set("X-CSRF-TOKEN", csrf);

    const response = await fetch(`${API_BASE_URL}${path}${toQueryString(options.query)}`, {
      method: options.method ?? "GET",
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      credentials: "include",
      signal: controller.signal,
    });

    if (!response.ok) {
      throw await ApiError.fromResponse(response);
    }
    if (response.status === 204) {
      return undefined as T;
    }
    const contentType = response.headers.get("content-type") ?? "";
    if (!contentType.includes("application/json")) {
      throw new ApiError("A API retornou uma resposta em formato inesperado.", response.status);
    }
    try {
      return (await response.json()) as T;
    } catch {
      throw new ApiError("A API retornou um JSON inválido.", response.status);
    }
  } finally {
    window.clearTimeout(timeout);
    options.signal?.removeEventListener("abort", abortFromCaller);
  }
}

function toQueryString(query?: Record<string, QueryValue>): string {
  if (!query) return "";
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== null && value !== "") params.set(key, String(value));
  }
  const text = params.toString();
  return text ? `?${text}` : "";
}
