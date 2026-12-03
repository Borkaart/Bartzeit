# Bartzeit Frontend

<p align="center">
  <a href="#portugues">Português</a>
  &nbsp;|&nbsp;
  <a href="#english">English</a>
</p>

---

<a id="portugues"></a>

## Português

Frontend em React 19, TypeScript e Vite para a API Spring Boot do Bartzeit. Ele reúne quatro áreas:

| Área | Rotas | Quem usa |
|---|---|---|
| Marketplace público | `/`, `/barbearias/{slug}`, `/barbearias/{slug}/agendar` | Qualquer visitante. Para confirmar o horário, é preciso entrar ou criar conta de cliente. |
| Área do cliente | `/entrar`, `/cliente` | Contas de cliente: próximos horários, cancelamento, histórico com "Agendar de novo" e dados pessoais. |
| Área do barbeiro | `/barbeiro` | Papel `BARBER`, ou dono e recepção vinculados a um perfil de barbeiro. Mostra a agenda do dia, os status do atendimento, a contabilidade do dia e bloqueios/folgas. |
| Administração | `/administracao` e subpáginas `agenda`, `clientes`, `servicos`, `profissionais`, `equipe`, `configuracoes` | O papel `OWNER` vê tudo. O papel `STAFF` (recepção) vê só agenda, clientes, serviços e profissionais. |

Os profissionais entram em `/profissional/entrar`. Uma barbearia nova é cadastrada em `/profissional/cadastro`.

### Requisitos e execução

- Node.js 20.19+ ou 22.12+
- Backend em `http://localhost:8080`

```powershell
.\mvnw.cmd spring-boot:run        # terminal 1, na raiz
cd frontend; npm install; npm run dev   # terminal 2
```

Abra `http://localhost:3000`. Em desenvolvimento, o Vite encaminha `/api` e `/actuator` para `localhost:8080`. Assim o navegador fala com uma única origem, e o cookie de sessão HttpOnly é first-party. Não é preciso configurar `.env`.

Só defina `VITE_API_BASE_URL` quando a API estiver em outra origem. Nesse caso, a origem precisa estar no CORS do backend e o cookie precisa funcionar entre origens. Valores `VITE_*` são públicos: nunca coloque segredos neles.

### Arquitetura

- `src/api/client.ts` faz todas as chamadas HTTP:
  - envia `credentials: "include"` e aplica um timeout de 15 s;
  - busca o token CSRF em `/api/auth/csrf` e o envia em `X-CSRF-TOKEN` em toda escrita;
  - se uma escrita receber 403 por CSRF, renova o token uma vez e tenta de novo.
- `src/api/endpoints.ts` reúne os endpoints, agrupados por área.
- `src/api/errors.ts` traduz os códigos de regra de negócio da API (por exemplo `SLOT_UNAVAILABLE` e `BOOKING_LIMIT_REACHED`) em mensagens em português.
- O estado do servidor fica no TanStack Query.
- A sessão vem de `GET /api/auth/session`, endpoint público que informa se o visitante é anônimo, cliente ou profissional. Os guards de rota estão em `src/auth/guards.tsx`.
- As datas seguem a API: horário local de parede, sem fuso (`2026-12-05T14:30:00`).
- Os gráficos do dashboard são SVG feitos à mão, sem biblioteca. Usam uma única cor de dado (`--chart`), tooltip e tabela acessível.

### Verificações

```powershell
npm run lint
npm test
npm run build
```

> **Windows:** rode os testes a partir de um caminho com a letra do drive em maiúscula (`D:\...`). Com `d:\...` o Vitest 5 carrega dois módulos `vitest` e falha com "failed to find the current suite".

---

<a id="english"></a>

## English

React 19 + TypeScript + Vite frontend for the Bartzeit Spring Boot API. It has four areas:

| Area | Routes | Who |
|---|---|---|
| Public marketplace | `/`, `/barbearias/{slug}`, `/barbearias/{slug}/agendar` | Anyone. Confirming a booking requires signing in or creating a customer account. |
| Customer area | `/entrar`, `/cliente` | Customer accounts: upcoming bookings, cancellation, history with "book again", and profile. |
| Barber area | `/barbeiro` | The `BARBER` role, or an owner or front-desk account linked to a barber profile. Shows the day's agenda, appointment status, the day's earnings, and time blocks. |
| Administration | `/administracao` and subpages `agenda`, `clientes`, `servicos`, `profissionais`, `equipe`, `configuracoes` | The `OWNER` role sees everything. The `STAFF` role (front desk) sees agenda, customers, services, and barbers only. |

Staff sign in at `/profissional/entrar`. A new barbershop is registered at `/profissional/cadastro`.

### Run

```powershell
.\mvnw.cmd spring-boot:run              # terminal 1, repository root
cd frontend; npm install; npm run dev   # terminal 2
```

Open `http://localhost:3000`. In development, Vite proxies `/api` and `/actuator` to `localhost:8080`, so the HttpOnly session cookie is first-party and no `.env` is needed.

Set `VITE_API_BASE_URL` only when the API runs on a different origin. That origin must be in the backend's CORS list, and the session cookie must work cross-origin. `VITE_*` values are public: never put secrets in them.

### Architecture

- `src/api/client.ts` makes every HTTP call:
  - sends `credentials: "include"` and applies a 15 s timeout;
  - gets the CSRF token from `/api/auth/csrf` and sends it in `X-CSRF-TOKEN` on every write;
  - if a write gets a CSRF 403, it refreshes the token once and retries.
- `src/api/endpoints.ts` collects the endpoints, grouped by area.
- `src/api/errors.ts` maps the API's business-rule codes to Portuguese messages.
- Server state lives in TanStack Query.
- The session comes from the public `GET /api/auth/session` endpoint, which reports whether the visitor is anonymous, a customer, or staff. Route guards are in `src/auth/guards.tsx`.
- Date-times follow the API: local wall-clock time with no time zone.
- Dashboard charts are hand-rolled SVG with no chart library. They use a single data colour (`--chart`), a tooltip, and an accessible table.

### Checks

```powershell
npm run lint
npm test
npm run build
```

> **Windows:** run the tests from a path with an uppercase drive letter (`D:\...`). With `d:\...`, Vitest 5 loads two `vitest` module instances and fails with "failed to find the current suite".
