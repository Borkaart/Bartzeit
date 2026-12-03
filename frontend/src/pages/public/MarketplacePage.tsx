import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { publicApi } from "../../api/endpoints";
import { EmptyState, ErrorFeedback, Loading } from "../../components/Feedback";
import { formatMoney } from "../../lib/format";

const PAGE_SIZE = 24;

export function MarketplacePage() {
  const [params, setParams] = useSearchParams();
  const query = params.get("q") ?? "";
  const page = Number(params.get("pagina") ?? "0") || 0;
  const shops = useQuery({
    queryKey: ["public", "search", query, page],
    queryFn: () => publicApi.search(query, page, PAGE_SIZE),
    placeholderData: keepPreviousData,
  });

  function update(next: { q?: string; pagina?: number }) {
    const nextParams = new URLSearchParams();
    const q = next.q ?? query;
    const pagina = next.pagina ?? 0;
    if (q) nextParams.set("q", q);
    if (pagina > 0) nextParams.set("pagina", String(pagina));
    setParams(nextParams);
  }

  return (
    <>
      <section className="hero">
        <div className="page-shell hero__content">
          <p className="eyebrow">Seu próximo corte começa aqui</p>
          <h1>Encontre sua<br /><span>barbearia.</span></h1>
          <p className="hero__copy">Veja serviços, preços e horários livres em tempo real e agende em poucos toques.</p>
          <SearchForm initial={query} key={query} onSearch={(q) => update({ q })} />
        </div>
      </section>

      <section className="page-shell section" aria-labelledby="shops-heading">
        <div className="section-heading">
          <div>
            <p className="eyebrow">{query ? `Resultados para “${query}”` : "Marketplace"}</p>
            <h2 id="shops-heading">Barbearias</h2>
          </div>
          {query && <button className="button button--ghost" onClick={() => update({ q: "" })} type="button">Limpar busca</button>}
        </div>

        {shops.isPending && <Loading label="Buscando barbearias..." />}
        {shops.isError && <ErrorFeedback error={shops.error} onRetry={() => void shops.refetch()} />}
        {shops.data && shops.data.length === 0 && (
          <EmptyState title={query ? "Nenhuma barbearia encontrada" : "Ainda não há barbearias cadastradas"}>
            {query ? "Tente outro nome ou cidade." : "Assim que uma barbearia se cadastrar, ela aparecerá aqui."}
          </EmptyState>
        )}
        {shops.data && shops.data.length > 0 && (
          <>
            <ul className="shop-grid">
              {shops.data.map((shop) => (
                <li className="shop-card" key={shop.slug}>
                  <div className="shop-card__topline">
                    <span className="shop-card__icon" aria-hidden="true">{shop.name.charAt(0)}</span>
                    {shop.startingPrice !== null && <span className="shop-card__price">a partir de {formatMoney(shop.startingPrice)}</span>}
                  </div>
                  <h3>{shop.name}</h3>
                  <p className="shop-card__location">{shop.city}</p>
                  <p className="shop-card__address">{shop.description ?? shop.address}</p>
                  <div className="shop-card__footer">
                    <span className="muted-copy">{shop.serviceCount} {shop.serviceCount === 1 ? "serviço" : "serviços"}</span>
                    <Link className="text-link" to={`/barbearias/${encodeURIComponent(shop.slug)}`}>
                      Ver e agendar <span aria-hidden="true">→</span>
                    </Link>
                  </div>
                </li>
              ))}
            </ul>
            <div className="pagination" aria-label="Paginação">
              <button className="button button--secondary" disabled={page === 0} onClick={() => update({ pagina: page - 1 })} type="button">Anterior</button>
              <span>Página {page + 1}</span>
              <button className="button button--secondary" disabled={shops.data.length < PAGE_SIZE} onClick={() => update({ pagina: page + 1 })} type="button">Próxima</button>
            </div>
          </>
        )}
      </section>
    </>
  );
}

/** Keyed by the URL query so the draft resets when the search changes elsewhere (back button, "clear"). */
function SearchForm({ initial, onSearch }: { initial: string; onSearch: (query: string) => void }) {
  const [draft, setDraft] = useState(initial);
  return (
    <form className="search-bar" role="search" onSubmit={(event) => { event.preventDefault(); onSearch(draft.trim()); }}>
      <label className="visually-hidden" htmlFor="shop-search">Buscar barbearias</label>
      <input autoComplete="off" id="shop-search" onChange={(event) => setDraft(event.target.value)}
             placeholder="Nome da barbearia ou cidade" value={draft} />
      <button className="button button--primary" type="submit">Buscar</button>
    </form>
  );
}
