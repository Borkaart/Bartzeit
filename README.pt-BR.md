**Português** | [English](README.md)

# Bartzeit

SaaS multi-tenant para barbearias. É composto por um backend Spring Boot 4.1.2 (Java 21, PostgreSQL via JDBC) e um frontend React em `frontend/`.

## Áreas do produto

- **Marketplace público** (`/`): reúne a busca de barbearias, a página de cada barbearia e o agendamento online em etapas.
- **Área do cliente** (`/cliente`): lista os próximos horários e o histórico, permite cancelar até 2 h antes e editar os dados pessoais. A conta de cliente é única e vale em todas as barbearias.
- **Área do barbeiro** (`/barbeiro`): mostra a agenda do dia, permite iniciar, concluir e cancelar atendimentos, exibe os valores do dia e da semana e cadastra bloqueios e folgas.
- **Administração** (`/administracao`):
  - dashboard;
  - agenda do dia por profissional;
  - clientes;
  - serviços;
  - profissionais;
  - equipe e acessos;
  - configurações (horário de funcionamento, intervalo entre horários, visibilidade no marketplace).

## Como executar

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }   # e preencha a conexão PostgreSQL local
.\mvnw.cmd spring-boot:run
cd frontend; npm install; npm run dev
```

Depois de iniciar, acesse `http://localhost:3000`. Detalhes do frontend estão em [frontend/README.md](frontend/README.md). Detalhes de banco, migrations, segurança e endpoints estão em [README.md](README.md).

> As migrations V3 e V4 ainda **não foram aplicadas** em nenhum banco remoto. Revise o SQL, faça backup e teste em staging antes de habilitar o Flyway. O procedimento está descrito no README em inglês.

## Testes

```powershell
.\mvnw.cmd test                                 # backend (H2 em modo PostgreSQL)
cd frontend; npm run lint; npm test; npm run build
```
