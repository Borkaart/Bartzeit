import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { apiRequest, resetCsrfToken } from "./client";
import { ApiError, getFriendlyErrorMessage, isApiStatus } from "./errors";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
}

describe("API error handling", () => {
  beforeEach(() => resetCsrfToken());
  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it.each([400, 404, 409, 422])("preserves HTTP %i, the backend message and its code", async (status) => {
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(json({ status, code: "SOME_CODE", message: `Failure ${status}` }, status)));

    await expect(apiRequest("/test")).rejects.toMatchObject({ status, code: "SOME_CODE", message: `Failure ${status}` });
  });

  it("uses a readable error for non-JSON responses", async () => {
    const error = await ApiError.fromResponse(new Response("not json", { status: 503 }));
    expect(error.status).toBe(503);
    expect(error.message).toContain("503");
  });

  it("explains an unavailable API without exposing request data", () => {
    expect(getFriendlyErrorMessage(new TypeError("fetch failed"))).toContain("backend");
  });

  it.each([
    [400, "Confira os dados"],
    [401, "entrar"],
    [403, "permissão"],
    [404, "Não encontramos"],
    [409, "conflito"],
    [500, "servidor"],
  ])("maps HTTP %i to an actionable message", (status, expected) => {
    expect(getFriendlyErrorMessage(new ApiError("backend message", status))).toContain(expected);
  });

  it("prefers the business-rule code over the HTTP status", () => {
    expect(getFriendlyErrorMessage(new ApiError("x", 409, "SLOT_UNAVAILABLE"))).toContain("horário acabou de ser ocupado");
    expect(getFriendlyErrorMessage(new ApiError("x", 422, "BOOKING_LIMIT_REACHED"))).toContain("3 agendamentos");
    expect(getFriendlyErrorMessage(new ApiError("x", 422, "UNKNOWN_CODE"))).toContain("regra da barbearia");
  });

  it("checks statuses only on ApiError", () => {
    expect(isApiStatus(new ApiError("x", 409), 409)).toBe(true);
    expect(isApiStatus(new Error("x"), 409)).toBe(false);
  });
});

describe("CSRF handling", () => {
  beforeEach(() => resetCsrfToken());
  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it("sends no token on reads and a fetched token on writes, with credentials", async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(json({ ok: true }))
      .mockResolvedValueOnce(json({ token: "abc" }))
      .mockResolvedValueOnce(json({ created: true }, 201));
    vi.stubGlobal("fetch", fetchMock);

    await apiRequest("/api/read", { query: { q: "a b", empty: "", none: null } });
    await apiRequest("/api/write", { method: "POST", body: { a: 1 } });

    const [readUrl, readInit] = fetchMock.mock.calls[0];
    expect(readUrl).toBe("/api/read?q=a+b");
    expect((readInit.headers as Headers).has("X-CSRF-TOKEN")).toBe(false);
    expect(fetchMock.mock.calls[1][0]).toBe("/api/auth/csrf");
    const writeInit = fetchMock.mock.calls[2][1];
    expect((writeInit.headers as Headers).get("X-CSRF-TOKEN")).toBe("abc");
    expect(writeInit.credentials).toBe("include");
    expect(writeInit.body).toBe(JSON.stringify({ a: 1 }));
  });

  it("refreshes the token once after a CSRF 403", async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(json({ token: "old" }))
      .mockResolvedValueOnce(json({ status: 403, code: "CSRF", message: "bad token" }, 403))
      .mockResolvedValueOnce(json({ token: "new" }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));
    vi.stubGlobal("fetch", fetchMock);

    await expect(apiRequest("/api/write", { method: "DELETE" })).resolves.toBeUndefined();
    expect((fetchMock.mock.calls[3][1].headers as Headers).get("X-CSRF-TOKEN")).toBe("new");
  });

  it("does not retry a permission 403", async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(json({ token: "t" }))
      .mockResolvedValueOnce(json({ status: 403, code: "FORBIDDEN", message: "no" }, 403));
    vi.stubGlobal("fetch", fetchMock);

    await expect(apiRequest("/api/write", { method: "POST" })).rejects.toMatchObject({ status: 403 });
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });
});
