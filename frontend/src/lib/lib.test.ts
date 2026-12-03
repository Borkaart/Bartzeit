import { describe, expect, it } from "vitest";
import { addDays, combine, dayRange, minutesOfDay } from "./dates";
import { safeRedirect, slugify } from "./text";

describe("safeRedirect", () => {
  it.each([
    ["/cliente", "/cliente"],
    ["/barbearias/x/agendar?servico=1", "/barbearias/x/agendar?servico=1"],
    ["//evil.example", "/"],
    ["/\\evil.example", "/"],
    ["https://evil.example", "/"],
    [null, "/"],
  ])("%s -> %s", (input, expected) => {
    expect(safeRedirect(input, "/")).toBe(expected);
  });
});

describe("slugify", () => {
  it("matches the API slug format", () => {
    expect(slugify("  Barbearia São João!  ")).toBe("barbearia-sao-joao");
    expect(slugify("Corte & Cia")).toBe("corte-cia");
  });
});

describe("dates", () => {
  it("works in local wall-clock time", () => {
    expect(addDays("2026-02-28", 1)).toBe("2026-03-01");
    expect(combine("2026-03-01", "09:30")).toBe("2026-03-01T09:30:00");
    expect(minutesOfDay("2026-03-01T09:30:00")).toBe(570);
    expect(dayRange("2026-03-01").from).toContain("2026-03-01");
  });
});
