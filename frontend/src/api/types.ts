/** Wire types of the Bartzeit API. Date-times are local wall-clock ISO strings without offset. */

export type Role = "OWNER" | "STAFF" | "BARBER";
export type AppointmentStatus = "CONFIRMED" | "IN_PROGRESS" | "COMPLETED" | "CANCELLED";
export type AppointmentSource = "STAFF" | "ONLINE";

export interface ApiErrorPayload {
  timestamp?: string;
  status?: number;
  code?: string;
  message?: string;
  path?: string;
}

// Session ---------------------------------------------------------------------
export interface StaffUser {
  id: string;
  tenantId: string;
  tenantSlug: string;
  tenantName: string;
  name: string;
  email: string;
  role: Role;
  barberId: string | null;
}

export interface CustomerProfile {
  id: string;
  name: string;
  email: string;
  phone: string | null;
}

export interface SessionInfo {
  accountType: "ANONYMOUS" | "STAFF" | "CUSTOMER";
  staff: StaffUser | null;
  customer: CustomerProfile | null;
}

export interface OnboardingRequest {
  name: string;
  slug: string;
  city: string;
  address: string;
  phone?: string;
  ownerName: string;
  email: string;
  password: string;
}

// Public marketplace -------------------------------------------------------------
export interface ListedBarbershop {
  slug: string;
  name: string;
  city: string;
  address: string;
  phone: string | null;
  description: string | null;
  serviceCount: number;
  startingPrice: number | null;
}

export interface BarbershopProfile {
  slug: string;
  name: string;
  city: string;
  address: string;
  phone: string | null;
  description: string | null;
  openingTime: string;
  closingTime: string;
}

export interface PublicService {
  id: string;
  name: string;
  description: string | null;
  durationMinutes: number;
  price: number;
}

export interface PublicBarber {
  id: string;
  name: string;
  specialty: string | null;
}

export interface BarberSlots {
  barberId: string;
  barberName: string;
  slots: string[];
}

// Customer area --------------------------------------------------------------------
export interface CustomerAppointment {
  id: string;
  barbershopSlug: string;
  barbershopName: string;
  barbershopAddress: string;
  barbershopPhone: string | null;
  serviceId: string;
  serviceName: string;
  barberName: string;
  startsAt: string;
  endsAt: string;
  durationMinutes: number;
  price: number;
  status: AppointmentStatus;
  notes: string | null;
  cancellable: boolean;
}

export interface BookingRequest {
  barbershopSlug: string;
  serviceId: string;
  barberId: string | null;
  startsAt: string;
  notes?: string;
}

// Tenant management ------------------------------------------------------------------
export interface BarbershopSettings {
  id: string;
  name: string;
  slug: string;
  city: string;
  address: string;
  phone: string | null;
  active: boolean;
  description: string | null;
  openingTime: string;
  closingTime: string;
  slotIntervalMinutes: number;
  publicListing: boolean;
}

export type BarbershopSettingsInput = Omit<BarbershopSettings, "id" | "slug" | "active">;

export interface Service {
  id: string;
  barbershopId: string;
  name: string;
  description: string | null;
  durationMinutes: number;
  price: number;
  active: boolean;
}

export interface ServiceInput {
  name: string;
  description?: string;
  durationMinutes: number;
  price: number;
}

export interface Barber {
  id: string;
  barbershopId: string;
  name: string;
  specialty: string | null;
  active: boolean;
}

export interface Customer {
  id: string;
  barbershopId: string;
  name: string;
  email: string | null;
  phone: string | null;
  onlineAccount: boolean;
}

export interface CustomerInput {
  name: string;
  email?: string;
  phone?: string;
}

export interface Appointment {
  id: string;
  barbershopId: string;
  serviceId: string;
  serviceName: string;
  barberId: string;
  barberName: string;
  customerId: string;
  customerName: string;
  customerPhone: string | null;
  startsAt: string;
  endsAt: string;
  durationMinutes: number;
  price: number;
  status: AppointmentStatus;
  source: AppointmentSource;
  notes: string | null;
}

export interface AppointmentInput {
  serviceId: string;
  barberId: string | null;
  customerId?: string | null;
  customerName?: string;
  startsAt: string;
  notes?: string;
}

export interface TeamMember {
  id: string;
  name: string;
  email: string;
  role: Role;
  active: boolean;
  barberId: string | null;
}

export interface TeamMemberInput {
  name: string;
  email: string;
  password: string;
  role: Exclude<Role, "OWNER">;
  barberId?: string | null;
}

export interface ScheduleBlock {
  id: string;
  barberId: string;
  startsAt: string;
  endsAt: string;
  reason: string | null;
}

export interface ScheduleBlockInput {
  startsAt: string;
  endsAt: string;
  reason?: string;
}

export interface Dashboard {
  date: string;
  today: {
    appointments: number;
    completed: number;
    cancelled: number;
    expectedRevenue: number;
    completedRevenue: number;
  };
  monthToDate: { completed: number; revenue: number; averageTicket: number };
  last30Days: { cancellationRate: number; onlineShare: number; newCustomers: number; appointments: number };
  topServices: { serviceId: string; name: string; appointments: number; revenue: number }[];
  barbersToday: {
    barberId: string;
    name: string;
    appointments: number;
    bookedMinutes: number;
    occupancyPercent: number;
    revenue: number;
  }[];
  trend: { day: string; appointments: number; revenue: number }[];
  upcoming: Appointment[];
}

export interface BarberSummary {
  date: string;
  appointments: number;
  completed: number;
  remaining: number;
  earned: number;
  expected: number;
  next: Appointment | null;
  weekAppointments: number;
}
