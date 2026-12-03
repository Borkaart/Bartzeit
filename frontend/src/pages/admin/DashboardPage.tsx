import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Link } from "react-router-dom";
import { tenantApi } from "../../api/endpoints";
import type { Dashboard, StaffUser } from "../../api/types";
import { EmptyState, ErrorFeedback, Loading } from "../../components/Feedback";
import { PageHeader, StatTile, StatusBadge } from "../../components/ui";
import { formatDuration, formatMoney, formatShortDate, formatTime } from "../../lib/format";

export function DashboardPage({ user }: { user: StaffUser }) {
  const dashboard = useQuery({
    queryKey: ["tenant", "dashboard"],
    queryFn: () => tenantApi(user.tenantSlug).dashboard(),
    refetchInterval: 120_000,
  });

  if (dashboard.isPending) return <Loading label="Calculando indicadores..." />;
  if (dashboard.isError) return <ErrorFeedback error={dashboard.error} onRetry={() => void dashboard.refetch()} />;
  const data = dashboard.data;

  return (
    <>
      <PageHeader eyebrow="Visão geral" title={user.tenantName}
                  actions={<Link className="button button--primary" to="/administracao/agenda?novo=1">Novo agendamento</Link>}>
        Indicadores de hoje, do mês e dos últimos 30 dias.
      </PageHeader>

      <div className="stat-grid">
        <StatTile label="Atendimentos hoje" value={data.today.appointments}
                  detail={`${data.today.completed} concluídos · ${data.today.cancelled} cancelados`} />
        <StatTile label="Faturamento hoje" value={formatMoney(data.today.completedRevenue)}
                  detail={`${formatMoney(data.today.expectedRevenue)} previstos`} tone="accent" />
        <StatTile label="Faturamento no mês" value={formatMoney(data.monthToDate.revenue)}
                  detail={`${data.monthToDate.completed} atendimentos · ticket médio ${formatMoney(data.monthToDate.averageTicket)}`} />
        <StatTile label="Últimos 30 dias" value={`${data.last30Days.onlineShare}% online`}
                  detail={`${data.last30Days.cancellationRate}% de cancelamento · ${data.last30Days.newCustomers} clientes novos`} />
      </div>

      <div className="dashboard-grid">
        <section className="panel-section dashboard-grid__wide" aria-labelledby="trend-heading">
          <div className="panel-section__header">
            <h2 id="trend-heading">Faturamento concluído · últimos 14 dias</h2>
          </div>
          <RevenueColumns trend={data.trend} />
        </section>

        <section className="panel-section" aria-labelledby="occupancy-heading">
          <div className="panel-section__header"><h2 id="occupancy-heading">Ocupação hoje</h2></div>
          {data.barbersToday.length === 0 ? (
            <EmptyState title="Nenhum profissional ativo" action={<Link className="button button--secondary" to="/administracao/profissionais">Cadastrar profissional</Link>} />
          ) : (
            <ul className="meter-list">
              {data.barbersToday.map((barber) => (
                <li key={barber.barberId}>
                  <div className="meter-list__label">
                    <strong>{barber.name}</strong>
                    <span>{barber.occupancyPercent}% · {barber.appointments} atend. · {formatDuration(barber.bookedMinutes)}</span>
                  </div>
                  <div aria-label={`${barber.name}: ${barber.occupancyPercent}% da jornada ocupada`} aria-valuemax={100} aria-valuemin={0}
                       aria-valuenow={Math.min(barber.occupancyPercent, 100)} className="meter" role="meter">
                    <span style={{ width: `${Math.min(barber.occupancyPercent, 100)}%` }} />
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="panel-section" aria-labelledby="services-heading">
          <div className="panel-section__header"><h2 id="services-heading">Serviços mais agendados · 30 dias</h2></div>
          {data.topServices.length === 0 ? (
            <EmptyState title="Sem agendamentos no período" />
          ) : (
            <TopServices services={data.topServices} />
          )}
        </section>

        <section className="panel-section dashboard-grid__wide" aria-labelledby="upcoming-heading">
          <div className="panel-section__header">
            <h2 id="upcoming-heading">Próximos atendimentos</h2>
            <Link className="text-link" to="/administracao/agenda">Abrir agenda →</Link>
          </div>
          {data.upcoming.length === 0 ? (
            <EmptyState title="Nenhum atendimento nos próximos dias" />
          ) : (
            <ul className="compact-list">
              {data.upcoming.map((item) => (
                <li key={item.id}>
                  <span className="compact-list__time">{formatShortDate(item.startsAt)} · {formatTime(item.startsAt)}</span>
                  <span><strong>{item.customerName}</strong> · {item.serviceName} com {item.barberName}</span>
                  <StatusBadge status={item.status} />
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </>
  );
}

/** Single-series column chart: one baseline, capped bar width, hover/focus tooltip, table fallback. */
function RevenueColumns({ trend }: { trend: Dashboard["trend"] }) {
  const [active, setActive] = useState<number | null>(null);
  const width = 640;
  const height = 200;
  const top = 24;
  const bottom = 28;
  const plot = height - top - bottom;
  const max = Math.max(...trend.map((day) => day.revenue), 1);
  const band = width / trend.length;
  const barWidth = Math.min(24, band - 6);
  const peak = trend.reduce((best, day, index) => (day.revenue > trend[best].revenue ? index : best), 0);
  const total = trend.reduce((sum, day) => sum + day.revenue, 0);

  if (total === 0) {
    return <EmptyState title="Nenhum atendimento concluído nos últimos 14 dias">O gráfico aparece quando houver atendimentos concluídos.</EmptyState>;
  }

  return (
    <figure className="chart">
      <figcaption className="chart__caption">Total no período: <strong>{formatMoney(total)}</strong></figcaption>
      <div className="chart__frame" onMouseLeave={() => setActive(null)}>
        <svg aria-hidden="true" className="chart__svg" viewBox={`0 0 ${width} ${height}`} preserveAspectRatio="none">
          <line className="chart__grid" x1={0} x2={width} y1={top} y2={top} />
          <line className="chart__grid" x1={0} x2={width} y1={top + plot / 2} y2={top + plot / 2} />
          <line className="chart__baseline" x1={0} x2={width} y1={top + plot} y2={top + plot} />
          {trend.map((day, index) => {
            const barHeight = (day.revenue / max) * plot;
            const x = index * band + (band - barWidth) / 2;
            const y = top + plot - barHeight;
            const radius = Math.min(4, barHeight / 2);
            return (
              <g key={day.day}>
                {barHeight > 0 && (
                  <path className={`chart__bar${active === index ? " chart__bar--active" : ""}`}
                        d={`M${x},${top + plot} V${y + radius} Q${x},${y} ${x + radius},${y} H${x + barWidth - radius} Q${x + barWidth},${y} ${x + barWidth},${y + radius} V${top + plot} Z`} />
                )}
                {(index === peak || index === trend.length - 1) && day.revenue > 0 && (
                  <text className="chart__value" textAnchor="middle" x={x + barWidth / 2} y={y - 6}>{formatMoney(day.revenue)}</text>
                )}
                {index % 2 === trend.length % 2 && (
                  <text className="chart__tick" textAnchor="middle" x={x + barWidth / 2} y={height - 8}>{formatShortDate(day.day).split(",")[0]}</text>
                )}
              </g>
            );
          })}
        </svg>
        <div className="chart__hits">
          {trend.map((day, index) => (
            <button aria-label={`${formatShortDate(day.day)}: ${formatMoney(day.revenue)}, ${day.appointments} atendimentos`}
                    className="chart__hit" key={day.day} onBlur={() => setActive(null)} onFocus={() => setActive(index)}
                    onMouseEnter={() => setActive(index)} type="button" />
          ))}
        </div>
        {active !== null && (
          <div className="chart__tooltip" role="status"
               style={{ left: `${((active + 0.5) / trend.length) * 100}%` }}>
            <strong>{formatShortDate(trend[active].day)}</strong>
            <span>{formatMoney(trend[active].revenue)} concluídos</span>
            <span>{trend[active].appointments} atendimentos ativos</span>
          </div>
        )}
      </div>
      <details className="chart__table">
        <summary>Ver como tabela</summary>
        <table>
          <thead><tr><th scope="col">Dia</th><th scope="col">Atendimentos</th><th scope="col">Faturamento concluído</th></tr></thead>
          <tbody>
            {trend.map((day) => (
              <tr key={day.day}><td>{formatShortDate(day.day)}</td><td>{day.appointments}</td><td>{formatMoney(day.revenue)}</td></tr>
            ))}
          </tbody>
        </table>
      </details>
    </figure>
  );
}

function TopServices({ services }: { services: Dashboard["topServices"] }) {
  const max = Math.max(...services.map((service) => service.appointments), 1);
  return (
    <ol className="rank-list">
      {services.map((service) => (
        <li key={service.serviceId}>
          <div className="rank-list__label">
            <strong>{service.name}</strong>
            <span>{service.appointments} · {formatMoney(service.revenue)}</span>
          </div>
          <div aria-hidden="true" className="rank-list__track">
            <span style={{ width: `${(service.appointments / max) * 100}%` }} />
          </div>
        </li>
      ))}
    </ol>
  );
}
