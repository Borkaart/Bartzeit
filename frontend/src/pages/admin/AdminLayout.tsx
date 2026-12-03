import type { StaffUser } from "../../api/types";
import { PanelLayout } from "../../components/PanelLayout";
import type { PanelLink } from "../../components/PanelLayout";

function adminLinks(user: StaffUser): PanelLink[] {
  const owner = user.role === "OWNER";
  const links: PanelLink[] = [];
  if (owner) links.push({ to: "/administracao", label: "Visão geral", icon: "◔", end: true });
  links.push({ to: "/administracao/agenda", label: "Agenda", icon: "▦" });
  links.push({ to: "/administracao/clientes", label: "Clientes", icon: "☺" });
  if (owner) {
    links.push({ to: "/administracao/servicos", label: "Serviços", icon: "✂" });
    links.push({ to: "/administracao/profissionais", label: "Profissionais", icon: "✦" });
    links.push({ to: "/administracao/equipe", label: "Equipe e acessos", icon: "⚿" });
    links.push({ to: "/administracao/configuracoes", label: "Configurações", icon: "⚙" });
  }
  if (user.barberId) links.push({ to: "/barbeiro", label: "Minha agenda", icon: "◷" });
  return links;
}

export function AdminLayout({ user }: { user: StaffUser }) {
  return <PanelLayout area="Administração" links={adminLinks(user)} user={user} />;
}

export function BarberLayout({ user }: { user: StaffUser }) {
  const links: PanelLink[] = [{ to: "/barbeiro", label: "Minha agenda", icon: "◷", end: true }];
  if (user.role !== "BARBER") links.push({ to: user.role === "OWNER" ? "/administracao" : "/administracao/agenda", label: "Administração", icon: "◔" });
  return <PanelLayout area="Área do barbeiro" links={links} user={user} />;
}
