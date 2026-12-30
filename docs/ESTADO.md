# ESTADO — o bastão entre chats

> **Este arquivo é a memória que sobrevive à troca de chat.** Quem assume lê
> [`AGENTS.md`](../AGENTS.md), [`COORDENACAO.md`](COORDENACAO.md) e este arquivo, e continua.
>
> **Atualize-o em todo ponto de parada**, e commite junto com o código. Um `ESTADO.md` velho é pior
> que nenhum: ele faz o chat novo trabalhar com confiança sobre uma informação falsa.
>
> Escreva no passado e em fatos. "Deve funcionar" não vai aqui — vai em "pendente de aparelho".

---

## Atualizado em

**30/12/2026** · por: Coordenador · **Serialização de escritas concorrentes por usuário no backend (Frente 32, `GYM-37`, 4/4 mutações mortas):**
- **`AppUserRepository.lockUserRowForUpdate` (`FOR NO KEY UPDATE`):** serializa escritores concorrentes do mesmo usuário no PostgreSQL sem bloquear os locks `FOR KEY SHARE` adquiridos por inserções filhas em transações `REQUIRES_NEW` (como `ShareLinkWriter`), evitando deadlocks e `25P02`.
- **`SyncService.push` e `SharingService.createShare`:** adquirem o lock por usuário antes de aplicar atualizações/criações otimistas (eliminando *lost updates*, `23505` em criações simultâneas e inversão de `change_log.seq`) e antes de contar a cota `maxActiveSharesPerUser` (Flyway **V3**, `api/openapi.yaml` preservado).
- **`GoogleAccountProvisioner` (`REQUIRES_NEW`) e `AuthService.loginWithGoogle`:** verificação do token Google fora da transação e provisionamento/vinculação em `REQUIRES_NEW` com retry único em `DataIntegrityViolationException`, permitindo logins Google simultâneos de primeiro acesso sem erro `500`.
- **Testes e mutações (4/4 mortas):** expandidos `SyncPayloadHardeningIntegrationTest`, `SharingHardeningIntegrationTest` e `AuthFlowIntegrationTest` contra PostgreSQL 17 real (determinísticos + corridas reais com `CyclicBarrier`/`CountDownLatch`), além do ajuste de construtor em `AuthServiceConcurrencyTest`, somando **96** testes no backend e **900** JVM no Android (`327` `:domain` + `573` `:app`).

*(Entregas anteriores de **30/12/2026**: Concorrência e ciclo de vida em ViewModels restantes, `SharePublishSheet` e `SyncWorker` — `36d420d` (`GYM-36`). Entregas anteriores de **16/12/2026**: Resiliência de concorrência, ciclo de vida e transações no compartilhamento, serviço e ViewModels — `a47ee79` (`GYM-35`). Entregas anteriores de **14/12/2026**: Guardas em compartilhamento e configurações — `e79b3d0` (`GYM-34`), Exportação CSV e configurações — `9e0594e` (`GYM-22`), Descanso em *drop-set* e `RoutineMapper` — `ceef578` (`GYM-23`), Resiliência `SessionMapper`/`TemplateMapper` e paridade no backend — `39e5ff5` (`GYM-24`), Isolamento `SessionDao`/`TemplateDao` e `AchievementRepository` — `a69fe69` (`GYM-25`), Resiliência `RoutineReminderScheduler`/`RoutineRepository` — `ca9f86e` (`GYM-26`), `BodyMeasurementRepository` e `NimbusGoogleIdTokenVerifier` — `ccd59ce` (`GYM-27`), Imutabilidade SQL e validação JWT — `8ebf7fc` (`GYM-28`), Escopo/isolamento de técnicas no `ShareRepository` — `bbc8d73` (`GYM-29`), Isolamento de técnicas no `ExportRepository` e `CatalogSeeder` — `19a14a6` (`GYM-30`), Hidratação estrita de sync e `SecureTokenStore` — `38ef19e` (`GYM-31`), Consumo atômico de tokens e honestidade de nota/PRs — `ce5d5ed` (`GYM-32`), Guarda de duplo envio, rascunhos e notas em ViewModels — `cedd739` (`GYM-33`). Entregas de **11/12/2026**: Transporte HTTP Android — `8472c56` (`GYM-10`), Loop de pull/resync `SyncEngine` — `8a0de93` (`GYM-11`), Restauração de backup e feedback honesto — `3368e31` (`GYM-12`), Mapeamento `4xx`/headers/reps no backend — `061b0df` (`GYM-13`), Clareza de erros `413`/`429` e sessão no compartilhamento — `1e6c387` (`GYM-14`), Hidratação de sync `SyncAggregateCodec` — `49344bf` (`GYM-15`), Mesclagem de contas e logout `AccountRepository`/`SyncDao` — `88709c9` (`GYM-16`), Validação semântica no `UserDataJsonParser` — `78134cb` (`GYM-17`), Negociação bilíngue `Accept-Language` no backend — `ede3754` (`GYM-18`), Parsing remoto e validação de séries compartilhadas Android — `5f980d7` (`GYM-19`), Endurecimento de sync no backend — `38c1962` (`GYM-20`), Cargas assistidas `:domain` e compartilhamento backend — `eff0e1b` (`GYM-21`), Expurgo de tokens e agendador — `4b8827a` (`GYM-8`), Acessibilidade `48dp` + guardrails `:app` — `291ae68` (`GYM-9`). Entregas de **10/12/2026**: Bioimpedância — `2c2ec6a` (`GYM-6`), Endurecimento sharing — `d848247` (`GYM-7`). Entregas de **09/12/2026**: Exportação JSON/CSV — `2e90416`, `values-en` — `dbcbd93`, Proxy/config — `cf0a7ae`, `MigrationOnDeviceTest` `v1..v8 → v9` — `65bda4a`, Docs — `0fe5bc6`, Restauração ADR-0051 — `0732879`, CSV medidas corporais — `7424c06`, `maxPayloadBytes` sync — `d2e0057`. Fechamento `REVISAO_PENDENTE.md` em **07/12/2026**: `af29e4a`..`9b7c462`.)*

## Resumo pronto para atualizar o Jira

