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

**29/11/2026** · por: Coordenador · correção dos 3 defeitos de teste instrumentado (**F8**, **F9**, **F10**) encontrados na 1ª execução no Galaxy S24+ (API 37)

## Onde estamos

| | |
|---|---|
| **Branch** | `claude/determined-mccarthy-u3ttk4`, **reiniciada da `main`** depois do merge (`b636565`) |
| **PR** | **nenhum aberto.** O [#1](https://github.com/thiagojosetj/flowgym/pull/1) foi mesclado em 29/11/2026 (`d50e3fd`, merge commit) |
| **`main`** | carrega o projeto inteiro, inclusive `AGENTS.md` e os docs. Trabalhe na branch; **nunca empurre para a `main`** |
| **Último portão rodado** | **635 testes** (378 app + 257 domain), **0 falhas**, **0 ignorados**, lint com **zero achados** no `lint-results-debug.xml` exceto `AndroidGradlePluginVersion` (a régua do `AGENTS.md` §3; "bloqueante" não é categoria deste portão), `assembleDebugAndroidTest` OK, `assembleRelease` OK |
| **Banco** | versão **4** |
| **Último ADR** | **ADR-0043** (engine pura da Fase 6 no `:domain` antes da migração v5) |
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
  - **Pendência mantida:** todos os 4 testes continuam **não validados no aparelho** até nova
    execução de `:app:connectedDebugAndroidTest` no Galaxy S24+.

O detalhe item por item, com todas as mutações e pendências de aparelho, está no
[`ROADMAP.md`](ROADMAP.md). Não copie para cá: lá é a fonte.

## Em andamento agora

Correções de F8, F9 e F10 aplicadas e compilando em `:app:assembleDebugAndroidTest`; aguardando
nova execução de `:app:connectedDebugAndroidTest` no Galaxy S24+ (API 37) para provar as
migrações no SQLite real, o serviço `health` + notificação contínua e o smoke test.

## Próximo passo recomendado

1. **No dono (desbloqueia o projeto):** reexecutar `:app:connectedDebugAndroidTest` no Galaxy S24+
   e seguir [`DEVICE_TESTING.md`](DEVICE_TESTING.md) — em especial a **migração v3 → v4 com dados
   reais**, abrir o APK release (R8) e configurar a keystore ([`DEVICE_SETUP.md`](DEVICE_SETUP.md)),
   liberando assim a **migração v5**.
2. **Sem aparelho/v5 (se quiser priorizar antes disso):** estruturar `backend/` e `api/` (Fase 8,
   Spring Boot + OpenAPI) ou definir licença das imagens de `LIB-05` ([`EXERCISE_ART.md`](EXERCISE_ART.md)).

## Verificado em aparelho — 29/11/2026 (o que mudou de verdade)

Galaxy S24+ (SM-S926B), **API 37**. Detalhe item a item no `ROADMAP`, seção "Verificado em
APARELHO". O essencial:

- **A migração v5 está DESTRAVADA.** `MigrationOnDeviceTest` passou nos dois casos (v1→v4 e
  v2→v4) no SQLite real do aparelho. Saem da fila: **PRG-05** (peso corporal), o **histórico de
  recordes** da §10 e as **telas da Fase 6** — a engine do `domain.routine` já está pronta e
  testada esperando as tabelas.
- **O serviço `health` e a notificação persistente funcionam na API 37.** Pendência aberta desde
  a Fase 3, a mais crítica do projeto, fechada.
- `DeviceSmokeTest` continua vermelho por **timing do teclado real**, não por defeito do app.

**Nunca leia o `gym.db` sozinho.** `force-stop` não consolida o WAL; backup e inspeção são os
**três** arquivos. E `connectedAndroidTest` **desinstala o app e apaga o banco** — rode-o antes de
qualquer teste com dados reais, nunca depois. As duas coisas estão no `DEVICE_TESTING.md`.

## Bloqueado, e em quem

**No dono** (nenhum agente consegue; não marque como feito):

1. Rodar [`DEVICE_TESTING.md`](DEVICE_TESTING.md) desde o passo 0 — em especial a **migração
   v3 → v4 com dados reais, com backup antes**.
2. Criar a keystore de release e os 4 secrets do GitHub ([`DEVICE_SETUP.md`](DEVICE_SETUP.md)).
3. Abrir o APK release (R8) pela primeira vez.
4. Conferir com fonte ampliada e com TalkBack.
5. ~~Revisar e mesclar o PR #1.~~ **Feito em 29/11/2026.**

**Na migração v5** (que por sua vez espera o item 1 acima):

- **PRG-05 (peso corporal)** e o **histórico** de recordes da §10.
- **Técnicas de escopo exercício** (pirâmides, PIR/PIV): `template_exercise` não tem coluna de
  técnica, então as duas técnicas seguem no catálogo sem uso.

## Decisões deste chat que ainda não estão em ADR

Nenhuma. As decisões de 27–28/11 estão no `PRODUCT_SPEC` (§6.3.1) e no `ROADMAP`; nenhuma delas
contradiz ADR existente, então não houve ADR novo.

## Decidido pelo dono em 29/11/2026

- **§18 Q2 — pular um slot quebra a sequência de aderência: SIM.** Remarcar (`SHIFT`) não quebra.
  A engine da Fase 6 já fazia exatamente isso, então **não houve retrabalho**; o `PRODUCT_SPEC`
  §18 foi atualizado de "proposta atual" para decidido.
- **§18 Q3 — treinar em dia de descanso planejado NÃO afeta a aderência.** Conta como
  `extraSessions`. Também já era o comportamento da engine.
- **Mesclar o PR #1 agora.** Feito (`d50e3fd`).
- **Fechar a fila de achados antes de avançar** (F6, F5, F3, F4 e F7 concluídos).
- **`AGENTS.md` §10, commit/push automático na branch de trabalho: AUTORIZADO explicitamente pelo
  dono em 29/11/2026** e registrado diretamente no `AGENTS.md` §10 (nunca `main`, sem abrir PR sem
  pedido).

## Perguntas abertas para o dono

1. **§10, empate entre bases de carga.** A §10 compara "a carga exata em gramas", então **12 kg por
   halter empata com uma barra de 12 kg**, apesar de ser o dobro do trabalho. Está implementado como
   a §10 está escrita. Misturar bases no mesmo exercício é raro (normalmente são dois exercícios
   diferentes do catálogo). Se for para mudar a regra, **muda na §10 primeiro** — é decisão de
   produto, não de código.

## Armadilhas medidas que voltam a morder

As antigas estão em `AGENTS.md` §8 — **leia a lista inteira**, elas voltam. As duas mais recentes:

- **`ActionMenuItemView` esconde o texto quando o item tem ícone**, em largura de telefone
  (`config_allowActionMenuItemTextWithIcon` é `false`). O item da toolbar que mostra a contagem de
  arquivados ficou **sem ícone** por isso. Medido imprimindo a hierarquia real da toolbar.
- **Teste de ausência pelo rótulo engana.** Checar que "1 arquivado" não existe passava sem provar
  nada, porque com a contagem em zero o rótulo seria "0 arquivado". Ausência de item de menu se
  checa **pelo id**.
