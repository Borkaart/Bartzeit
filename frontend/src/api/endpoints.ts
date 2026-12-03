import { apiRequest, resetCsrfToken } from "./client";
import type {
  Appointment, AppointmentInput, AppointmentStatus, Barber, BarberSlots, BarberSummary, BarbershopProfile,
  BarbershopSettings, BarbershopSettingsInput, BookingRequest, Customer, CustomerAppointment, CustomerInput,
  CustomerProfile, Dashboard, ListedBarbershop, OnboardingRequest, PublicBarber, PublicService, ScheduleBlock,
  ScheduleBlockInput, Service, ServiceInput, SessionInfo, StaffUser, TeamMember, TeamMemberInput,
} from "./types";

const seg = (value: string) => encodeURIComponent(value);

// Session & authentication -------------------------------------------------------------
export const authApi = {
  session: () => apiRequest<SessionInfo>("/api/auth/session"),
  staffLogin: (email: string, password: string) =>
    apiRequest<StaffUser>("/api/auth/login", { method: "POST", body: { email, password } }),
  onboarding: (request: OnboardingRequest) =>
    apiRequest<unknown>("/api/auth/onboarding", { method: "POST", body: request }),
  customerLogin: (email: string, password: string) =>
    apiRequest<CustomerProfile>("/api/customer/auth/login", { method: "POST", body: { email, password } }),
  customerRegister: (body: { name: string; email: string; phone?: string; password: string }) =>
    apiRequest<CustomerProfile>("/api/customer/auth/register", { method: "POST", body }),
  logout: async () => {
    try {
      await apiRequest<void>("/api/auth/logout", { method: "POST" });
    } finally {
      resetCsrfToken();
    }
  },
};

// Public marketplace ---------------------------------------------------------------------
export const publicApi = {
  search: (q: string, page = 0, size = 24) =>
    apiRequest<ListedBarbershop[]>("/api/public/barbershops", { query: { q, page, size } }),
  barbershop: (slug: string) => apiRequest<BarbershopProfile>(`/api/public/barbershops/${seg(slug)}`),
  services: (slug: string) => apiRequest<PublicService[]>(`/api/public/barbershops/${seg(slug)}/services`),
  barbers: (slug: string) => apiRequest<PublicBarber[]>(`/api/public/barbershops/${seg(slug)}/barbers`),
  availability: (slug: string, date: string, serviceId: string, barberId?: string | null) =>
    apiRequest<BarberSlots[]>(`/api/public/barbershops/${seg(slug)}/availability`, {
      query: { date, serviceId, barberId },
    }),
};

// Customer area ----------------------------------------------------------------------------
export const customerApi = {
  profile: () => apiRequest<CustomerProfile>("/api/customer/me"),
  updateProfile: (body: { name: string; phone?: string }) =>
    apiRequest<CustomerProfile>("/api/customer/me", { method: "PUT", body }),
  appointments: () => apiRequest<CustomerAppointment[]>("/api/customer/appointments"),
  book: (body: BookingRequest) =>
    apiRequest<CustomerAppointment>("/api/customer/appointments", { method: "POST", body }),
  cancel: (id: string) =>
    apiRequest<CustomerAppointment>(`/api/customer/appointments/${seg(id)}/cancel`, { method: "POST" }),
};