| Entrega / Cartão | Status sugerido no Jira | Escopo realizado e prova | Commits |
|---|---|---|---|
| **Fechamento da revisão 05/12 (`REVISAO_PENDENTE.md`)** | **Concluído** | 7/7 achados fechados (`F1`–`F7`), `ADR-0049`, remoção de `flowgym.app` como domínio próprio, 11/11 mutações mortas, 4 achados refutados registrados neste arquivo | `af29e4a`..`9b7c462` |
| **Frente 1 (anterior) — Exportação offline-first (JSON + CSV)** | **Concluído** | Pacote puro `domain.export` (API 28+), `ExportRepository` transacional (Room **v9**), UI **"Seus dados"** em `SettingsFragment` com SAF (`CreateDocument`) e aviso de arquivo sem criptografia; `ADR-0050`, 5/5 mutações mortas | `2e90416` |
| **Frente 2 (anterior) — Localização completa em inglês (`values-en`)** | **Concluído** | `values-en/strings.xml` (`tools:locale="en"`), `StringResourcesParityTest` e `EnglishLocaleSmokeTest` (`en-rUS`); 0 achados de lint (`PluralsCandidate` resolvido), 2/2 mutações mortas | `dbcbd93` |
| **Frente 3a (anterior) — Testes de proxy confiável e config operacional (Backend)** | **Concluído** | `TrustedProxyRateLimitIntegrationTest` (Spring Security + XFF *right-to-left*) e `OperationalConfigTest` (`compose.yaml` sem `5432:5432` + `Dockerfile` non-root); 2/2 mutações mortas | `cf0a7ae` |
| **Frente 3b (anterior) — `MigrationOnDeviceTest` completo (`v1..v8 → v9`)** | **Em validação (aparelho físico)** | Adicionado `v3 → v9` e sementes reais em `v4..v8` (**8** testes de migração / **10** `androidTest`); `:app:assembleDebugAndroidTest` compilado, aguardando Galaxy S24+ | `65bda4a` |
| **Frente 4 (anterior) — Alinhamento de docs e revisão ADR-0028** | **Concluído** | `AGENTS.md` §5, `HANDOVER.md`, `DATABASE.md`, `ARCHITECTURE.md` e `ESTADO.md` alinhados | `0fe5bc6` |
| **Restauração offline-first de backup JSON (`ADR-0051`)** | **Concluído** | `UserDataJsonParser` (RFC 8259), `ExportRepository.importBackupSync` (Room **v9**), prévia SAF (`OpenDocument`) + confirmação não-destrutiva; 5/5 mutações mortas | `0732879` |
| **Exportação CSV de medidas corporais e bioimpedância** | **Concluído** | `BodyMeasurementCsvExporter` (`CsvCells` compartilhado), células vazias em métricas ausentes, gramas + `kg`/`lb`, botão em `SettingsFragment` (`pt-BR`/`en`); 3/3 mutações mortas | `7424c06` |
| **Endurecimento de payloads de sync no backend (`maxPayloadBytes`)** | **Concluído** | `SyncProperties.maxPayloadBytes` (`262144` padrão), rejeição de não-objeto (`400`) e > limite UTF-8 (`413`), `SyncPayloadHardeningIntegrationTest`; 2/2 mutações mortas | `d2e0057` |
| **Gráficos de tendência de bioimpedância (`domain.body` + `BodyWeightFragment`)** | **Concluído (`GYM-6`)** | `BodyChartMetric` (décimos `×10` e gramas), `BodyMetricSeries`, chips por métrica, aviso explícito de omissões e fallback para peso corporal (Room **v9**); 6/6 mutações mortas | `2c2ec6a` |
| **Endurecimento de snapshots e cota de compartilhamento no backend** | **Concluído (`GYM-7`)** | `SharingProperties` (`maxSnapshotBytes` `262144` / `maxActiveSharesPerUser` `100`), rejeição UTF-8 `413 SHARE_PAYLOAD_TOO_LARGE` e cota `429 ACTIVE_SHARE_LIMIT_REACHED`, `SharingHardeningIntegrationTest`; 5/5 mutações mortas | `d848247` |
| **Expurgo seguro de tokens e agendador de manutenção (`AuthTokenPurgeService`)** | **Concluído (`GYM-8`)** | `AuthTokenPurgeService` (preserva famílias com irmão ativo), `MaintenanceScheduler` diário (`TombstonePurgeService` + tokens, Flyway **V3**), `AuthTokenPurgeIntegrationTest`; 5/5 mutações mortas | `4b8827a` |
| **Acessibilidade `48dp` (`item_plan_set`) + guardrails de layout e API 28+ (`:app`)** | **Concluído (`GYM-9`)** | `item_plan_set.xml` em `@dimen/touch_target_min` (`48dp`), `LayoutAccessibilityTest` e `AppApiCompatibilityTest` (Room **v9**); 4/4 mutações mortas | `291ae68` |
| **Endurecimento do transporte HTTP Android (`UrlConnectionHttpTransport`)** | **Concluído (`GYM-10`)** | Teto `8 MiB` por `Content-Length` e stream (`readUtf8Bounded`), debug cleartext restrito a loopback (`isLoopbackHost`) e verificação não-redirect `302` em `FlowGymApiClientTest`; 5/5 mutações mortas | `8472c56` |
| **Endurecimento do loop de *pull* e *resync* no `SyncEngine` Android** | **Concluído (`GYM-11`)** | Rejeita *resync* repetido e snapshot parcial (`fullSnapshot && hasMore`), barra regressão/estagnação de cursor e limita páginas (`DEFAULT_MAX_PULL_PAGES = 200`, Room **v9**); `SyncEngineTest`, 5/5 mutações mortas | `8a0de93` |
| **Endurecimento da restauração de backup offline-first e feedback honesto** | **Concluído (`GYM-12`)** | Deduplica `routine_slot`/`body_metric_value`, isola FKs entre contas locais em `SyncDao`/`ExportRepository` (Room **v9**) e relata `skippedUnresolved` em `SettingsFragment` (`pt-BR`/`en`); 5/5 mutações mortas | `3368e31` |
| **Mapeamento `4xx`, `Referrer-Policy` global e faixa de reps no backend** | **Concluído (`GYM-13`)** | `ApiExceptionHandler` mapeia `400`/`404`/`405`/`406`/`415` sem `500`, `SecurityConfig` emite `Referrer-Policy: no-referrer`, `SharingService` rejeita faixa invertida (Flyway **V3**); `WebHardeningIntegrationTest`, 5/5 mutações mortas | `061b0df` |
| **Clareza de erros `413`/`429` e higiene de sessão no compartilhamento** | **Concluído (`GYM-14`)** | `ShareRepository` limpa `tokenStore` em `401`/`403` no refresh e mapeia `413`/`429`, `SharePublishSheet`/`ShareImportFragment` com mensagens em `pt-BR`/`en` (Room **v9**); 5/5 mutações mortas | `1e6c387` |
| **Endurecimento da hidratação de sync no `SyncAggregateCodec`** | **Concluído (`GYM-15`)** | Protege exercícios entre contas, semeia definições empacotadas, deduplica `dayIndex`/`metricId` e isola eventos no `SyncDao` (Room **v9**); `SyncAggregateCodecTest`, 5/5 mutações mortas | `49344bf` |
| **Endurecimento de mesclagem de contas e *logout* (`AccountRepository` + `SyncDao`)** | **Concluído (`GYM-16`)** | `SyncDao.reassignAllData` evita rotina/meta ativa duplicada, `AccountRepository` preserva `KEY_LOCAL_USER_ID` e salva token após transação (Room **v9**); `AccountRepositoryTest`, 5/5 mutações mortas | `88709c9` |
| **Validação semântica no `UserDataJsonParser` (`:domain`, API 28+)** | **Concluído (`GYM-17`)** | Valida datas ISO (`endsOn >= startsOn`), `ZoneId`, `HH:mm`, `rating` `1..5`, faixas `min <= max` e limites positivos antes do Room (**v9**); `UserDataJsonParserTest`, 5/5 mutações mortas | `78134cb` |
| **Negociação bilíngue `Accept-Language` em HTML público e `429`** | **Concluído (`GYM-18`)** | `PublicLocaleResolver`, `PublicSharePageController` e `PublicEndpointRateLimitFilter` suportam `pt-BR`/`en` com `Vary: Accept-Language` e XSS/CSP intactos (Flyway **V3**); 5/5 mutações mortas | `ede3754` |
| **Endurecimento de parsing remoto e séries compartilhadas (`SharedSetSnapshot`, `ShareJsonCodec`, `FlowGymApiClient`)** | **Concluído (`GYM-19`)** | `SharedSetSnapshot` (`:domain` API 28+) barra negativos/faixa invertida; `ShareJsonCodec.reqString` bloqueia `null`/não-string; `FlowGymApiClient` mapeia respostas malformadas para `502 INVALID_SERVER_RESPONSE` (Room **v9**); 5/5 mutações mortas | `5f980d7` |
| **Endurecimento do motor de sync no backend (`SyncService` + `SyncPushRequest`)** | **Concluído (`GYM-20`)** | Rejeita itens `null` no push (`400`), faz `.trim()` no status `ACTIVE`, barra `deleted=true` e mutação de payload *append-only* (`CONFLICT` canônico), e força `resyncRequired` em `cursor > highWater` (Flyway **V3**); 5/5 mutações mortas | `38c1962` |
| **Cargas assistidas no compartilhamento (`:domain`) + filtro `sourceId`/elementos `null` no backend** | **Concluído (`GYM-21`)** | `SharedSetSnapshot` aceita assistência negativa `[-Weight.MAX_ABS_GRAMS, +Weight.MAX_ABS_GRAMS]`, `ShareSanitizer.hasAnyPlannedWeight` usa `!= 0L`, `SharingService.listMyShares` filtra `sourceId` sem `kind`, e DTOs bloqueiam elementos `null` com `400`; 5/5 mutações mortas | `eff0e1b` |
| **Resiliência de exportação CSV (`:domain.export`) e configurações estritas (`SettingsRepository`)** | **Concluído (`GYM-22`)** | `BodyMeasurementCsvExporter`/`CsvCells` (`:domain` API 28+) omitem `NaN`/`Infinity` sem virar zero e neutralizam fórmulas após espaços/`\n`; `SettingsRepository` valida `0..MAX_REST_SECONDS` e usa `parseStrictBoolean` em som/vibração (Room **v9**); 5/5 mutações mortas | `9e0594e` |
| **Limpeza de descanso em *drop-set* e resiliência `RoutineMapper` / `RoutineReminderWorker`** | **Concluído (`GYM-23`)** | `ActiveSessionRepository.removeSet` limpa descanso pertencente a segmento filho antes da exclusão; `RoutineMapper` protege contra nulos/corrupção e `RoutineReminderWorker` isola falhas sem *crash loop* (Room **v9**); 5/5 mutações mortas | `ceef578` |
| **Resiliência `SessionMapper` / `TemplateMapper` e paridade de carga no backend** | **Concluído (`GYM-24`)** | `SessionMapper`/`TemplateMapper` degradam pesos/faixas de reps corrompidos para `null` (mantendo assistência `±1.000.000 g`) e `SharingService.sanitizeTemplate` rejeita `> ±1.000.000 g` com `400 INVALID_SHARE_PAYLOAD` (Room **v9** / Flyway **V3**); 5/5 mutações mortas | `39e5ff5` |
| **Isolamento multiusuário em `SessionDao`/`TemplateDao` e resiliência `AchievementRepository`** | **Concluído (`GYM-25`)** | `SessionDao` (`softDeleteSession` com `COMPLETED` + `owner`, `rateSession`, `noteSession`) e `TemplateDao` (`softDelete`, `setArchived`, `touch`) filtram `CURRENT_USER_ID_SQL`; `AchievementRepository` isola rotina ativa corrompida (Room **v9**); 7/7 mutações mortas | `a69fe69` |
| **Resiliência contra rotinas corrompidas em `RoutineReminderScheduler`, `RoutineRepository` e `RoutineMapper`** | **Concluído (`GYM-26`)** | `RoutineMapper.toRoutine` guarda `anchorDate == null`, `RoutineReminderScheduler.refreshSync` cancela trabalho obsoleto sem derrubar `finish`/`delete`, e `RoutineRepository` preserva meta/consistência na Home e rotinas válidas na lista (Room **v9**); 5/5 mutações mortas | `ca9f86e` |
| **Resiliência em `BodyMeasurementRepository` e endurecimento OIDC no `NimbusGoogleIdTokenVerifier`** | **Concluído (`GYM-27`)** | `BodyMeasurementRepository.toHistory` pula linhas corrompidas preservando medições válidas (Room **v9**); `NimbusGoogleIdTokenVerifier` exige `exp` e valida tipos de *claims* sem `ClassCastException` (Flyway **V3**); 5/5 mutações mortas | `ccd59ce` |
| **Imutabilidade do histórico em SQL (`SessionDao`/`ActiveSessionRepository`) e validação JWT (`SecurityConfig`)** | **Concluído (`GYM-28`)** | `SessionDao`/`ActiveSessionRepository` exigem `:sessionId` e `ACTIVE` + `MINE_SQL` em escritas de séries/exercícios (Room **v9**); `SecurityConfig.jwtDecoder` exige `exp != null` e `sub` UUID válido sem `500` (Flyway **V3**); 6/6 mutações mortas | `8ebf7fc` |
| **Escopo/isolamento de técnicas e saneamento de publicação no `ShareRepository`** | **Concluído (`GYM-29`)** | `ShareRepository` resolve técnicas por `(TechniqueScope, code)` e `ownerUserId`, valida `groupPosition`, e sanitiza séries corrompidas antes de publicar (Room **v9**); 5/5 mutações mortas | `bbc8d73` |
| **Isolamento de técnicas no `ExportRepository` e resiliência no `CatalogSeeder`/`SyncEngine`** | **Concluído (`GYM-30`)** | `ExportRepository` resolve técnicas ativas por `(TechniqueScope, code)` e `ownerUserId`, contabiliza não resolvidas e preserva `isPrimary`; `CatalogSeeder`/`SyncEngine` recuperam `catalog_version` corrompida, tratam `JSONObject.NULL` e validam enums/equipamentos (Room **v9**); 7/7 mutações mortas | `19a14a6` |
| **Hidratação estrita de sync (`SyncAggregateCodec`/`SyncEngine`) e `SecureTokenStore` limitado** | **Concluído (`GYM-31`)** | `optNullableLong`/`optNullableInt` e `parseEnum` rejeitam payloads malformados com `JSONException` + *rollback* em `SyncEngine`, `applyTemplateFromServer`/`applySessionFromServer` isolam exercícios/séries entre contas (Room **v9**), e `SecureTokenStore` aplica teto `64 KiB`, `Files.move` e limpeza de `.tmp`; 7/7 mutações mortas | `38ef19e` |
| **Consumo atômico de tokens (`backend`) e honestidade de nota/PRs (`android-app`)** | **Concluído (`GYM-32`)** | `AuthService` aplica `UPDATE ... WHERE ... IS NULL` atômico em refresh/verify-email/password-reset com revogação de família em corrida (Flyway **V3**); `HistoryRepository` saneia `rating` fora de `1..5` e `PersonalRecordDao.countByExercise` exclui sessões removidas (Room **v9**); 6/6 mutações mortas | `ce5d5ed` |
| **Guarda de duplo envio, rascunhos e notas em ViewModels (`:app`)** | **Concluído (`GYM-33`)** | `ActiveSessionViewModel` preserva `drafts` em erro e protege `finish`/`discard`; `RoutineEditorViewModel` bloqueia reentrada/`loadFailed`; `SessionDetailViewModel.rate` valida `1..5` e evita escrita repetida; `TemplateEditorViewModel` guarda `room >= 0` (Room **v9**); 6/6 mutações mortas | `cedd739` |
| **Guardas contra respostas obsoletas, reentrada e `429` em compartilhamento/configurações (`:app`)** | **Concluído (`GYM-34`)** | `ShareImportViewModel` aplica `lookupGeneration` e `importCompleted`; `MySharesViewModel` aplica `loadGeneration` e preserva `activeRevokingId`; `MySharesFragment` mapeia `RATE_LIMITED`; `SettingsViewModel` guarda `accountBusy`/`dataBusy` (Room **v9**); 8/8 mutações mortas | `e79b3d0` |
| **Resiliência de concorrência, ciclo de vida e transações (`backend` + `:app`)** | **Concluído (`GYM-35`)** | `ShareLinkWriter` (`REQUIRES_NEW`), novo UUID por tentativa e `groups` contíguos `0..N-1` (`SharingService`, Flyway **V3**); `ActiveWorkoutService` (`pendingAction`, `alertedRestEndsAtMs`, `destroyed`); `BodyWeightViewModel`/`HomeViewModel`/`TemplateListViewModel` (`mutating`/`actionBusy`/`previewGeneration`, Room **v9**); bump AndroidX `core`/`coordinatorlayout`/`fragment`; 11/11 mutações mortas | `a47ee79` |
| **Concorrência e ciclo de vida em ViewModels restantes, `SharePublishSheet` e `SyncWorker` (`:app`)** | **Concluído (`GYM-36`)** | `RoutineListViewModel` (`actionBusy`), `ExerciseDetailViewModel` (`loadGeneration`/`deleting`/`deleted`), `HistoryListViewModel` (`deleting`), `SharePublishSheet` (`busy`/`shareGeneration`), `SyncWorker` (`catch RuntimeException`, Room **v9**); bump `androidx.activity` `1.13.1`; 7/7 mutações mortas | `36d420d` |
| **Serialização de escritas concorrentes por usuário no backend (`SyncService`, `SharingService`, `AuthService`)** | **Concluído (`GYM-37`)** | `AppUserRepository.lockUserRowForUpdate` (`FOR NO KEY UPDATE`), lock por usuário em `SyncService.push` e `SharingService.createShare` (compatível com `REQUIRES_NEW`), e `GoogleAccountProvisioner` (`REQUIRES_NEW`) + retry único em `AuthService.loginWithGoogle` (Flyway **V3**); 4/4 mutações mortas | *(este commit)* |
| **Validação física no Galaxy S24+ + Keystore Release** | **A fazer (dono / aparelho)** | Backup WAL 3 arquivos, `connectedDebugAndroidTest` (**10/10**), migrações **v5→v9**, primeiro boot APK release (R8), checklist `DEVICE_TESTING.md` §4.1–§4.11 e keystore/secrets CI (`DEVICE_SETUP.md`) | — |

