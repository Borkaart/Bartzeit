import { useQuery } from "@tanstack/react-query";
import { Link, useParams } from "react-router-dom";
import { publicApi } from "../../api/endpoints";
import { EmptyState, ErrorFeedback, Loading } from "../../components/Feedback";
import { formatClock, formatDuration, formatMoney, initials } from "../../lib/format";

export function BarbershopPage() {
  const { slug = "" } = useParams();
  const shop = useQuery({ queryKey: ["public", "shop", slug], queryFn: () => publicApi.barbershop(slug) });
  const services = useQuery({ queryKey: ["public", "services", slug], queryFn: () => publicApi.services(slug) });
  const barbers = useQuery({ queryKey: ["public", "barbers", slug], queryFn: () => publicApi.barbers(slug) });

  if (shop.isPending) return <div className="page-shell section"><Loading label="Carregando barbearia..." /></div>;
  if (shop.isError) {
    return <section className="page-shell section"><ErrorFeedback error={shop.error} onRetry={() => void shop.refetch()} /></section>;
  }
  const bookingBase = `/barbearias/${encodeURIComponent(slug)}/agendar`;

  return (
    <>
      <section className="shop-hero">
        <div className="page-shell">
          <Link className="back-link" to="/">← Todas as barbearias</Link>
          <p className="eyebrow">Barbearia</p>
          <h1>{shop.data.name}</h1>
          {shop.data.description && <p className="shop-hero__description">{shop.data.description}</p>}
          <div className="shop-meta">
            <span>{shop.data.address} · {shop.data.city}</span>
            <span>Aberto das {formatClock(shop.data.openingTime)} às {formatClock(shop.data.closingTime)}</span>
            {shop.data.phone && <a href={`tel:${shop.data.phone}`}>{shop.data.phone}</a>}
          </div>
          <Link className="button button--primary shop-hero__cta" to={bookingBase}>Agendar horário</Link>
        </div>
      </section>

      <section className="page-shell section" aria-labelledby="services-heading">
        <div className="section-heading">
          <div>
            <p className="eyebrow">Catálogo</p>
            <h2 id="services-heading">Serviços</h2>
          </div>
        </div>
        {services.isPending && <Loading label="Carregando serviços..." />}
        {services.isError && <ErrorFeedback error={services.error} onRetry={() => void services.refetch()} />}
        {services.data && services.data.length === 0 && (
          <EmptyState title="Nenhum serviço disponível">Esta barbearia ainda não publicou serviços.</EmptyState>
        )}
        {services.data && services.data.length > 0 && (
          <ul className="service-grid">
            {services.data.map((service) => (
              <li className="service-card" key={service.id}>
                <div>
                  <h3>{service.name}</h3>
                  {service.description && <p>{service.description}</p>}
                  <span className="service-card__duration">{formatDuration(service.durationMinutes)}</span>
                </div>
                <div className="service-card__bottom">
                  <strong>{formatMoney(service.price)}</strong>
                  <Link className="button button--secondary" to={`${bookingBase}?servico=${encodeURIComponent(service.id)}`}>
                    Agendar
                  </Link>
                </div>
              </li>
            ))}
          </ul>
        )}

        {barbers.data && barbers.data.length > 0 && (
          <>
            <div className="section-heading section-heading--spaced">
              <div>
                <p className="eyebrow">Equipe</p>
                <h2>Profissionais</h2>
              </div>
            </div>
            <ul className="team-strip">
              {barbers.data.map((barber) => (
                <li key={barber.id}>
                  <span aria-hidden="true" className="avatar avatar--large">{initials(barber.name)}</span>
                  <strong>{barber.name}</strong>
                  {barber.specialty && <span>{barber.specialty}</span>}
                </li>
              ))}
            </ul>
          </>
        )}
      </section>
    </>
  );
}
