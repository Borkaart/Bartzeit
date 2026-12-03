import { useState } from "react";
import type { ReactNode } from "react";
import { Link, NavLink, Outlet, useNavigate } from "react-router-dom";
import type { StaffUser } from "../api/types";
import { ROLE_LABELS, useLogout } from "../auth/session";
import { initials } from "../lib/format";

export interface PanelLink {
  to: string;
  label: string;
  icon: ReactNode;
  end?: boolean;
}

/** Sidebar shell shared by the barber and administration areas. */
export function PanelLayout({ user, links, area }: { user: StaffUser; links: PanelLink[]; area: string }) {
  const logout = useLogout();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);

  async function signOut() {
    await logout();
    navigate("/profissional/entrar", { replace: true });
  }

  return (
    <div className={`panel${open ? " panel--menu-open" : ""}`}>
      <a className="skip-link" href="#panel-content">Pular para o conteúdo</a>
      <aside className="panel__sidebar">
        <div className="panel__brand">
          <Link className="brand brand--light" to="/" aria-label="Bartzeit, início">
            <span className="brand__mark" aria-hidden="true">B</span>
            <span>Bartzeit</span>
          </Link>
          <button aria-expanded={open} aria-label="Abrir menu" className="panel__menu-button"
                  onClick={() => setOpen((value) => !value)} type="button">☰</button>
        </div>
        <div className="panel__tenant">
          <span>{area}</span>
          <strong>{user.tenantName}</strong>
        </div>
        <nav aria-label={area} className="panel__nav" onClick={() => setOpen(false)}>
          {links.map((link) => (
            <NavLink end={link.end} key={link.to} to={link.to}>
              <span aria-hidden="true" className="panel__icon">{link.icon}</span>
              {link.label}
            </NavLink>
          ))}
        </nav>
        <div className="panel__user">
          <span aria-hidden="true" className="avatar">{initials(user.name)}</span>
          <div>
            <strong>{user.name}</strong>
            <span>{ROLE_LABELS[user.role]}</span>
          </div>
          <button className="panel__logout" onClick={() => void signOut()} type="button">Sair</button>
        </div>
      </aside>
      <main className="panel__content" id="panel-content">
        <Outlet />
      </main>
    </div>
  );
}
