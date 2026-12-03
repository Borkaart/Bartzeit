import { Link, NavLink, Outlet } from "react-router-dom";
import { staffHome, useSession } from "../auth/session";

/** Public / customer-facing shell. */
export function Layout() {
  const { customer, staff } = useSession();
  return (
    <>
      <a className="skip-link" href="#main-content">Pular para o conteúdo</a>
      <header className="site-header">
        <div className="site-header__inner">
          <Link className="brand" to="/" aria-label="Bartzeit, início">
            <span className="brand__mark" aria-hidden="true">B</span>
            <span>Bartzeit</span>
          </Link>
          <nav aria-label="Navegação principal" className="main-nav">
            <NavLink to="/" end>Explorar</NavLink>
            {customer ? (
              <NavLink to="/cliente">Meus agendamentos</NavLink>
            ) : (
              !staff && <NavLink to="/entrar">Entrar</NavLink>
            )}
            {staff ? (
              <NavLink className="main-nav__cta" to={staffHome(staff.role)}>Painel {staff.tenantName}</NavLink>
            ) : (
              <NavLink className="main-nav__cta" to="/profissional/entrar">Para barbearias</NavLink>
            )}
          </nav>
        </div>
      </header>
      <main id="main-content">
        <Outlet />
      </main>
      <footer className="site-footer">
        <div className="page-shell site-footer__inner">
          <span>Bartzeit · agendamento para barbearias</span>
          <span>
            <Link to="/profissional/cadastro">Cadastre sua barbearia</Link>
          </span>
        </div>
      </footer>
    </>
  );
}