## Onde estamos

| | |
|---|---|
| **Branch** | `claude/determined-mccarthy-u3ttk4`, **à frente de `main` (`575d9d3`)** com v5..v9, Fase 8 (`backend/` V1), **Fase 9 — Sync** (V2), **Fase 10 — Compartilhamento** (V3), correções da revisão de 05/12/2026 e entregas de 09–30/12/2026 |
| **PR** | **nenhum aberto.** O [#1](https://github.com/thiagojosetj/flowgym/pull/1) foi mesclado em 29/11/2026 (`d50e3fd`) e o [#2](https://github.com/thiagojosetj/flowgym/pull/2) em 30/11/2026 (`575d9d3`) — ambos **merge commit**, para preservar os corpos dos commits |
| **`main`** | carrega o projeto inteiro até a v4, inclusive `AGENTS.md` e os docs. Trabalhe na branch; **nunca empurre para a `main`** |
| **Portão Android** | **900 testes JVM** (**573** `:app` em 89 arquivos + **327** `:domain` em 52 arquivos), **0 falhas**, **0 erros**, **0 ignorados**, lint com **zero achados bloqueantes** no `lint-results-debug.xml` / `.sarif` (apenas 3 avisos `AndroidGradlePluginVersion`, a régua do `AGENTS.md` §3), `assembleRelease` OK (`4.718.046 bytes`), `assembleDebugAndroidTest` OK (**10** testes instrumentados) |
| **Portão Backend** | `cd backend && ./mvnw clean verify`: **96 testes** (unitários + PostgreSQL 17 via Testcontainers + `OpenApiContractTest` + proxy confiável + configuração operacional + endurecimento/serialização sync e payload + cota/tamanho/filtro/retry `REQUIRES_NEW`/lock por usuário e `groups` de compartilhamento + expurgo de tokens + mapeamento `4xx`/headers web + `Accept-Language` público + verificador OIDC Google + validação JWT `exp`/`sub` + concorrência atômica de tokens e login Google `REQUIRES_NEW`), **0 falhas**, **0 erros**, **0 ignorados**, zero avisos de compilação/depreciação, jar Spring Boot empacotado |
| **Banco Android / Backend** | Android versão **9** (`9.json`) · Backend PostgreSQL Flyway **V3** |
| **Último ADR** | **ADR-0051** (Restauração offline-first de backup JSON via Storage Access Framework com mesclagem não-destrutiva) |
| **Quem desenvolve** | o Coordenador e seu time (este arquivo). O **Claude** entrou como **revisor** (`CLAUDE.md`) |

## O que está pronto e provado

Fases 0 a 4 inteiras, Fase 5 em tudo que não toca no banco, **exercícios personalizados do
usuário (LIB-06)** + **proteção do `CatalogSeeder`**, **unidade de carga configurável (`kg` / `lb`,
PRODUCT_SPEC §16)**, **pré-preenchimento pela sessão anterior configurável (`ACT-03`, §4.3 e §16)**,
**catálogo de exercícios v3 (81 exercícios)** e **engine da Fase 6 no `:domain` (`domain.routine`)**
em 29/11/2026:

- Criação, edição, visualização com selo "Personalizado", busca por apelidos e exclusão lógica
  (preservando vínculos em `exercise_muscle`/`exercise_equipment` para templates, snapshots de
  histórico e estatísticas por músculo PRG-04), tudo em JVM/Robolectric sem migração (v4).
- `CatalogSeederTest` prova que re-seed com catálogo mais novo mantém exercícios e técnicas do
  usuário ativos, visíveis e com seus vínculos intactos (todas as 4 guardas `WHERE owner_user_id IS NULL`
  de `CatalogDao` matam mutação).
- Unidade de carga configurável (`kg` / `lb`) persistida em `user_setting` (`weight_unit`, fallback
  seguro para `KILOGRAM`), seletor em `SettingsFragment` e conversão aplicada nos 7 pontos antes
  fixos em `KILOGRAM`, mantendo gramas no banco e nas comparações (ADR-0008). 13/13 mutações mortas.
- Pré-preenchimento pela sessão anterior configurável (`prefill_from_previous` em `user_setting`,
  ligado de fábrica, parsing estrito com fallback para `true`, switch em `SettingsFragment`, e
  respeitado nas sugestões e na confirmação de séries sem inventar número em faixas planejadas).
  9/9 mutações mortas.
- Expansão do catálogo `catalog.json` v2 → v3 (55 → 81 exercícios autorais em pt-BR com UUIDs e
  códigos únicos), `CatalogSeeder.BUNDLED_VERSION = 3`, `tools/exercise_art_prompts.py` atualizado e
  `docs/EXERCISE_ART.md` regenerado (81 prompts), mantendo exercícios personalizados após re-seed
  v2 → v3 e tipos sem carga em `TOTAL` × 1. 6/6 mutações mortas (incluindo guarda de paridade de
  versão no `CatalogSeeder`).
- **Engine pura da Fase 6 no `:domain`** (`io.github.thiagojosetj.gym.domain.routine`, **ADR-0043**):
  rotina semanal fixa (`ROU-01`) e ciclo de N dias (`ROU-02`), eventos *append-only*
  `SHIFT`/`SKIP`/`SUBSTITUTE` com prévia antes/depois sem reescrever o passado, resumo do próximo
  treino (`ROU-03`), separação entre `ConsistencyMetrics` e `AdherenceMetrics` (sem inventar `%`
  quando há zero dias decididos), metas semanais (`WeeklyGoalProgress`, `ROU-05`) e política de
  lembretes (`RoutineReminderPolicy`, `ROU-04`), compatível com API 28+. 18/18 mutações mortas.
- **Migração v5 e Peso Corporal (`PRG-05`, 30/11/2026):** banco na versão **5**
  (`body_metric_definition`, `body_measurement`, `body_metric_value`, semente de `body_weight` em
  `unit = "g"`, `MigrationTest` v1→v5 e `SchemaTest` verdes; `MigrationOnDeviceTest` atualizado
  para v5 aguardando execução em aparelho), módulo `:domain` (`domain.body`, API 28+), repositório
  concreto com isolamento por usuário e `SyncStatus.PENDING`, entrada `"Peso corporal"` na toolbar
  de Progresso (`menu_progress`, sem ícone), `BodyWeightFragment` + `BodyWeightEntrySheet` com
  gráfico em `Canvas` (`SessionChartView`), variação neutra (linha de base sem delta contra zero na
  1ª medição), janela `ProgressWindow` com aviso explícito, conversão `kg`/`lb` e seletor de datas
  via `PickedDays`. **15/15 mutações mortas.**
- **Migração v6 e Histórico de Recordes (`personal_record`, `PRODUCT_SPEC` §10, 30/11/2026):** banco
  na versão **6** (`personal_record` com FKs `exercise` `NO ACTION`, `workout_session` `CASCADE` e
  `set_log` `SET NULL`, `load_basis` por marco, `MigrationTest` v1→v6, `SessionRecoveryTest` e
  `MigrationOnDeviceTest` atualizado para v6), cálculo único em `domain.progress.PersonalRecordHistory`
  (API 28+, etapas concluídas de drop-set em `MAX_WEIGHT`, `is_baseline` na 1ª ocorrência, empate
  excluído, chave `(gramas, loadBasis)` para `MAX_REPS_AT_WEIGHT`), backfill único para sessões
  pré-v6 (`app_metadata.pr_history_version`), gravação na finalização (`ActiveSessionRepository.finish`),
  recálculo atômico na exclusão lógica de sessão (`HistoryRepository.delete`), histórico cronológico
  em `ExerciseProgressFragment` (mais recentes primeiro, limite 10 com expandir/recolher, fora da
  janela `ProgressWindow`), celebração apenas de superações reais no resumo ao finalizar e cartão +
  selo `"PR"` em `SessionDetailFragment` preservando `/halter` e `kg`/`lb`. **15/15 mutações mortas.**
- **Etapa 2a da Fase 6 — Persistência v7, Repositórios e WorkManager (`ADR-0044`, 30/11/2026):**
  banco na versão **7** (`routine`, `routine_slot` com índice único e cascade, `routine_adjustment`
  *append-only* com `SET NULL` em sessão, `goal` e colunas `workout_session.routine_id/.routine_date`;
  `MigrationTest` v1→v7, `SchemaTest`, `SessionRecoveryTest` e `MigrationOnDeviceTest` atualizado até
  v7), `GoalKind` no `:domain`, repositórios concretos (`RoutineRepository` com leitura atômica única
  de `HomeDashboard` e transações `advanceAndStart`/`substituteAndStart`, e `GoalRepository`), e
  agendamento via `androidx.work:work-runtime:2.12.0` (`RoutineReminderScheduler` +
  `RoutineReminderWorker`, testado com `WorkManagerTestInitHelper` e `TestWorkerBuilder`). Custo
  medido no APK release: `+240.767 bytes` (~`+235 KB`). **14/14 mutações mortas.**

- **Etapa 2b da Fase 6 — Telas e Fluxos de UI (`ROU-01`..`ROU-05`, 30/11/2026):**
  `RoutineListFragment`/`RoutineListAdapter` (`ListDiffing.config` em `diskIO`, confirmação de
  exclusão), `RoutineEditorFragment`/`RoutineEditorViewModel` (semanal fixa e cíclica 1..30 dias,
  `PickedDays` UTC no seletor de âncora, lembrete liga/desliga + horário `HH:mm` + antecedência e
  ativação), e `HomeFragment`/`HomeViewModel` (`refreshIfDayChanged()` na virada de dia, cartão
  **"Próximo treino"** com prévia antes/depois obrigatória via `SchedulePreviewFormatter` para
  adiantar/remarcar/pular/substituir e escolha explícita entre substituir ou treino extra,
  separação **Consistência × Aderência** sem inventar `0%` com zero dias decididos, e **Meta
  semanal** `1..14`). Corrigido também empate de `created_at` no mesmo milissegundo em
  `RoutineRepository` (`nextEventMillis`, `recordShift`/`recordSkip`) e resolução do nome do treino
  substituído (`plannedWorkoutName`). Testado ponta a ponta em `RoutineAndGoalFlowTest` (5/5
  verdes). **12/12 mutações mortas.**

- **Fila de achados da revisão encerrada (29/11/2026):**
  - **F6 (`ActiveSessionViewModel`):** `WeightUnitFlowTest.switchingUnitWithUnconfirmedWeightDraftPreservesTypedGrams`
    garante que trocar a unidade de `kg` para `lb` com rascunho em aberto persiste os gramas na
    unidade digitada (`lastWeightUnit` -> `100_000 g`), matando a mutação `flushAllDrafts(nextUnit)`.
  - **F5 (`AGENTS.md` §10):** redação corrigida para exigir zero achados no `lint-results-debug.xml`
    exceto `AndroidGradlePluginVersion` (régua da §3 e CI).
  - **F3 (`ExerciseDetailFragment:133`):** `CustomExerciseFlowTest.systemExerciseDoesNotOfferEditOrDelete`
    agora verifica também que `action_delete` fica oculto para exercícios do sistema, matando
    `delete.setVisible(true)`.
  - **F4 (`CustomExerciseDraft:81`):** `CustomExerciseDraftTest.existingDraftRemovesPrimaryOverlapFromSecondaryMuscles`
    prova a disjunção entre músculos principais e secundários no construtor, matando a remoção de
    `subtract(...)`.

- **Correções da 1ª execução em aparelho real (Galaxy S24+ / SM-S926B, API 37, 29/11/2026):**
  Os 4 testes de `:app:connectedDebugAndroidTest` falharam na primeira rodada por 3 defeitos nos
  próprios testes/classpath (invisíveis na JVM), nenhum no app:
  - **F8 (`app/build.gradle.kts`):** `lifecycle-viewmodel-savedstate` puxava
    `kotlinx-serialization-core:1.7.3` no runtime do app e a *consistent resolution* do AGP
    rebaixava o runtime do `androidTest`, quebrando o `SchemaBundle` do `room-testing:2.8.5`
    (`AbstractMethodError: GeneratedSerializer.typeParametersSerializers()`) antes de qualquer
    migração rodar. Alinhado para `1.8.1` via `resolutionStrategy.eachDependency`.
  - **F9 (`ActiveWorkoutDeviceTest`):** `await(withText(TEMPLATE))` após salvar casava com o
    `name_input` ainda aberto no editor; corrigido para esperar vistas exclusivas da lista
    (`fab_new` + `"1 exercício · 3 séries"`), além de desambiguar `sessionRow(1, ...)` na tela alta,
    aguardar diálogos/popBackStack na limpeza e manter `hasOngoingNotification()`.
  - **F10 (`DeviceSmokeTest`):** esperar `"Supino reto com barra"` na biblioteca sem filtro falhava
    com o catálogo v3 (81 exercícios em ordem alfabética; `RecyclerView` só infla o topo visível).
    Corrigido para verificar o seeding pelo `result_count` (`containsString("exercícios")`) e usar
    a mesma espera pós-salvamento de F9.
  - **F11 (`app/build.gradle.kts`, achado contra a correção de F8, 30/11/2026):** a correção usava
    `configurations.configureEach`, que também alcançava o `releaseRuntimeClasspath` — o **app
    publicado** levava a biblioteca subida para `1.8.1` por um motivo que só existe no teste, e sem
    ADR. Reduzido para `configurations.matching { it.name.contains("AndroidTest") }`; confirmado por
    `dependencyInsight` que o `releaseRuntimeClasspath` resolve **1.7.3** e o
    `debugAndroidTestRuntimeClasspath` resolve **1.8.1**.
  - **Resolvido na 2ª execução (29/11/2026):** 3 dos 4 testes passaram no Galaxy S24+ (`MigrationOnDeviceTest`
    nos 2 casos e `ActiveWorkoutDeviceTest` incluindo `hasOngoingNotification()`). O 4º
    (`DeviceSmokeTest`) falhou por **timing do teclado real** entre o `button_apply` de
    `ExercisePlanSheet` e `action_save` (defeito do teste, não do app — validado à mão). A espera
    do teste foi corrigida em código (`awaitMainWindowReady` + `awaitClick` + `awaitInDialog` +
    `scrollIntoView` compatível com `NestedScrollView`) e **aguarda reexecução no aparelho** para
    fechar 4/4 verdes.

O detalhe item por item, com todas as mutações e pendências de aparelho, está no
[`ROADMAP.md`](ROADMAP.md). Não copie para cá: lá é a fonte.

## Em andamento agora

**Fase 10 — Compartilhamento concluída em código / JVM + PostgreSQL via Testcontainers (02/12/2026, ADR-0047):**
- **Etapa 1 (`3844d61`):** registro da **ADR-0047** e criação do módulo puro `:domain.sharing` compatível com API 28+ (`ShareKind`, `ShareLinkParser`, `ShareSanitizer`, `ShareImportPlanner`, snapshots e `QrCodeMatrix` ISO/IEC 18004 puro em Java com **0 dependências novas**). **6/6 mutações mortas.**
- **Etapa 2 (`b3fb54a`):** backend Flyway **V3** (`V3__create_sharing_tables.sql`, tabela `share_link`), módulo `sharing` (`ShareController`, `SharingService`, `ShareCodeGenerator`, `ShareLinkEntity`), endpoints `POST/GET/DELETE /api/v1/shares` + resolução pública `GET /api/v1/shares/{codeOrToken}` (`404`/`410 Gone`), contrato [`api/openapi.yaml`](../api/openapi.yaml) e `SharingIntegrationTest` contra PostgreSQL 17 (Testcontainers). **6/6 mutações mortas.**
- **Etapa 3 (`4796d88`):** `ShareJsonCodec`, métodos em `FlowGymApiClient`, `ShareRepository` mantendo Room **v9**, `AppContainer.sharing` e `ShareRepositoryTest` (cópia independente com `TemplateOrigin.IMPORTED`, `SyncStatus.PENDING`, criação de exercícios personalizados ausentes e rotina importada inativa). **5/5 mutações mortas.**
- **Etapa 4 (`14bbbc6`, ajustada pela ADR-0049):** `QrCodeView`, `SharePublishSheet` (cargas e observações desligadas por padrão, QR, cópia, `Intent.ACTION_SEND`, revogação), `ShareImportFragment` / `ShareImportViewModel`, deep link `flowgym://share/...` (o filtro HTTPS foi removido até haver domínio próprio pela ADR-0049), entradas em `TemplateListFragment` e `RoutineListFragment`/`RoutineListAdapter` (oculto em treinos arquivados), `QrCodeRenderTest` e `ShareFlowTest`. **4/4 mutações mortas** (total na Fase 10: **21/21 mutações mortas**).
- **Hardening pós-Fase 10 (02/12/2026):**
  - Verificação revelou que `domain.technique.TechniqueCatalog` já usava `Collections.unmodifiableList(new ArrayList<>(...))` — a ocorrência de `List.copyOf` era apenas um comentário explicando a proibição (falso positivo corrigido nos docs).
  - Adicionado `DomainApiCompatibilityTest` no `:domain` para barrar automaticamente imports `android`/`androidx` e APIs indisponíveis na API 28–33 (`List.of/copyOf`, `Map.of/copyOf/entry`, `Set.of/copyOf`, `String.isBlank/strip/...`, `Local*.ofInstant`, `Collectors.toUnmodifiable*`, `Stream.toList()`, `Optional.isEmpty()`, `Objects.check*`), ignorando comentários e literais (**3/3 mutações mortas**).
  - Removido aviso de API depreciada em `SharingIntegrationTest` (`JsonNode.asText()` → `asString()`, zero avisos no `mvnw clean test-compile`).

- **Prontidão operacional do Backend (02/12/2026, ADR-0048):**
  - `backend/Dockerfile` multi-stage (`eclipse-temurin:21-jdk-alpine` → `21-jre-alpine`, usuário não-root `flowgym`, `HEALTHCHECK` em `/actuator/health`) + `backend/.dockerignore` + `backend/compose.yaml` (`postgres:17-alpine` + `api`) + `backend/.env.example`.
  - `PublicSharePageController` (`GET /s/{code}` HTML escapado via `HtmlUtils.htmlEscape`, headers CSP/`nosniff`/`no-referrer`/`no-store`, `200`/`404`/`410 Gone`, botão `flowgym://share/{code}` sem expor token opaco) e `WellKnownController` (`GET /.well-known/assetlinks.json` via `APP_LINKS_*`).
  - `shared.ratelimit` (`PublicRateLimiter` em janela deslizante com `Clock` + `PublicEndpointRateLimitFilter` no `SecurityFilterChain`, `20 req/60s` em `POST /api/v1/auth/*` e `60 req/60s` em `GET /api/v1/shares/{codeOrToken}` e `GET /s/{code}`, anti-spoofing de `X-Forwarded-For` por padrão). **6/6 mutações mortas.**

- **Gestão de links compartilhados no Android (02/12/2026):** `ShareLinkStatus` (`ACTIVE`/`EXPIRED`/`REVOKED`) no `:domain`, `ShareRepository.listAllMyShares` mantendo Room **v9**, `MySharesViewModel`, `MySharesAdapter`, `MySharesFragment`, `MySharesFlowTest` (estados ativos/expirados/revogados/offline/não autenticado/vazio, cópia e revogação confirmada) e entradas via `SettingsFragment` (oculto quando deslogado), `TemplateListFragment` e `RoutineListFragment` (`SafeNavigation`). **6/6 mutações mortas.**
- **Revisão adversarial pós-Frentes 1–3 (02/12/2026, ADR-0028):**
  - *Achados corrigidos:* (1) condição de corrida teórica entre `computeIfAbsent` e `evictExpiredAndOverflow` em `PublicRateLimiter`, resolvida com `ConcurrentHashMap.compute` e `computeIfPresent` atômicos; (2) `DiffUtilEquals` apontado pelo lint em `MySharesAdapter` (`Objects.equals(a.status, b.status)`); (3) sobreposição da `Snackbar` sobre `btn_account_logout` em `AccountFlowTest` após inserção de `btn_account_shared_links` (`scrollTo(version)` alinhado ao caso irmã do mesmo arquivo).
  - *Suspeitas refutadas:* zero chamadas API 30+ nos novos arquivos de `:app` (`ui/sharing/*.java`), zero alterações nos schemas Room (`1..9`) ou contrato OpenAPI (`@Hidden` em rotas HTML/`.well-known`), e retenção confirmada de `MySharesFragment`/`MySharesViewModel` em `mapping.txt`.

## Próximo passo recomendado

1. **No dono (aparelho físico — Galaxy S24+ / SM-S926B, pendente de execução):** seguir [`DEVICE_TESTING.md`](DEVICE_TESTING.md) — `./gradlew :app:connectedDebugAndroidTest` (**10 testes** até **v9**; **as migrações v5 a v9 nunca rodaram contra um banco real em aparelho**, o último uso foi em 29/11 na v4), backup WAL de 3 arquivos antes de atualizar dados reais, primeiro boot do APK **release (R8)** e roteiro manual §4.1–§4.11 (definindo `POSTGRES_PASSWORD`, `AUTH_JWT_SECRET` e `SHARING_PUBLIC_BASE_URL` no `backend/.env` antes de `docker compose up --build -d` para §4.8 e §4.9).
2. **Pendências de dono / externas:** keystore de release + secrets no CI ([`DEVICE_SETUP.md`](DEVICE_SETUP.md)) e revisão de licença/produção das ilustrações dos 81 exercícios ([`EXERCISE_ART.md`](EXERCISE_ART.md)).
3. **Quando o dono quiser revisar e abrir PR:** todas as Fases 0–11, Frentes 1–4, achados de 05/12/2026 e endurecimentos de 09–11/12/2026 estão concluídos e verdes nos dois portões; branch `claude/determined-mccarthy-u3ttk4` aguarda validação em aparelho e decisão do dono sobre PR para `main`.

## Verificado em aparelho — 29/11/2026 (o que mudou de verdade)

Galaxy S24+ (SM-S926B), **API 37**. Detalhe item a item no `ROADMAP`, seção "Verificado em
APARELHO". O essencial:

- **A migração v5 está DESTRAVADA.** `MigrationOnDeviceTest` passou nos dois casos (v1→v4 e
  v2→v4) no SQLite real do aparelho. Saem da fila: **PRG-05** (peso corporal), o **histórico de
  recordes** da §10 e as **telas da Fase 6** — a engine do `domain.routine` já está pronta e
  testada esperando as tabelas.
- **O serviço `health` e a notificação persistente funcionam na API 37.** Pendência aberta desde
  a Fase 3, a mais crítica do projeto, fechada.
- `DeviceSmokeTest` teve a espera de foco e teclado real corrigida em código e **aguarda
  reexecução no aparelho** para fechar os 4/4 verdes.

**Nunca leia o `gym.db` sozinho.** `force-stop` não consolida o WAL; backup e inspeção são os
**três** arquivos. E `connectedAndroidTest` **desinstala o app e apaga o banco** — rode-o antes de
qualquer teste com dados reais, nunca depois. As duas coisas estão no `DEVICE_TESTING.md`.

## Bloqueado, e em quem

**No dono** (nenhum agente consegue; não marque como feito):

1. Criar a keystore de release e os 4 secrets do GitHub ([`DEVICE_SETUP.md`](DEVICE_SETUP.md)).
2. Abrir o APK release (R8) pela primeira vez.
3. Conferir com fonte ampliada e com TalkBack.
4. ~~Revisar e mesclar o PR #1.~~ **Feito em 29/11/2026** (`d50e3fd`).
5. ~~Rodar [`DEVICE_TESTING.md`](DEVICE_TESTING.md) desde o passo 0 — em especial a migração
   v3 → v4 com dados reais.~~ **Feito em 29/11/2026**, com backup de 397 KB antes.
6. ~~Revisar e mesclar o PR #2.~~ **Feito em 30/11/2026** (`575d9d3`).

**Na fila das próximas evoluções de esquema (v10+ / Flyway V4+):**

- Quando necessários em fases futuras no Android/Backend: parâmetros opcionais por técnica
  (`technique_params`) e mídia de exercício (`exercise_media`) — compartilhamento entrou sem
  migração no Android (mantido em **v9**) com **Flyway V3** (`share_link`) no backend.

*(**PRG-05 peso corporal** entrou na **v5**, **histórico de recordes `personal_record`** entrou na
**v6**, **rotinas, metas e vínculo de sessão** entraram na **v7**, **técnicas de exercício
`PIR`/`PIV` + tabelas da Fase 7** entraram na **v8** em 30/11/2026, e **`sync_state`, `sync_conflict`
e `sync_status` em eventos append-only** entraram na **v9** em 01/12/2026; **Flyway V3 `share_link`** entrou em 02/12/2026 mantendo Room em **v9**.)*

## Decisões deste chat que ainda não estão em ADR

Nenhuma. As decisões estruturais de exportação e restauração offline-first estão registradas nas **ADR-0050** e **ADR-0051** (`docs/DECISIONS.md`).

## Achados refutados — revisão de 05/12/2026 (ADR-0028)

Registro obrigatório preservado da revisão do Claude de 05/12/2026 sobre `fe4c12e` (achado derrubado não desaparece):

1. **"As regras de backup vazam o cofre de credenciais."** `data_extraction_rules.xml` inclui
   `sharedpref` inteiro, e o ADR-0024 é anterior à Fase 9 — esperava-se achar os tokens no backup, e
   com eles o bug clássico de `EncryptedSharedPreferences` restaurado sem a chave do Keystore.
   **Refutado:** `SecureTokenStore.java:114` guarda o arquivo em `getNoBackupFilesDir()`, com chave
   AES-256-GCM presa ao `AndroidKeyStore`. É a implementação correta, e melhor do que a maioria dos
   apps em produção faz.
2. **"Classes de teste não estão rodando."** 61 classes com `@Test` no fonte, 61 com XML de
   resultado, diferença vazia. **Refutado.**
3. **"Os números de portão do `ESTADO.md` não reproduzem (378 vs 465 no `:app`)."** **Refutado, e o
   erro era de medição do revisor:** leu o diretório de resultados enquanto o portão ainda estava
   escrevendo. Na contagem final daquele commit: 465 `:app` + 304 `:domain` = **769**, exatamente o
   que o `ESTADO.md` afirmava.
4. **"A página pública não tem CSP."** **Refutado:** `PublicSharePageController` envia
   `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer` e
   `Cache-Control: no-store`. O grep anterior havia truncado a saída.

## Decidido pelo dono em 29/11/2026 e 01/12/2026

- **01/12/2026 — Seguir com as próximas fases de código (Fase 8 em diante) sem aguardar os testes no
  aparelho físico:** itens de aparelho seguem explicitamente pendentes em [`ROADMAP.md`](ROADMAP.md)
  e [`DEVICE_TESTING.md`](DEVICE_TESTING.md), nunca marcados como concluídos.

- **§18 Q2 — pular um slot quebra a sequência de aderência: SIM.** Remarcar (`SHIFT`) não quebra.
  A engine da Fase 6 já fazia exatamente isso, então **não houve retrabalho**; o `PRODUCT_SPEC`
  §18 foi atualizado de "proposta atual" para decidido.
- **§18 Q3 — treinar em dia de descanso planejado NÃO afeta a aderência.** Conta como
  `extraSessions`. Também já era o comportamento da engine.
- **Mesclar o PR #1 agora.** Feito (`d50e3fd`).
- **Mesclar o PR #2** ("Acha que ja tem alterações suficientes e ja testadas para integrar a main?").
  Feito em 30/11/2026 (`575d9d3`), depois do CI verde — merge commit, pelo mesmo motivo do #1.
- **Fechar a fila de achados antes de avançar** (F6, F5, F3, F4 e F7 concluídos).
- **`AGENTS.md` §10, commit/push automático na branch de trabalho: AUTORIZADO explicitamente pelo
  dono em 29/11/2026** e registrado diretamente no `AGENTS.md` §10 (nunca `main`, sem abrir PR sem
  pedido).

## Perguntas abertas para o dono

1. **§10, empate entre bases de carga.** A §10 compara "a carga exata em gramas", então **12 kg por
   halter empata com uma barra de 12 kg**, apesar de ser o dobro do trabalho. Conforme orientação
   do dono em 30/11/2026, o comportamento da §10 foi **mantido sem alteração silenciosa** na
   entrega da v6, preservando a `load_basis` no snapshot persistido e na exibição. Se no futuro for
   para mudar a regra, **muda na §10 primeiro**.

## Armadilhas medidas que voltam a morder

As antigas estão em `AGENTS.md` §8 — **leia a lista inteira**, elas voltam. As mais recentes:

- **Nunca tire conclusão nenhuma lendo `gym.db` sozinho.** `adb shell am force-stop` **não**
  consolida o WAL (`gym.db-wal`) — ele mata o processo e o SQLite só faz checkpoint num fechamento
  limpo. Backup e inspeção exigem os **três** arquivos (`gym.db`, `gym.db-wal`, `gym.db-shm`).
- **`connectedAndroidTest` desinstala o app e apaga o banco ao terminar.** Sempre rode testes
  instrumentados **antes** de qualquer teste com dados reais (ou faça o backup dos três arquivos
  antes, como descrito em [`DEVICE_TESTING.md`](DEVICE_TESTING.md)).
- **`ActionMenuItemView` esconde o texto quando o item tem ícone**, em largura de telefone
  (`config_allowActionMenuItemTextWithIcon` é `false`). O item da toolbar que mostra a contagem de
  arquivados ficou **sem ícone** por isso. Medido imprimindo a hierarquia real da toolbar.
- **Teste de ausência pelo rótulo engana.** Checar que "1 arquivado" não existe passava sem provar
  nada, porque com a contagem em zero o rótulo seria "0 arquivado". Ausência de item de menu se
  checa **pelo id**.