// Tenant management (owner / front desk) -------------------------------------------------------
export function tenantApi(slug: string) {
  const base = `/api/v1/barbershops/${seg(slug)}`;
  return {
    settings: () => apiRequest<BarbershopSettings>(base),
    updateSettings: (body: BarbershopSettingsInput) =>
      apiRequest<BarbershopSettings>(base, { method: "PUT", body }),
    dashboard: (date?: string) => apiRequest<Dashboard>(`${base}/dashboard`, { query: { date } }),

    services: (includeInactive = false) =>
      apiRequest<Service[]>(`${base}/services`, { query: { includeInactive } }),
    createService: (body: ServiceInput) => apiRequest<Service>(`${base}/services`, { method: "POST", body }),
    updateService: (id: string, body: ServiceInput) =>
      apiRequest<Service>(`${base}/services/${seg(id)}`, { method: "PUT", body }),
    setServiceActive: (id: string, active: boolean) =>
      apiRequest<Service>(`${base}/services/${seg(id)}/status`, { method: "PATCH", body: { active } }),

    barbers: (includeInactive = false) =>
      apiRequest<Barber[]>(`${base}/barbers`, { query: { includeInactive } }),
    createBarber: (body: { name: string; specialty?: string }) =>
      apiRequest<Barber>(`${base}/barbers`, { method: "POST", body }),
    updateBarber: (id: string, body: { name: string; specialty?: string }) =>
      apiRequest<Barber>(`${base}/barbers/${seg(id)}`, { method: "PUT", body }),
    setBarberActive: (id: string, active: boolean) =>
      apiRequest<Barber>(`${base}/barbers/${seg(id)}/status`, { method: "PATCH", body: { active } }),
    barberBlocks: (barberId: string, from?: string, to?: string) =>
      apiRequest<ScheduleBlock[]>(`${base}/barbers/${seg(barberId)}/blocks`, { query: { from, to } }),
    createBarberBlock: (barberId: string, body: ScheduleBlockInput) =>
      apiRequest<ScheduleBlock>(`${base}/barbers/${seg(barberId)}/blocks`, { method: "POST", body }),
    deleteBarberBlock: (barberId: string, blockId: string) =>
      apiRequest<void>(`${base}/barbers/${seg(barberId)}/blocks/${seg(blockId)}`, { method: "DELETE" }),

    customers: (q?: string) => apiRequest<Customer[]>(`${base}/customers`, { query: { q } }),
    createCustomer: (body: CustomerInput) => apiRequest<Customer>(`${base}/customers`, { method: "POST", body }),
    updateCustomer: (id: string, body: CustomerInput) =>
      apiRequest<Customer>(`${base}/customers/${seg(id)}`, { method: "PUT", body }),
    customerAppointments: (id: string) => apiRequest<Appointment[]>(`${base}/customers/${seg(id)}/appointments`),

    appointments: (from: string, to: string, barberId?: string) =>
      apiRequest<Appointment[]>(`${base}/appointments`, { query: { from, to, barberId } }),
    createAppointment: (body: AppointmentInput) =>
      apiRequest<Appointment>(`${base}/appointments`, { method: "POST", body }),
    updateAppointment: (id: string, body: AppointmentInput) =>
      apiRequest<Appointment>(`${base}/appointments/${seg(id)}`, { method: "PUT", body }),
    setAppointmentStatus: (id: string, status: AppointmentStatus) =>
      apiRequest<Appointment>(`${base}/appointments/${seg(id)}/status`, { method: "PATCH", body: { status } }),
    availability: (date: string, serviceId: string, barberId?: string | null) =>
      apiRequest<{ barberId: string; barberName: string; available: boolean; slots: string[] }[]>(
        `${base}/availability`, { query: { date, serviceId, barberId } }),

    team: () => apiRequest<TeamMember[]>(`${base}/users`),
    createMember: (body: TeamMemberInput) => apiRequest<TeamMember>(`${base}/users`, { method: "POST", body }),
    setMemberActive: (id: string, active: boolean) =>
      apiRequest<TeamMember>(`${base}/users/${seg(id)}/status`, { method: "PATCH", body: { active } }),
    linkMemberBarber: (id: string, barberId: string | null) =>
      apiRequest<TeamMember>(`${base}/users/${seg(id)}/barber-link`, { method: "PUT", body: { barberId } }),
  };
}

// Barber area ("my schedule") ----------------------------------------------------------------------
export function myScheduleApi(slug: string) {
  const base = `/api/v1/barbershops/${seg(slug)}/me`;
  return {
    profile: () => apiRequest<Barber>(`${base}/barber`),
    /** Current tenant (readable by every tenant role, including barbers). */
    shop: () => apiRequest<BarbershopSettings>("/api/v1/barbershops"),
    summary: (date?: string) => apiRequest<BarberSummary>(`${base}/summary`, { query: { date } }),
    appointments: (from: string, to: string) =>
      apiRequest<Appointment[]>(`${base}/appointments`, { query: { from, to } }),
    setStatus: (id: string, status: AppointmentStatus) =>
      apiRequest<Appointment>(`${base}/appointments/${seg(id)}/status`, { method: "PATCH", body: { status } }),
    blocks: (from?: string, to?: string) => apiRequest<ScheduleBlock[]>(`${base}/blocks`, { query: { from, to } }),
    createBlock: (body: ScheduleBlockInput) =>
      apiRequest<ScheduleBlock>(`${base}/blocks`, { method: "POST", body }),
    deleteBlock: (id: string) => apiRequest<void>(`${base}/blocks/${seg(id)}`, { method: "DELETE" }),
  };
}
