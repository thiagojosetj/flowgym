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

**01/12/2026** · por: Coordenador · **Fase 8 — Backend concluída (ADR-0045 + 11/11 mutações + revisão adversarial ADR-0028):** módulo `/backend` em Spring Boot 4.1.3 + Java 21 + Maven Wrapper + Flyway `V1` (`app_user`, `user_credential`, `refresh_token`, `email_verification_token`, `password_reset_token`) sobre PostgreSQL 17 real (Testcontainers), autenticação por e-mail/senha + Google OIDC JWKS, JWT HS256 + refresh tokens opacos rotativos com revogação de família em `Propagation.REQUIRES_NEW`, contrato `/api/openapi.yaml` verificado por `OpenApiContractTest` e job `backend` adicionado em `.github/workflows/ci.yml`. App Android segue 100% offline-first (banco **v8**, sem rede).

## Onde estamos

| | |
|---|---|
| **Branch** | `claude/determined-mccarthy-u3ttk4`, **à frente de `main` (`575d9d3`)** com **v5 + PRG-05** (`1a18aa4`), **v6 + PRs** (`7dac70f`), **v7 + WorkManager** (`6e26cbf`), **Fase 6 UI** (`71d9b9d`), **redesign do mapa muscular** (`53d4dc3`), **Entrega 2 (`v8` + Conquistas + `PIR`/`PIV`)** (`216e793`), **Entrega 3 (1RM estimado + Bioimpedância + §16 offline)** (`a07de33`), **Revisão adversarial + roteiro S24+ v8** (`48cb470`) e **Fase 8 — Backend** |
| **PR** | **nenhum aberto.** O [#1](https://github.com/thiagojosetj/flowgym/pull/1) foi mesclado em 29/11/2026 (`d50e3fd`) e o [#2](https://github.com/thiagojosetj/flowgym/pull/2) em 30/11/2026 (`575d9d3`) — ambos **merge commit**, para preservar os corpos dos commits |
| **`main`** | carrega o projeto inteiro até a v4, inclusive `AGENTS.md` e os docs. Trabalhe na branch; **nunca empurre para a `main`** |
| **Portão Android** | **716 testes** (433 app + 283 domain), **0 falhas**, **0 ignorados**, lint com **zero achados** no `lint-results-debug.xml` e `lint-results-debug.sarif` exceto `AndroidGradlePluginVersion` (a régua do `AGENTS.md` §3), `assembleDebugAndroidTest` OK, `assembleRelease` OK |
| **Portão Backend** | `cd backend && ./mvnw verify`: **26 testes** (unitários + PostgreSQL 17 via Testcontainers + `OpenApiContractTest`), **0 falhas**, **0 erros**, **0 ignorados**, jar Spring Boot empacotado, **11/11 mutações mortas** |
| **Banco Android / Backend** | Android versão **8** · Backend PostgreSQL Flyway **V1** |
| **Último ADR** | **ADR-0045** (Base do backend Fase 8: Spring Boot 4.1, PostgreSQL/Flyway, JWT/Nimbus e contrato OpenAPI) |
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

**Fases 0–7 + 11 (Android offline até v8) e Fase 8 (Backend base + `identity` + OpenAPI) concluídas em código/JVM/Testcontainers (01/12/2026):**
- **Entrega 1 (`53d4dc3`):** redesign anatômico do mapa muscular e `MuscleArtRenderTest` (`@GraphicsMode(NATIVE)`, 3/3 mutações mortas).
- **Entrega 2 (`216e793`):** migração **v8**, **Fase 7 — Conquistas** (motor puro Q5, 36 medalhas, desbloqueio na finalização, `HIS-01` e `AchievementsFragment`) e técnicas de escopo exercício (`PIR`/`PIV`). 10/10 mutações mortas.
- **Entrega 3 (`a07de33`):** sem migração (**v8**); **1RM estimado** (§10/Q6 Epley `1 ≤ reps ≤ 10`, sempre `"estimado"`, nota explícita > 10 reps), **Fase 11 — Bioimpedância** (6 métricas opcionais sobre `body_metric_*` com seção retrátil e conversão `kg ↔ lb`) e **configurações offline §16 restantes** (`UiPreferences.UiScale` via `MainActivity.attachBaseContext`, avanço de foco pós-série em `ActiveSessionFragment` e interruptor global `routine_reminders_enabled` em `RoutineReminderScheduler`). 10/10 mutações mortas.
- **Revisão adversarial pós-Entrega 3 (`48cb470`, ADR-0028):** corrigidos 4 achados, refutadas 3 hipóteses, **6/6** mutações mortas e roteiro [`DEVICE_TESTING.md`](DEVICE_TESTING.md) atualizado até **v8**.
- **Fase 8 — Backend (01/12/2026, ADR-0045):** projeto Maven em `backend/` (Spring Boot 4.1.3, Java 21, Flyway `V1` em PostgreSQL 17, `shared` + `identity`, JWT HS256 + refresh opaco rotativo com `REQUIRES_NEW` na revogação de família, Google OIDC JWKS via Nimbus, anti-enumeração, `api/openapi.yaml` validado por `OpenApiContractTest` e job `backend` em `.github/workflows/ci.yml`), com **4 achados corrigidos na revisão adversarial** e **11/11 mutações mortas**.

## Próximo passo recomendado

1. **Próxima fase de código — Fase 9 (Sync, conforme [`SYNC.md`](SYNC.md)):**
   - Escrever **ADR-0046** definindo o stack de rede do `:app` Android (`Retrofit` + `OkHttp` + JSON ou equivalente, além de armazenamento seguro de tokens via `EncryptedSharedPreferences` / Keystore — `AGENTS.md` §2 e §12) e a migração Android **v8 → v9** (`sync_state`, `sync_conflict` conforme `SYNC.md` §4 e §6) + Flyway **V2** no backend (`catalog` autoritativo, `change_log`, tabelas sincronizadas de treino/sessão/PR/rotina/meta/conquista/corpo/preferências e endpoints `/api/v1/sync/push` e `/api/v1/sync/pull`), atualizando `api/openapi.yaml`.
   - Implementar fluxos de conta no Android (criar conta / entrar / mesclar perfil local / logout) e `SyncEngine` via `WorkManager` sem nunca bloquear o registro offline de séries.
2. **Em paralelo, no dono (aparelho — Galaxy S24+ / SM-S926B, sem bloquear a Fase 9 quando solicitado):** seguir [`DEVICE_TESTING.md`](DEVICE_TESTING.md) — `./gradlew :app:connectedDebugAndroidTest` (**8 testes** até **v8**), backup WAL de 3 arquivos antes de atualizar dados reais, primeiro boot do APK **release (R8)** e roteiro manual.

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

**Na fila das próximas evoluções de esquema (v9+):**

- `sync_state` e `sync_conflict` na **v9** para a **Fase 9 — Sync** (`SYNC.md` §4 e §6), além de
  parâmetros opcionais por técnica (`technique_params`) e mídia de exercício (`exercise_media`), quando
  necessário.

*(**PRG-05 peso corporal** entrou na **v5**, **histórico de recordes `personal_record`** entrou na
**v6**, **rotinas, metas e vínculo de sessão** entraram na **v7** e **técnicas de exercício
`PIR`/`PIV` + tabelas da Fase 7** entraram na **v8**, todos em 30/11/2026.)*

## Decisões deste chat que ainda não estão em ADR

Nenhuma. As decisões estruturais da Fase 8 foram registradas na **ADR-0045** (`docs/DECISIONS.md`).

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
