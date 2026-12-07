# Backend (Fases 8–10 — `identity`, `catalog`, `sync`, `sharing` e prontidão operacional)

API REST e rotas públicas do FlowGym em **Java 21 + Spring Boot 4.1 + PostgreSQL + Flyway**, com
contrato OpenAPI em [`/api/openapi.yaml`](../api/openapi.yaml). O app Android continua
**offline-first** e funciona sem este servidor.

## Stack implementada
- Java 21 (LTS) · Spring Boot 4.1.3 · Spring Web MVC · Spring Data JPA (`ddl-auto: validate`)
- Spring Security + OAuth2 Resource Server (JWT HS256 e validação OIDC JWKS do Google via Nimbus)
- PostgreSQL 17 · Flyway (`V1` identidade, `V2` catálogo/sync, `V3` compartilhamento) · springdoc-openapi 3.1.1
- Segurança operacional: rate limiting em janela deslizante em memória (`shared.ratelimit`, **ADR-0048** / **ADR-0049**) com resolução direita-para-esquerda de `X-Forwarded-For` restrita a `RATE_LIMIT_TRUSTED_PROXIES` (vazio por padrão = ignora cabeçalho; em produção atrás de proxy reverso, configure o IP ou CIDR do proxy),
  página pública `GET /s/{code}` com escape XSS + CSP rígido e `GET /.well-known/assetlinks.json` configurável
- Testes: JUnit 5, MockMvc, Testcontainers (`postgres:17-alpine`) e verificação automática de contrato OpenAPI
- Build: Maven com Maven Wrapper (`./mvnw`, `.\mvnw.cmd`) — **ADR-0021**

## Módulos
```
backend/src/main/java/io/github/thiagojosetj/gym/
├── shared/       Ids (UUID v7), DomainException, SecurityConfig, OpenApiConfig, ApiExceptionHandler, ratelimit/
├── identity/     contas, login por senha e Google, JWT + refresh tokens rotativos, verificação e reset
├── catalog/      catálogo autoritativo v3 somente leitura (`GET /api/v1/catalog`)
├── sync/         push/pull otimista por agregado JSONB, eventos append-only e retenção de tombstones
└── sharing/      snapshots imutáveis (`POST/GET/DELETE /api/v1/shares`), página `/s/{code}` e `assetlinks.json`
```

## Como rodar os testes e subir localmente

1. **Suíte completa (usa Docker + Testcontainers automaticamente):**
   ```bash
   cd backend
   ./mvnw clean verify
   ```
2. **Subir API + PostgreSQL 17 em um comando com Docker Compose:**
   - Copie [`backend/.env.example`](.env.example) para `.env` (nunca versione `.env`) e defina as
     variáveis obrigatórias: `POSTGRES_PASSWORD`, `AUTH_JWT_SECRET` (mínimo 32 bytes UTF-8) e
     `SHARING_PUBLIC_BASE_URL` (`http://localhost:8080` localmente ou o seu domínio HTTPS em produção).
   - Por padrão, `compose.yaml` **não publica** a porta `5432` do PostgreSQL na máquina host — o
     serviço `api` acessa o banco somente pela rede interna do Compose (**ADR-0049**).
   - Suba os dois serviços:
     ```bash
     cd backend
     docker compose up --build -d
     ```
   - Saúde da API: `http://localhost:8080/actuator/health` (e `http://localhost:8080/.well-known/assetlinks.json`).
   - Em emulador Android na mesma máquina use `http://10.0.2.2:8080`; em celular físico na mesma rede Wi-Fi (em build `debug`, se configurado/túnel HTTPS), aponte para o IP/túnel da máquina.
3. **Subir só o PostgreSQL no Docker e a API via Maven (desenvolvimento):**
   - Crie um `compose.override.yaml` local (não versionado) expondo apenas loopback (`ports: ["127.0.0.1:5432:5432"]`) se precisar acessar o banco pelo host via `psql` ou `spring-boot:run`:
     ```bash
     cd backend
     docker compose up -d postgres
     ./mvnw spring-boot:run
     ```
4. **Atualizar o contrato OpenAPI após mudanças nos endpoints `/api/v1/*`:**
   ```bash
   cd backend
   ./mvnw test -Dtest=OpenApiContractTest -Dflowgym.openapi.update=true
   ```
