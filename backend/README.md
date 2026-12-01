# Backend (Fase 8 — base e módulo `identity`)

API REST do FlowGym em **Java 21 + Spring Boot 4.1 + PostgreSQL + Flyway**, com contrato OpenAPI
em [`/api/openapi.yaml`](../api/openapi.yaml). O app Android continua **offline-first** e funciona sem
este servidor.

## Stack implementada
- Java 21 (LTS) · Spring Boot 4.1.3 · Spring Web MVC · Spring Data JPA (`ddl-auto: validate`)
- Spring Security + OAuth2 Resource Server (JWT HS256 e validação OIDC JWKS do Google via Nimbus)
- PostgreSQL 17 · Flyway (`V1__create_identity_tables.sql`) · springdoc-openapi 3.1.1
- Testes: JUnit 5, MockMvc, Testcontainers (`postgres:17-alpine`) e verificação automática de contrato OpenAPI
- Build: Maven com Maven Wrapper (`./mvnw`, `.\mvnw.cmd`) — ADR-0021

## Módulos
```
backend/src/main/java/io/github/thiagojosetj/gym/
├── shared/       Ids (UUID v7), DomainException, SecurityConfig, OpenApiConfig, ApiExceptionHandler
└── identity/     contas, login por senha e Google, JWT + refresh tokens rotativos, verificação e reset
    ├── web/
    ├── application/
    ├── domain/
    └── persistence/
```

Os módulos de sincronização (`sync`), catálogo autoritativo (`catalog`), treino/rotina/conquistas/corpo
e compartilhamento (`sharing`) entram nas Fases 9 e 10.

## Como rodar os testes e subir localmente

1. **Suíte completa (usa Docker + Testcontainers automaticamente):**
   ```bash
   cd backend
   ./mvnw verify
   ```
2. **Subir localmente com Docker Compose:**
   - Copie [`backend/.env.example`](.env.example) para `.env` (nunca versione `.env`) e preencha
     `AUTH_JWT_SECRET` (mínimo 32 bytes UTF-8) e `DB_*`.
   - Suba o PostgreSQL: `docker compose up -d`.
   - Rode `./mvnw spring-boot:run`.
3. **Atualizar o contrato OpenAPI após mudanças nos endpoints:**
   ```bash
   cd backend
   ./mvnw test -Dtest=OpenApiContractTest -Dflowgym.openapi.update=true
   ```
