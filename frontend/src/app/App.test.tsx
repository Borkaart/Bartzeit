import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { resetCsrfToken } from "../api/client";
import type { CustomerAppointment, SessionInfo } from "../api/types";
import { RequireCustomer, RequireStaff } from "../auth/guards";
import { CustomerAreaPage } from "../pages/customer/CustomerAreaPage";

const customerSession: SessionInfo = {
  accountType: "CUSTOMER",
  staff: null,
  customer: { id: "c1", name: "Ana Souza", email: "ana@example.com", phone: null } as SessionInfo["customer"],
};

const anonymous: SessionInfo = { accountType: "ANONYMOUS", staff: null, customer: null };

const barberSession: SessionInfo = {
  accountType: "STAFF",
  customer: null,
  staff: { id: "u1", tenantId: "t1", tenantSlug: "shop", tenantName: "Shop", name: "Bruno", email: "b@example.com", role: "BARBER", barberId: "b1" },
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
}

function appointment(overrides: Partial<CustomerAppointment>): CustomerAppointment {
  return {
    id: "a1", barbershopSlug: "shop", barbershopName: "Barbearia Centro", barbershopAddress: "Rua A, 1", barbershopPhone: null,
    serviceId: "s1", serviceName: "Corte", barberName: "Bruno", startsAt: "2999-01-10T10:00:00", endsAt: "2999-01-10T10:30:00",
    durationMinutes: 30, price: 50, status: "CONFIRMED", notes: null, cancellable: true, ...overrides,
  };
}

/** Routes requests by path; anything unexpected fails loudly. */
function mockApi(routes: Record<string, (init: RequestInit) => Response>) {
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const path = String(input).split("?")[0];
    const handler = routes[`${init.method ?? "GET"} ${path}`];
    if (!handler) throw new Error(`Unexpected request ${init.method ?? "GET"} ${path}`);
    return handler(init);
  });
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

function Where() {
  const location = useLocation();
  return <p data-testid="location">{location.pathname + location.search}</p>;
}

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/cliente" element={<RequireCustomer><CustomerAreaPage /></RequireCustomer>} />
          <Route path="/administracao" element={<RequireStaff roles={["OWNER"]}>{(user) => <p>painel de {user.name}</p>}</RequireStaff>} />
          <Route path="*" element={<Where />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe("route guards", () => {
  beforeEach(() => resetCsrfToken());
  afterEach(() => vi.unstubAllGlobals());

  it("sends anonymous visitors to the customer login, keeping the destination", async () => {
    mockApi({ "GET /api/auth/session": () => json(anonymous) });
    renderAt("/cliente");
    expect(await screen.findByTestId("location")).toHaveTextContent("/entrar?redirect=%2Fcliente");
  });

  it("sends anonymous visitors to the staff login for the admin area", async () => {
    mockApi({ "GET /api/auth/session": () => json(anonymous) });
    renderAt("/administracao");
    expect(await screen.findByTestId("location")).toHaveTextContent("/profissional/entrar?redirect=%2Fadministracao");
  });

  it("refuses a role that is not allowed", async () => {
    mockApi({ "GET /api/auth/session": () => json(barberSession) });
    renderAt("/administracao");
    expect(await screen.findByText(/não inclui esta área/)).toBeInTheDocument();
  });
});

describe("customer area", () => {
  beforeEach(() => resetCsrfToken());
  afterEach(() => vi.unstubAllGlobals());

  it("splits upcoming from history and cancels after confirmation", async () => {
    let cancelled = false;
    const fetchMock = mockApi({
      "GET /api/auth/session": () => json(customerSession),
      "GET /api/customer/appointments": () => json([
        appointment({ id: "up", status: cancelled ? "CANCELLED" : "CONFIRMED", cancellable: !cancelled }),
        appointment({ id: "old", serviceName: "Barba", startsAt: "2020-01-01T10:00:00", endsAt: "2020-01-01T10:30:00", status: "COMPLETED", cancellable: false }),
      ]),
      "GET /api/auth/csrf": () => json({ token: "t" }),
      "POST /api/customer/appointments/up/cancel": () => {
        cancelled = true;
        return json(appointment({ id: "up", status: "CANCELLED" }));
      },
    });

    renderAt("/cliente");
    expect(await screen.findByRole("heading", { name: "Olá, Ana" })).toBeInTheDocument();
    expect(await screen.findByRole("heading", { name: "Corte" })).toBeInTheDocument();
    expect(screen.queryByText("Barba")).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Cancelar horário" }));
    fireEvent.click(screen.getByRole("button", { name: "Sim, cancelar" }));
    await waitFor(() => expect(screen.getByText("Nenhum horário marcado")).toBeInTheDocument());
    const cancelCall = fetchMock.mock.calls.find(([url]) => String(url).endsWith("/cancel"));
    expect((cancelCall?.[1]?.headers as Headers).get("X-CSRF-TOKEN")).toBe("t");

    fireEvent.click(screen.getByRole("tab", { name: "Histórico" }));
    expect(screen.getByText("Barba")).toBeInTheDocument();
    expect(screen.getAllByText("Agendar de novo")).toHaveLength(2);
  });

  it("explains the closed cancellation window", async () => {
    mockApi({
      "GET /api/auth/session": () => json(customerSession),
      "GET /api/customer/appointments": () => json([appointment({ cancellable: false })]),
    });
    renderAt("/cliente");
    expect(await screen.findByText(/Cancelamento online encerrado/)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Cancelar horário" })).not.toBeInTheDocument();
  });
});
