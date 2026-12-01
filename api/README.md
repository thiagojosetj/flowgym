# Contrato da API (Fase 8)

Esta pasta contém [`openapi.yaml`](openapi.yaml), o contrato REST gerado automaticamente pelo
backend (`springdoc-openapi`) e validado em toda execução de `./mvnw verify` via
`OpenApiContractTest`.

## Princípios
- Versionamento no caminho: `/api/v1/...`.
- JSON (`application/json`); datas/horas em ISO-8601 UTC; erros no padrão RFC 7807 (`ProblemDetail`).
- **UUIDs gerados pelo cliente** (v7) — criação offline sem colisão.
- Cargas em **gramas** (inteiros), como no banco local.
- Autenticação Bearer JWT (access token curto) + refresh tokens opacos com rotação e detecção de reuso.
- Endpoints de sincronização (`sync`) e compartilhamento (`sharing`) entram nas Fases 9 e 10,
  ampliando este mesmo `openapi.yaml` com revisão por diff.
