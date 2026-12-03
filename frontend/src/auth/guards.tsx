import type { ReactNode } from "react";
import { Navigate, useLocation } from "react-router-dom";
import type { Role, StaffUser } from "../api/types";
import { Feedback, Loading } from "../components/Feedback";
import { useSession } from "./session";

export function RequireCustomer({ children }: { children: ReactNode }) {
  const { loading, customer, error, refetch } = useSession();
  const location = useLocation();
  if (loading) return <div className="page-shell section"><Loading /></div>;
  if (error) return <div className="page-shell section"><SessionError onRetry={() => void refetch()} /></div>;
  if (!customer) {
    return <Navigate replace to={`/entrar?redirect=${encodeURIComponent(location.pathname + location.search)}`} />;
  }
  return <>{children}</>;
}

export function RequireStaff({ roles, children }: { roles?: Role[]; children: (user: StaffUser) => ReactNode }) {
  const { loading, staff, error, refetch } = useSession();
  const location = useLocation();
  if (loading) return <div className="page-shell section"><Loading /></div>;
  if (error) return <div className="page-shell section"><SessionError onRetry={() => void refetch()} /></div>;
  if (!staff) {
    return <Navigate replace to={`/profissional/entrar?redirect=${encodeURIComponent(location.pathname)}`} />;
  }
  if (roles && !roles.includes(staff.role)) {
    return (
      <div className="page-shell section">
        <Feedback tone="warning">Seu perfil de acesso não inclui esta área.</Feedback>
      </div>
    );
  }
  return <>{children(staff)}</>;
}

function SessionError({ onRetry }: { onRetry: () => void }) {
  return (
    <Feedback action={onRetry} actionLabel="Tentar novamente" tone="error">
      Não foi possível verificar sua sessão. Confira se o backend está em execução.
    </Feedback>
  );
}
