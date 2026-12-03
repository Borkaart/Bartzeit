import { Navigate, Route, Routes } from "react-router-dom";
import { RequireCustomer, RequireStaff } from "../auth/guards";
import { Layout } from "../components/Layout";
import { AdminLayout, BarberLayout } from "../pages/admin/AdminLayout";
import { AgendaPage } from "../pages/admin/AgendaPage";
import { BarbersPage } from "../pages/admin/BarbersPage";
import { CustomersPage } from "../pages/admin/CustomersPage";
import { DashboardPage } from "../pages/admin/DashboardPage";
import { ServicesPage } from "../pages/admin/ServicesPage";
import { SettingsPage } from "../pages/admin/SettingsPage";
import { TeamPage } from "../pages/admin/TeamPage";
import { CustomerLoginPage } from "../pages/auth/CustomerLoginPage";
import { OnboardingPage } from "../pages/auth/OnboardingPage";
import { StaffLoginPage } from "../pages/auth/StaffLoginPage";
import { BarberAreaPage } from "../pages/barber/BarberAreaPage";
import { CustomerAreaPage } from "../pages/customer/CustomerAreaPage";
import { BarbershopPage } from "../pages/public/BarbershopPage";
import { BookingPage } from "../pages/public/BookingPage";
import { MarketplacePage } from "../pages/public/MarketplacePage";

const OWNER_ONLY = ["OWNER"] as const;

export default function App() {
  return (
    <Routes>
      {/* Public marketplace and customer area */}
      <Route element={<Layout />}>
        <Route index element={<MarketplacePage />} />
        <Route path="barbearias/:slug" element={<BarbershopPage />} />
        <Route path="barbearias/:slug/agendar" element={<BookingPage />} />
        <Route path="entrar" element={<CustomerLoginPage />} />
        <Route path="cliente" element={<RequireCustomer><CustomerAreaPage /></RequireCustomer>} />
        <Route path="profissional/entrar" element={<StaffLoginPage />} />
        <Route path="profissional/cadastro" element={<OnboardingPage />} />
      </Route>

      {/* Barber area */}
      <Route path="barbeiro" element={<RequireStaff>{(user) => <BarberLayout user={user} />}</RequireStaff>}>
        <Route index element={<RequireStaff>{(user) => <BarberAreaPage user={user} />}</RequireStaff>} />
      </Route>

      {/* Administration: owner sees everything, front desk sees agenda and customers */}
      <Route path="administracao" element={<RequireStaff roles={["OWNER", "STAFF"]}>{(user) => <AdminLayout user={user} />}</RequireStaff>}>
        <Route index element={<RequireStaff>{(user) => user.role === "OWNER" ? <DashboardPage user={user} /> : <Navigate replace to="agenda" />}</RequireStaff>} />
        <Route path="agenda" element={<RequireStaff>{(user) => <AgendaPage user={user} />}</RequireStaff>} />
        <Route path="clientes" element={<RequireStaff>{(user) => <CustomersPage user={user} />}</RequireStaff>} />
        <Route path="servicos" element={<RequireStaff roles={[...OWNER_ONLY]}>{(user) => <ServicesPage user={user} />}</RequireStaff>} />
        <Route path="profissionais" element={<RequireStaff roles={[...OWNER_ONLY]}>{(user) => <BarbersPage user={user} />}</RequireStaff>} />
        <Route path="equipe" element={<RequireStaff roles={[...OWNER_ONLY]}>{(user) => <TeamPage user={user} />}</RequireStaff>} />
        <Route path="configuracoes" element={<RequireStaff roles={[...OWNER_ONLY]}>{(user) => <SettingsPage user={user} />}</RequireStaff>} />
      </Route>

      <Route path="*" element={<Navigate replace to="/" />} />
    </Routes>
  );
}
