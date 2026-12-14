# Roadmap

Desenvolvimento incremental: cada fase termina **compilando, com testes passando e lint limpo**.
Legenda: ✅ concluído · 🟡 em andamento/parcial · ⬜ não iniciado.

## Ajustes em relação ao plano original

| Ajuste | Motivo |
|---|---|
| **Peso corporal (registro + gráfico) antecipado para a Fase 5.** Bioimpedância continua na Fase 11. | Recordes e estatísticas de exercícios com peso corporal (Fase 5) precisam do peso corporal registrado. O modelo de métricas já nasce flexível para a bioimpedância. |
| **Fatia vertical da Fase 1 + Fase 2 entregue junto com a Fase 0.** | "Biblioteca → selecionar → criar treino → salvar → reabrir" valida todas as camadas (UI, ViewModel, repositório, Room, `:domain`) cedo, antes de multiplicar telas. |
| Tema (claro/escuro/sistema) na Fase 0. | Faz parte do design system e afeta todas as telas. |

## Fases

### Fase 0 — Fundação 🟡
- ✅ Inspeção do ambiente; instalação do Android SDK mínimo (autorizada).
- ✅ Git, `.gitignore`, `.gitattributes`, `.editorconfig`.
- ✅ Documentação: produto, arquitetura, banco, sync, roadmap, decisões.
- ✅ Projeto Android em Java (AGP 9.4.1, Gradle 9.7.1, compile/target 37, min 28), módulos `:app` e `:domain`.
- ✅ Banco inicial (Room v1) com schema exportado e verificado por teste.
- ✅ Navegação (single-activity + bottom navigation) e design system (Material 3, paleta própria, claro/escuro).
- ✅ Seletor de tema nas configurações.
- ✅ Build de release com R8 (minify + shrink) validado.
- ✅ CI (GitHub Actions): `push` e `pull_request` rodam `:domain:test`, `:app:testDebugUnitTest`,
  `:app:lintDebug` e `assembleRelease`, com cache do Gradle e a plataforma `android-37.0` instalada
  explicitamente. O job **reprova em qualquer achado de lint**, não só em erro (ADR-0035). Badge no
  README. Ainda não observado rodando no GitHub — ver pendências.
- 🟡 **Testes instrumentados (`androidTest`):** `MigrationOnDeviceTest` (1 → 4 e 2 → 4),
  `ActiveWorkoutDeviceTest` (serviço `health` + notificação na API 34+) e `DeviceSmokeTest`. Na
  1ª execução no Galaxy S24+ (API 37), os 4 falharam por defeitos nos próprios testes/classpath
  (F8 `kotlinx-serialization` 1.7.3 vs 1.8.1 no `SchemaBundle`, F9 espera ainda dentro do editor em
  `ActiveWorkoutDeviceTest` e F10 virtualização de `RecyclerView` com 81 exercícios em
  `DeviceSmokeTest`). Na 2ª execução no Galaxy S24+ (API 37), **3 de 4 passaram**
  (`MigrationOnDeviceTest` nos 2 casos e `ActiveWorkoutDeviceTest`, incluindo
  `hasOngoingNotification()`). Em seguida, **F11** isolou o pino de `kotlinx-serialization` apenas
  em `*AndroidTest` (verificado via `dependencyInsight`: `1.7.3` em `releaseRuntimeClasspath` e
  `1.8.1` em `debugAndroidTestRuntimeClasspath`), e a espera de foco e teclado real de
  `DeviceSmokeTest` foi corrigida — **aguardando reexecução em aparelho** para fechar 4/4 verdes.

### Fase 1 — Biblioteca 🟡
- ✅ Grupos/subgrupos hierárquicos (13 grupos, 38 subgrupos), 14 equipamentos, **81 exercícios** (catálogo **v3**) com textos próprios em pt-BR (JSON com UUIDs fixos).
- ✅ Lista, busca tolerante a acentos e apelidos, filtros combinados (grupo + subgrupo + equipamento + papel).
- ✅ Detalhe do exercício (principal em destaque, secundários, instruções, dicas, erros comuns, como registrar).
- 🟡 Mídia: o **filtro de subgrupo é por imagem** — silhueta com a parte acesa, 13 grupos +
  38 subgrupos, desenhados neste projeto e gerados de `tools/musclemap.py` (ADR-0040).
  - **Redesign anatômico (30/11/2026):** silhueta unificada sem junções sobrepostas, preenchimento
    suave (`0.22`) com contorno (`0.72`) e traços de frente/costas visíveis (`0.48`) sob tint de
    `colorOnSurfaceVariant` em `MuscleMapView` (claro e escuro), peitoral agora bilateral
    (`paired=True` em `chest.upper`/`middle`/`lower`) e todos os 38 subgrupos redesenhados com
    curvas anatômicas (`abs.rectus` em gomos pareados, deltoides, dorsais, quadríceps, glúteos e
    panturrilhas); validado via `MuscleArtRenderTest` (`@GraphicsMode(NATIVE)`, 53 figuras no PNG
    `app/build/muscle-previews/musclemap-sheet.png`, **3/3 mutações mortas** em `MuscleMapView`,
    simetria de `chest.upper` e diferença visual frente × costas).
  Falta: ilustração do movimento por exercício (os 81 prompts estão prontos em `docs/EXERCISE_ART.md`,
  imagens ainda não produzidas), imagens de início/fim e animação.
- ⬜ **Validar no aparelho**: a linha de subgrupos com fonte ampliada, se as regiões
  pequenas (glúteo mínimo, transverso, manguito rotador) se distinguem a 40 dp, a rolagem, busca
  e filtros combinados com o catálogo v3 (81 exercícios) em tela real, e, para
  exercícios personalizados (LIB-06), o formulário com teclado real, rolagem até o fim, fontes
  ampliadas a 360 dp, seleção de músculos/equipamentos com TalkBack e quebra do selo
  "Personalizado" em nomes longos.
- ✅ **Ampliar o catálogo (v2 → v3)** (29/11/2026): adição de 26 novos exercícios autorais em
  pt-BR cobrindo todos os grupamentos (55 → 81 exercícios) em `catalog.json` v3 com UUIDs e
  códigos únicos, subida de `CatalogSeeder.BUNDLED_VERSION` para `3`, atualização de
  `tools/exercise_art_prompts.py` e regeneração de `docs/EXERCISE_ART.md` (81 prompts), além de
  testes em `CatalogSeederTest` cobrindo o re-seed `v2 → v3` com preservação de exercícios
  personalizados, integridade de tipos sem carga (`TOTAL` × 1) e falha rápida na divergência de
  versão.
  - Mutação (**6/6 mortas**): `CatalogSeeder.BUNDLED_VERSION` revertido para `2`, guarda
    `storedVersion >= BUNDLED_VERSION` relaxada para `>`, guarda `catalog.version != BUNDLED_VERSION`
    desativada, `"version": 2` no `catalog.json`, e guardas `WHERE owner_user_id IS NULL` em
    `CatalogDao` (`deactivateSystemExercises` e `deleteSystemExerciseMuscles`) — todas matam
    `CatalogSeederTest` (`MuscleArtTest` também segue passando com os 51 músculos).
- ✅ **Exercícios personalizados do usuário (LIB-06)** (29/11/2026): sem migração (banco
  continua na **v4**; `exercise.owner_user_id` e `is_active` já existiam e `ExerciseDao.VISIBLE_SQL`
  já filtrava).
  - Criação, edição e exclusão lógica pelo dono, com validação no `:domain` (`CustomExerciseDraft`,
    `ExerciseRules`), selo textual "Personalizado" na lista e no detalhe, e busca por apelidos.
  - Base de carga e quantidade de implementos ficam ocultas e são normalizadas para `TOTAL` × 1 em
    tipos sem carga externa; músculo principal e secundário são disjuntos.
  - Exclusão lógica preserva `exercise_muscle` e `exercise_equipment` para não quebrar templates
    salvos, snapshots do histórico nem estatísticas por músculo (PRG-04), e limpa seleção obsoleta
    no seletor de exercícios ao voltar do detalhe.
  - **Proteção do `CatalogSeeder` fechada:** testes em `CatalogSeederTest` provam que re-seed com
    catálogo novo mantém exercícios e técnicas do usuário ativos, visíveis e com seus músculos e
    equipamentos intactos.
  - Mutação (**18/18 mortas**): todas as 4 guardas `WHERE owner_user_id IS NULL` de `CatalogDao`
    (`deactivateSystemExercises`, `deleteSystemExerciseMuscles`, `deleteSystemExerciseEquipment`,
    `deactivateSystemTechniques`), 4 regras de `CustomExerciseDraft`, 3 guardas de dono/exclusão
    de `ExerciseDao`, 5 regras de UI (`ExerciseDetailFragment`, `ExerciseLibraryFragment`,
    `ExerciseEditorFragment`, `ExerciseEditorViewModel`), 2 regressões da revisão adversarial
    (preservar espaços/quebras de linha durante a digitação e limpar seleção obsoleta ao excluir
    pelo seletor) e, na fila de achados de 29/11/2026, mais 2 mutações mortas (**F3** em
    `ExerciseDetailFragment.delete.setVisible` e **F4** na disjunção principal/secundário no
    construtor de `CustomExerciseDraft`) — **todas matam** teste.

### Verificado em APARELHO — 29/11/2026 🟢

Primeiros itens a sair da lista "Validar no aparelho" na história do projeto. Galaxy S24+
(SM-S926B), **API 37** — `targetSdk` igual à API do aparelho, então o Android não aplica nenhuma
camada de compatibilidade: é o caso mais severo possível.

- ✅ **Migração no SQLite real, v1 → v4 e v2 → v4**, preservando as séries planejadas
  (`MigrationOnDeviceTest`, os dois casos). **Isto destrava a migração v5** — e com ela PRG-05
  (peso corporal), o histórico de recordes da §10 e as telas da Fase 6, que já têm o motor pronto.
  - Ressalva honesta: foram dados de *fixture*, não um banco com meses de uso real. O dono não
    tem dados, e a próxima instalação limpa já nasce na v4, então esse caso não é mais
    alcançável — e não é motivo para manter um bloqueio esperando um teste impossível.
- ✅ **Serviço em primeiro plano `health` sobe e a notificação persistente aparece**
  (`ActiveWorkoutDeviceTest`, incluindo `hasOngoingNotification()`). Pendência aberta desde a
  Fase 3, a mais crítica do projeto, e a única que nenhum teste de JVM podia alcançar.
- ✅ **Salvar treino depois de editar o plano** grava e navega — verificado à mão.
- ✅ **F11 fechado e verificado via `dependencyInsight`:** o pino de `kotlinx-serialization` para
  `1.8.1` ficou restrito às configurações `*AndroidTest`; `releaseRuntimeClasspath` voltou a resolver
  `1.7.3` e `debugAndroidTestRuntimeClasspath` manteve `1.8.1`.
- ⬜ `DeviceSmokeTest` falhou por **defeito do teste, não do app**: ele não tolerava o tempo real
  do teclado do aparelho entre fechar o diálogo de plano e tocar no ✓. O `ActiveWorkoutDeviceTest`
  usa a mesma espera pós-salvamento e passa, porque não passa pelo diálogo. Espera de foco e
  fechamento estável do teclado real corrigida em código (`awaitMainWindowReady` + `awaitClick`),
  **aguardando reexecução no aparelho** para confirmar 4/4 verdes.

**Duas armadilhas medidas no caminho, as duas em documento meu:**

- `adb shell am force-stop` **não** consolida o WAL. Depois dele o `gym.db-wal` continua cheio e
  o `gym.db` segue parado na data do último checkpoint. Procurar um treino no `gym.db` sozinho
  disse "não gravou" com o app **correto** — o registro estava no WAL. Backup são os **três**
  arquivos, e nunca se conclui nada lendo só o `.db`.
- `connectedAndroidTest` **desinstala o app e apaga o banco** no fim. A ordem antiga do
  `DEVICE_TESTING.md` levava quem tem dados a confirmar a migração e apagar tudo em seguida.

### Fase 2 — Templates 🟡
- ✅ Criar, editar, salvar e reabrir; defaults 3 × 12; faixa de reps, carga (por halter / peso corporal ±), descanso, observações.
- ✅ Reordenar (arrastar e soltar + mover pelo menu, acessível), remover exercício, duplicar e excluir (lógico) treino.
- ✅ Edição série a série (cada série com suas reps/carga; "copiar a 1ª para todas" como atalho).
- ✅ Técnicas avançadas como dados (12 métodos), escolha por série com badge e ⓘ explicando o método.
- ✅ Configurações da conta: descanso padrão (90 s de fábrica, editável), som e vibração do descanso,
  e **unidade de carga (`kg` / `lb`)** (29/11/2026). Armazenamento e comparações permanecem em gramas
  (ADR-0008), com conversão apenas na entrada e exibição em todas as 7 telas/pontos (editor, folha
  de séries, treino ativo, resumo, detalhe da sessão, progresso por exercício e aba Progresso) e
  fallback seguro para `KILOGRAM` em valor ausente ou corrompido.
  - Mutação (**13/13 mortas**): padrão `KILOGRAM` e guarda `weightUnit == null` em `AppSettings`;
    leitura/gravação de `weight_unit` em `SettingsRepository`; seletor em `SettingsFragment`;
    conversão e exibição nos 7 pontos (`TemplateEditorFragment`, `ExercisePlanSheet`,
    `ActiveSessionViewModel` incluindo **F6** em `flushAllDrafts(lastWeightUnit)` — mutação morta
    em 29/11/2026, `SessionRowBuilder`, `ActiveSessionFragment`, `SessionDetailFragment`,
    `ExerciseProgressFragment`, `ProgressFragment`) — **todas matam** teste.
- ⬜ **Validar no aparelho**: seletor de unidade (`kg` / `lb`) em `SettingsFragment` com rolagem e
  fonte ampliada, rótulos `"lb/halter"` e hints de campo no treino ativo a 360 dp com fonte ampliada.
- ✅ Banco na versão 2 com migration explícita e testada.
- ✅ Grupos de exercícios (supersérie, bi-set, tri-set, giant set): banco v4, dados e editor.
  Agrupar e desagrupar pelo menu do exercício, rótulo A1/A2 derivado (nunca digitado), descanso por
  rodada. Grupo é gravado na hora, fora do rascunho do editor — ADR-0038.
  - ✅ **Método do grupo** (27/11/2026): os quatro de escopo GROUP do catálogo — SS, BI, TRI, GS —
    deixaram de ser dados sem uso. Escolhidos na mesma folha que cria o grupo, com o nome por
    extenso e o ⓘ que explica o método. O selo aparece em **todos** os cards do grupo, porque é
    fato do grupo e cada card tem de dizer do que faz parte.
  - ✅ **Editar um grupo depois de criado** (27/11/2026): "Editar grupo…" no menu do card abre a
    mesma folha, já preenchida com o que o grupo é hoje, e muda **método e descanso**. Quem está
    no grupo e a letra **não** se mexem: tirar ou pôr alguém é desagrupar e agrupar de novo, o que
    muda a letra, e a folha diz isso em vez de oferecer caixas que religariam tudo em silêncio.
    O `updateGroup` do repositório já existia e já tinha teste; faltava só a interface.
  - Mutação: oferecer técnicas de **série** ao grupo, descartar o método escolhido na criação,
    ignorar o descanso digitado na edição, o selo não aparecer no card, "Editar grupo…" aparecer
    para quem não está em grupo, a folha de edição abrir **sem** o método atual, e o botão de
    confirmar não trocar de rótulo — **todas matam** teste. As duas últimas sobreviveram primeiro:
    o teste criava o grupo sem método, então abrir a edição em branco dava no mesmo. Agora ele
    cria **com** método, que é o caso em que abrir em branco apagaria a escolha de quem só queria
    mudar o descanso.
  - ✅ **Arquivar/desarquivar treino** (28/11/2026): sem migração — `workout_template.archived_at`
    existe desde a **v1** e todas as leituras já a filtravam; faltavam a escrita e um jeito de
    **ver** o que foi arquivado, senão arquivar seria sumir em silêncio. "Arquivar" no menu do
    card, Snackbar com **Desfazer**, entrada na toolbar com a contagem ("1 arquivado") que só
    aparece quando há algo arquivado, barra identificando a lista arquivada, FAB escondido lá, e
    o card arquivado **não** oferece treinar/editar/duplicar (duplicar criaria uma cópia ativa
    invisível para quem está olhando os arquivados). PRODUCT_SPEC §6.3.1.
    - Medido, não suposto: com ícone, `ActionMenuItemView` esconde o texto em largura de telefone
      (`config_allowActionMenuItemTextWithIcon` = false), então `withText` era ignorado e a
      contagem — o motivo de o item existir — ficava invisível. O item ficou **sem ícone**.
    - Mutação: lista de arquivados ignorando `deleted_at`, lista ativa sem filtrar `archived_at`,
      arquivar um treino excluído, não marcar `PENDING` para sync, ordem crescente, desarquivar
      sem limpar `archived_at`, a contagem contando os ativos, as duas listas trocadas,
      `showArchived` invertido, "Arquivar" não arquivando, FAB/barra/vazio errados, o card
      arquivado ainda oferecendo treinar/duplicar e a entrada da toolbar sempre visível —
      **todas matam** teste. Uma sobreviveu primeiro: eu checava a ausência do rótulo
      "1 arquivado", mas com a contagem em zero o rótulo seria "0 arquivado", então o teste
      passava sem provar nada. Agora a ausência é checada **pelo id** do item.
    - Achado de lambuja: a mesma rodada de mutação mostrou que a guarda `deleted_at IS NULL` do
      **softDelete** não tinha teste — excluir duas vezes movia o tombstone. Teste adicionado.
- ⬜ **Validar no aparelho**: a entrada "2 arquivados" na toolbar com fonte ampliada, ao lado do
  título "Treinos" — no Robolectric o texto mede 1 px por caractere, então o teste prova que o
  rótulo está lá e **não** que ele cabe. E o Snackbar com "Desfazer" (o teste não o verifica: ver
  o comentário no topo do `TemplateFlowTest`).
- ✅ **Técnicas de escopo exercício (`PIR`/`PIV`, Fase 2/8)** (30/11/2026): colunas
  `template_exercise.technique_id` (`ON DELETE SET NULL`) e `session_exercise.technique_id`
  adicionadas na migração **v8**, validação `TECHNIQUE_NOT_FOR_EXERCISES` em `ExercisePlanUpdate`,
  seletor com explicação `ⓘ` em `ExercisePlanSheet` e selo `PIR`/`PIV` no editor, treino ativo e
  detalhe histórico (`HIS-01`).
  - ⬜ **Validar no aparelho:** cabeçalho horizontal de técnica na `ExercisePlanSheet` com fonte
    ampliada a 360 dp, linha de série com alvos `48dp` (`button_technique_info`/`button_remove_set` em
    `item_plan_set.xml`) e exibição do selo `PIR`/`PIV` no detalhe da sessão.
- ✅ Exercícios personalizados do usuário (implementado em 29/11/2026 — ver Fase 1, LIB-06). Sem
  migração.

### Fase 3 — Treino ativo 🟡
- ✅ Banco na versão 3: `workout_session`, `session_pause`, `session_exercise`, `set_log`, com
  migration que só cria tabelas e teste que vai de v1 a v3.
- ✅ Iniciar do treino salvo, copiando **snapshot** do plano (editar o template depois não muda o
  histórico) e congelando o ponteiro da sessão anterior.
- ✅ Tela única com todos os exercícios, cards recolhíveis, uma linha por série com planejado /
  anterior / atual, adicionar e remover série, técnica por série com ⓘ.
- ✅ Registro imediato: cada gesto é uma transação; digitação não confirmada é salva ao sair do campo
  e ao fechar a tela (ADR-0031).
- ✅ Cronômetro geral por timestamps, pausa/retomada, descanso automático com −15/+15/+30 e pular.
- ✅ Notificação com cronômetro nativo e ações Pausar/Abrir, em foreground service `health`.
- ✅ Recuperação: a faixa "você tem um treino em andamento" na Início lê só o banco.
- ✅ Finalização com validação (PRODUCT_SPEC §8): mostra o que vai acontecer com cada série não
  confirmada, nada é descartado em silêncio, e o resumo diz quantas séries ficaram fora do volume.
- ✅ Registro por lado (E 10 / D 9): dois campos no lugar do campo único quando o treino marca o
  exercício como "por lado", com os dois lados obrigatórios para concluir a série. Fechou de quebra
  um erro real: dava para marcar "por lado" e registrar no campo combinado, e aí o domínio não
  dobrava as repetições — metade das reps e metade do volume.
- 🟡 Segmentos de drop-set / rest-pause: o botão **+** no cabeçalho da série abre uma linha
  recuada "Etapa N" com campos próprios, gravada como filha em `parent_set_id`. O volume soma
  todas as etapas e o conjunto conta como **uma** série (§9.1, ADR-0037). Falta validar em
  aparelho: os campos da etapa com teclado real.
- 🟡 Grupos de exercícios (supersérie): o treino em andamento mostra A1/A2 e **o descanso é da
  rodada** — começa quando nenhum exercício do grupo ainda deve a série daquela rodada, e não
  quando o "último por posição" termina (a ordem planejada não é obrigatória, ACT-01). Falta
  validar em aparelho.
- ✅ **HIS-06 (parte desta tela) — avaliação 1–5** no resumo que aparece ao finalizar, gravada a
  cada toque e removível tocando de novo (ADR-0041 estende a imutabilidade: a nota é comentário
  de quem treinou, não medição). Avaliar depois e a observação em texto são da Fase 4.
- ✅ **Pré-preenchimento pela sessão anterior configurável (`ACT-03`)** (29/11/2026): chave
  `prefill_from_previous` em `user_setting` (ligado de fábrica, editável em Configurações, parsing
  estrito com fallback para `true`). Quando desligado, mantém a linha "Anterior:" como referência
  (ACT-02), ignora a sessão anterior nas sugestões (`LoggedSet.suggestion(false)` e
  `ActiveSessionViewModel.confirmSet`), usa apenas metas fixas e continua sem inventar repetições
  em faixas planejadas (8–10).
  - Mutação (**9/9 mortas**): padrão `true` em `AppSettings`, `prefillFromPrevious=false` e proteção
    de faixa em `LoggedSet`, leitura/gravação e parsing estrito de booleano em `SettingsRepository`,
    switch em `SettingsFragment`, sugestões em `SessionRowBuilder` e adoção em
    `ActiveSessionViewModel.confirmSet` — **todas matam** teste.
- ✅ **Configurações offline restantes (§16)** (30/11/2026): sem migração (v8).
  - **Tamanho da interface (`UiPreferences.UiScale`):** `COMPACT` (`0,92×`), `DEFAULT` (`1,00×`) e
    `EXPANDED` (`1,12×`), persistido só no aparelho via `UiPreferences` e aplicado via
    `MainActivity.attachBaseContext`.
  - **Avanço automático de foco após concluir série (`post_set_advance_focus`):** ligado de
    fábrica em `user_setting`; `ActiveSessionViewModel` emite `confirmedSet` somente quando a
    confirmação persiste com sucesso (nunca na rejeição `PER_SIDE_INCOMPLETE`), e
    `ActiveSessionFragment` rola suavemente para a próxima série pendente (incluindo avanço após
    etapas de drop-set).
  - **Chave geral de notificações/lembretes de rotina (`routine_reminders_enabled`):** ligado de
    fábrica em `user_setting`; quando desligado, `RoutineReminderScheduler.refreshSync` cancela
    o agendamento único no `WorkManager` e `RoutineReminderWorker.doWork` também suprime avisos em
    corridas já enfileiradas.
  - ⬜ **Validar no aparelho (§16 restantes)**: tamanho da interface compacto e ampliado em telas reais
    a 360 dp, rolagem automática pós-série com teclado real aberto e cancelamento/reagendamento no
    `WorkManager` real pela chave geral.
- ⬜ **Validar no aparelho**: som e vibração com a tela apagada, `POST_NOTIFICATIONS` negado,
  force stop e reboot, teclado real, e o switch de pré-preenchimento em Configurações com fonte
  ampliada. (Promoção do serviço com tipo `health` e notificação persistente na API 37 já
  **verificada no Galaxy S24+** via `ActiveWorkoutDeviceTest`.)

**Revisão de 28/09/2026 (adversarial, ADR-0028):** encontrou 13 defeitos no código da Fase 3, todos
corrigidos com teste de regressão quando era possível testar na JVM. Três só apareciam **fora** do
Robolectric, porque os testes usam executores sincronizados: o serviço se matava logo após iniciar, a
tela do treino voltava sozinha para a Início antes de carregar, e um descanso que terminava continuava
na tela e na notificação. Lição registrada: um teste que depende de executor sincronizado **não prova**
comportamento de corrida — por isso a lista de pendências de aparelho acima não é opcional.

**Revisão de 03/10/2026 (adversarial, ADR-0028) — segmentos e grupos:** os itens de drop-set e de
supersérie tinham entrado **sem** essa passagem. Quatro defeitos, todos com teste escrito antes da
correção e cada metade de cada correção verificada por mutação:

1. **Etapa preenchida ficava sem decisão ao finalizar.** `finishReview` percorria só as séries-mãe, e
   a etapa ficava PENDING dentro de uma sessão encerrada: reps feitas, contando para nada, sem aviso.
2. **Drop-set terminava sem descanso.** A etapa nasce sem plano, então o descanso lido era 0 — e 0
   significa "limpa o cronômetro". A série mais cansativa acabava sem descanso, cancelando o que a
   série tinha iniciado.
3. **Desfazer a série deixava as etapas feitas.** O banco dizia que as reps aconteceram enquanto todos
   os totais as ignoravam; e o descanso, que pertence à última etapa, continuava correndo.
4. **Aquecimento em supersérie deslocava as rodadas.** O aquecimento de A1 pareava com a série de
   verdade de A2, e o descanso do grupo disparava depois de um aquecimento.

Os três primeiros têm a mesma causa: as etapas foram **gravadas** como linhas próprias e tratadas como
parte da série em um único lugar, o volume. Todo caminho que lia a linha isolada tinha o defeito.

**Verificado e sem defeito** (por mutação, não por leitura):

- **Numeração e pareamento com a sessão anterior** (ADR-0033): deixar um drop vazar para qualquer um
  dos lados derruba o teste existente, e seis testes derrubam a partição do mapper.
- **Ordem das linhas lidas** (`ORDER BY` que põe a série antes das etapas dela): inverter o desempate
  derruba seis testes.
- **Mapeamento de grupos** (`SessionMapper.toGroups`): lido, sem mutação. O `LEFT JOIN` cobre o
  exercício que ficou sem séries — ele continua aparecendo na tela e não segura a rodada aberta,
  porque não deve nada. Isto é leitura, não prova: fica como a parte menos verificada desta revisão.

### Fase 2/3 — grupos de exercícios (01/10/2026)
Banco na **versão 4** (`template_exercise_group`, `session_exercise_group`, colunas `group_id`), com
migration explícita e teste que vai de v1 a v4. Dois erros que teriam passado em silêncio foram
achados ao implementar: **salvar** um treino desagrupava tudo (o rascunho não conhece grupos) e
**duplicar** perdia as superséries. Os dois têm teste.

### Fase 4 — Histórico 🟡
- ✅ Aba **Histórico** com a lista de sessões concluídas, mais recentes primeiro. Sessões **ativas** e
  **descartadas** não entram: "terminou" não é "aconteceu".
- ✅ Detalhe de uma sessão antiga montado **só dos snapshots** gravados por ela — editar ou renomear o
  treino depois não muda o que está lá.
- ✅ Resumo (HIS-01, incluindo destaque de recordes pessoais e conquistas desbloqueadas na
  finalização e no detalhe desde as versões v6 e v8 em 30/11/2026): duração total e efetiva,
  séries, repetições, volume e a linha "N séries não incluídas no volume", calculados pelo mesmo
  `SessionVolume` que a tela de finalização usa.
- ✅ Comparação com a **sessão anterior do mesmo treino** (§11): volume, séries, repetições e tempo
  efetivo, com ↑ ↓ = e percentual **só** quando o valor anterior é maior que zero — `percent()` lança
  exceção se ninguém checou `hasPercent()`, então esquecer quebra um teste, não a honestidade da tela.
- ✅ Sem mudança de esquema: o banco continua na **versão 3**. `local_date`, `time_zone` e `rating` já
  existiam desde a v3 e só agora são lidos.
- ✅ **HIS-02 — calendário** do mês acima da lista: dias com sessão concluída marcados, tocar num
  dia filtra a lista, tocar de novo (ou "Ver todas") desfiltra, e um dia sem treino diz isso em
  vez de deixar a tela vazia. As setas vão do mês da sessão mais antiga ao da mais recente — o
  limite é a **última sessão**, não hoje, senão uma sessão gravada com o relógio adiantado ficaria
  escondida. O dia é sempre o `local_date` vivido, nunca derivado de `started_at`.
  - A grade e a lista saem da **mesma** LiveData (`observeTrainedDates()` é um `map` da consulta do
    histórico, não uma consulta própria). Isso é **estrutura, não prova**: os testes usam
    executores síncronos, então duas consultas separadas também passariam.
  - Mutação: tirar o filtro, o toggle do mesmo dia, o "Ver todas", a marca de dia treinado, o
    limite das setas, a limpeza do filtro ao mudar de mês e a leitura do `local_date` **matam**
    testes. A trava redundante dentro de `stepMonth` **sobreviveu** — a seta desabilitada já
    impedia o caso — e por isso foi removida em vez de ganhar um teste que a alcançasse.
  - `android:rotation="180"` numa seta **engolia o clique** no Espresso/Robolectric: os testes
    falhavam com o mês parado. Trocado por um `ic_chevron_left` de verdade (também o certo para
    RTL). Medido: com rotação, 2 testes falham; sem ela, 0.
  - Achado pela mutação: reaproveitar os quadrados da grade (em vez de recriar os 42 a cada toque)
    **não fazia nada**, porque o RecyclerView responde a `notifyItemChanged` criando um **segundo**
    holder e fazendo cross-fade — a grade era inflada de novo de qualquer jeito, levando junto o
    foco de acessibilidade. Com `setSupportsChangeAnimations(false)` o mesmo holder é reusado e as
    duas mutações ("o quadrado reusado guarda a marca do mês anterior" e "…a data falada anterior")
    passaram a **matar** teste. O foco do TalkBack em si **não** está provado — o Robolectric não
    roda TalkBack; o que está provado é o reuso sem resíduo.
  - Duas asserções minhas passavam por motivo errado: `doesNotExist()` na faixa de filtro só valia
    porque o holder antigo era destruído. Com o reuso, a faixa fica no hierarquia como `GONE`, que
    é o que o usuário realmente vê — asserção trocada por `not(isDisplayed())`.
  - APK de release: 3.346.855 → 3.373.699 bytes (**+26 KB**) com a grade, o header e o chevron.
- ✅ Comparação **por exercício**, expansível série a série (a parte da HIS-04 que faltava).
  Emparelha pelo exercício e pela *n*-ésima vez que ele aparece, nunca pela posição; séries por
  ordem entre as válidas (§11), aquecimento fora. Exercício só de um lado é **nomeado**, não
  comparado com zero. Cada lado é formatado e medido com o **snapshot da própria sessão**.
  - Sem consulta nova: a sessão anterior já era carregada inteira para o resumo, e agora os
    `SessionExercise` dela seguem junto.
  - Mutação: tirar o emparelhamento por ordinal, comparar aquecimento, emparelhar por posição,
    pagar os dois blocos do mesmo exercício com o primeiro, sumir com o exercício largado, ler a
    série anterior com o snapshot de hoje (volume **e** texto), comparar série inexistente contra
    zero, abrir/fechar as séries e esconder a linha de volume de um exercício sem carga — **todas
    matam** teste.
  - Achado pela mutação: formatar a série anterior com o snapshot de hoje não quebrava nada até
    existir um teste com halteres de um lado e barra do outro. Sem ele, o "/halter" sumia da linha
    de antes sem ninguém notar.
  - APK de release: 3.373.699 → 3.390.427 bytes (**+16 KB**).
  - `TestGymApplication` passou a ter um **relógio móvel** (no mesmo instante do fixo). Sem isso
    duas sessões do mesmo treino num teste compartilham o `started_at` e nenhuma é "a anterior" da
    outra — a consulta pede estritamente mais antiga.
- ⬜ **Validar no aparelho**: a tabela de comparação com um treino longo e a rolagem com todas as
  séries abertas.
- ✅ **HIS-06 — avaliação 1–5** no resumo da finalização **e no detalhe de qualquer sessão
  concluída**, gravada a cada toque e removível tocando de novo (ADR-0041 estende a
  imutabilidade: a nota é comentário de quem treinou, não medição). O mesmo
  `view_session_rating` serve as duas telas; a margem lateral saiu do layout e passou para o
  diálogo, que é quem precisa dela. Se a gravação falhar, a tela **volta** para o que está no
  banco e avisa — nota acesa que não está gravada é mentira.
  - Mutação: mostrar sem gravar, gravar zero ao limpar e **deixar o listener ligado enquanto o
    valor guardado é aplicado** (que faria cada redesenho regravar o que acabou de ler) — todas
    matam teste.
- ✅ **Observação em texto da sessão** no mesmo card (a coluna `notes` já existia desde a v1 —
  **sem migração**). Grava ao perder o foco e ao pausar a tela; em branco vira `NULL`; visitar a
  tela e sair não grava nada.
  - A observação **não** ganhou campo próprio em `SessionDetail`: ela já viajava no
    `SessionHeader`, e duplicá-la criaria duas fontes para o mesmo fato. `withNotes` reconstrói
    pelo header.
  - Mutação: não gravar ao sair, não gravar ao perder o foco, guardar branco como string vazia
    (no repositório **e** no ViewModel, cada um provado no seu nível) e regravar uma observação
    inalterada a cada pausa — **todas matam** teste.
  - APK de release: 3.390.827 → 3.394.563 bytes (**+4 KB**).
  - Dois sobreviventes ensinaram algo: as duas normalizações de branco se **mascaravam**
    mutuamente, e a asserção sobre `updated_at` só vale com o relógio andando entre a gravação e
    a verificação. Ambas as coisas foram corrigidas nos testes, não no código.
- ✅ **HIS-05 — excluir uma sessão do histórico**: menu da linha, confirmação que nomeia a sessão,
  exclusão soft (`deleted_at`) para poder sincronizar (ADR-0041).
  - ✅ **A lacuna registrada foi fechada:** o `PREVIOUS_SETS_SQL` agora passa pela sessão dona dos
    sets e exige que ela seja minha, não excluída e `COMPLETED`. O ponteiro continua congelado no
    início (ADR-0033) — o que mudou é que *se ele ainda conta* é perguntado na leitura, em vez de
    re-resolver o ponteiro, que seria uma segunda regra podendo divergir desta.
  - Mutação: tirar o filtro faz o teste novo (`aSessionTakenOutOfTheHistoryStopsBeingTheAnterior`)
    falhar — e só ele.
- ⬜ **Validar no aparelho**: a lista com muitas sessões e a rolagem do detalhe de uma sessão longa.

### Fase 5 — Progresso 🟡
- ✅ **PRG-04 — aba Progresso** com estatísticas de uma semana ou de um mês: treinos, séries,
  repetições, volume de carga, tempo efetivo, e **séries por grupo muscular** separadas em
  *principal* e *auxiliar*. Setas limitadas pelos dados (do primeiro ao último dia treinado), e o
  mês/semana sempre pelo `local_date` vivido.
  - **Sem esquema novo e sem dependência nova.** Nada de kg por músculo: os 400 kg de um supino não
    se dividem entre peito e tríceps de forma honesta, e séries por semana é o número que o treino
    usa.
  - **Uma consulta observada.** Só "quais sessões estão neste período" é observado; o resto é
    calculado dela na thread de disco, e o `switchMap` garante que um cálculo lento não caia em
    cima de um mais novo. Os **limites das setas** são lidos no **mesmo** passe que os números
    (`ProgressSnapshot`), então nunca há seta habilitada por uma leitura com números de outra.
  - **Uma consulta por sessão do período**, de propósito: o total honesto é a §9 aplicada série a
    série, que o SQL não expressa, e uma segunda implementação em SQL acabaria discordando do
    número que cada tela de finalização mostrou. Uma semana são três a seis sessões.
  - Mutação: aquecimento contando para o músculo, série não feita contando, drop-set contando como
    três, parear por posição, resolver para o subgrupo em vez do grupo, papel "último vence" em vez
    de "principal vence" (provado **nas duas ordens**, porque o SQL não promete ordem), extremos do
    período excluídos, agrupar por `started_at`, ler só a primeira sessão, setas sempre habilitadas,
    o botão Semana/Mês inerte, e um papel que não aconteceu sendo dito — **todas matam** teste.
  - Dois sobreviventes **mantidos com motivo**: (a) o filtro `deleted_at` em
    `observeSessionIdsBetween` é redundante, porque a leitura do cabeçalho já descarta a sessão
    excluída — mas é a mesma regra enunciada na sua própria camada, como todo o resto do DAO, e uma
    consulta que devolvesse sessões excluídas seria uma armadilha para o próximo a usá-la; (b) o
    `DISTINCT` da consulta de músculos é redução de linhas, não garantia de correção — quem garante
    é o domínio, que indexa por (exercício, grupo).
  - **O gráfico desta aba entrou depois**, com a ADR-0042 (`Canvas`, sem biblioteca): sessão a
    sessão dentro do período, volume / séries / repetições. A lista de músculos continua sem
    barra, e isso é sobre ela: duas contagens por músculo não dividem uma escala entre si nem
    com o total de séries, então uma barra ali seria um comprimento que não representa nada.
- ✅ **PRG-03 — tela de progresso por exercício**, pelo botão "Ver meu progresso" no detalhe do
  exercício: os recordes da §10 em cima, a lista sessão por sessão embaixo. **Sem esquema novo e
  sem dependência nova** — os recordes são derivados do histórico, como a §10 permite.
  - **Uma leitura só**, não uma consulta observada: o histórico é imutável (ADR-0036).
  - A **base da carga** (por halter ou total) viaja com cada ponto e com o recorde, porque é do
    snapshot da sessão. Sem ela a tela publicaria 20 kg onde a pessoa levantou 20 kg em cada mão.
  - Mutação: linha de base não dita, carga de halteres sem o "/halter", sessões da mais antiga
    para a mais nova, selo também para "mais reps naquela carga", exercício sem carga que não diz
    que não tem recorde, lista de cargas sem limite, e o resto da lista em silêncio — **todas
    matam** teste. No domínio: o ponto e o recorde perdendo a base, as duas bases colapsando numa
    chave, e o desempate da ordenação removido — **todas matam**.
  - **Pendência de produto anotada, não resolvida em silêncio:** a §10 compara "a carga exata em
    gramas", e com isso 12 kg por halter **empata** com uma barra de 12 kg, apesar de ser o dobro
    do trabalho. Implementado como a §10 está escrita. Misturar bases no mesmo exercício é raro
    (normalmente são dois exercícios diferentes do catálogo), mas se for para mudar a regra, muda
    na §10 primeiro.
  - ⬜ **Validar no aparelho**: o Robolectric mede texto a **1 px por caractere**, então os testes
    desta tela provam o conteúdo e a estrutura e **não provam o layout**. Checar no aparelho se o
    selo "Recorde" cabe ao lado da data com fonte ampliada, e a tela com um exercício de ~50
    sessões.
- ✅ **PRG-02 — filtros**, completo: **últimas 5 / 10 / 30 / Tudo** na tela por exercício e
  **período personalizado** na aba Progresso. As regras moram no domínio (`ProgressWindow` e
  `TrainingPeriod.Kind.CUSTOM`), não no widget: quais filtros existem é regra de produto.
  - **Os recordes ficam fora da janela** de propósito, e a tela diz isso em palavras.
  - Mutação: a lista ignorando a janela, janela inútil seguindo clicável, sessões escondidas em
    silêncio, o aviso dizendo o total no lugar do mostrado, janela igual ao total contando como
    filtro, e a janela pegando as **primeiras** sessões em vez das últimas — **todas matam** teste
    (as duas últimas no domínio e na tela).
  - O **período personalizado** usa o seletor de intervalo do Material (sem dependência nova) e
    anda o tamanho do próprio intervalo. O botão "Período" **pergunta** em vez de trocar sozinho,
    porque duas datas não se deduzem do dia na tela, e cancelar devolve o botão ao período real.
  - **A conversão do seletor é UTC** (`ui/common/PickedDays`), e isso tem história: o Material
    entrega milissegundos UTC, e lê-los no fuso do aparelho tira um dia de quem está a oeste de
    Greenwich. O teste de fluxo do seletor roda **de propósito em São Paulo**: o padrão do
    Robolectric é UTC, que é o único fuso onde a leitura certa e a errada dão o mesmo resultado —
    sob ele o teste passaria com o bug dentro.
  - Mutação (personalizado): intervalo andando uma semana em vez do próprio tamanho, o botão
    "Período" nunca acendendo, "Período" trocando sozinho em vez de perguntar, cancelar deixando
    o botão mentindo, e a data do seletor lida no fuso do aparelho — **todas matam** teste.
- ✅ **PRG-01 — gráficos**: um por exercício (carga, volume ou repetições por sessão) e um do
  treino (volume, séries ou repetições por sessão do período, na aba Progresso). A mesma `View`
  desenha os dois. Linha de carga, volume ou repetições por sessão,
  desenhada em `Canvas`. **Nenhuma dependência nova** — a decisão que estava pendente desde a
  PRG-04 virou a **ADR-0042**, com as alternativas reais (MPAndroidChart sem manutenção, Vico
  exigindo Compose, `WebView` com JS) e o porquê de cada uma não servir.
  - O desenho é **renderizado de verdade no teste** (Robolectric com `GraphicsMode.NATIVE`) e os
    PNGs ficam em `app/build/chart-previews/`. Foi olhando para eles que apareceram dois defeitos
    que nenhum teste pegava: o marcador da sessão mais nova **fatiado** pela borda direita e o
    rótulo do ponto mais alto desenhado **por cima do topo**. Os dois agora têm teste — a view é
    desenhada com margem em volta e **nada pode ser pintado fora dela**.
  - Mutação: uma sessão virando tendência, bases misturadas desenhando uma linha só, o gráfico
    ignorando a janela, halo inventado para repetições, medida toda zerada desenhando reta no
    zero, a leitura não dizendo que é recorde, e os três insets de geometria removidos — **todas
    matam** teste.
  - No gráfico do treino as medidas são volume / séries / repetições: **não há "carga de uma
    sessão"** honesta. Os pontos vêm da mesma leitura que os totais acima deles — para isso o
    `local_date` entrou na projeção do cabeçalho, porque o domínio tem o relógio da sessão e não
    o fuso dela, e rotular pelo fuso do aparelho moveria o passado quando o telefone viaja.
    Mutação: um treino virando tendência, período sem volume desenhando reta no zero, séries e
    reps trocadas, a fala com data abreviada (que fazia "28 set.." com dois pontos finais) e o
    motivo não dito quando não dá para desenhar — **todas matam** teste.
  - ⬜ **Validar no aparelho**: o Robolectric mede texto a 1 px por caractere, então o PNG prova
    a geometria do desenho e **não** prova que os rótulos cabem com fonte real. Checar com fonte
    ampliada e um exercício de ~50 sessões.
- ✅ **PRG-05 — Peso corporal** (30/11/2026): banco na **versão 5** (`body_metric_definition` com
  `body_weight` semeado em gramas `unit = "g"`, `body_measurement` com `deleted_at`/sync e
  `body_metric_value` com CASCADE + índice único `(measurement_id, metric_id)`), regras puras no
  `:domain` (`domain.body`), repositório concreto com isolamento por usuário, entrada na toolbar de
  Progresso (`menu_progress`, sem ícone), criação/edição com `PickedDays` (UTC seguro) e
  `WeightUnit` (`kg`/`lb`), exclusão lógica com confirmação, variação neutra com linha de base na
  1ª medição, janela `ProgressWindow` com contagem explícita e gráfico em `Canvas` reaproveitando
  `SessionChartView` (ADR-0042).
  - Mutação (**15/15 mortas**): limites inferior/superior e normalização de branco em
    `BodyWeightRules`; delta inventado do zero na 1ª medição, linha de tendência com 1 ponto e
    fatiamento pelos primeiros N em `BodyWeightHistory`; filtros `deleted_at` (leitura e
    `softDelete`) e `owner_user_id` em `BodyMeasurementDao`; `SyncStatus.SYNCED` em
    `BodyMeasurementRepository`; índice único omitido em `MIGRATION_4_5`; gráfico com 1 ponto,
    unidade fixa `KILOGRAM` e omissão do aviso de janela em `BodyWeightFragment`; leitura do seletor
    no fuso do aparelho em `BodyWeightEntrySheet` — **todas matam** teste.
- ⬜ **Validar no aparelho (PRG-05 / v5):** migração v4 → v5 no SQLite real via
  `MigrationOnDeviceTest` atualizado, entrada `"Peso corporal"` na toolbar de Progresso e fluxo
  completo de `BodyWeightFragment` / `BodyWeightEntrySheet` com teclado real e fonte ampliada a
  360 dp.
- ✅ **Histórico de recordes (`personal_record`, §10)** (30/11/2026): banco na **versão 6**
  (`personal_record` com FKs `exercise` `NO ACTION`, `workout_session` `CASCADE` e `set_log`
  `SET NULL`, mais `load_basis` por marco e `MigrationTest` v1 → v6), cálculo único no `:domain`
  (`PersonalRecordHistory`, compatível com API 28+, considerando etapas concluídas de drop-set em
  `MAX_WEIGHT`, excluindo aquecimentos e empates, marcando a 1ª ocorrência como `is_baseline`, e
  chaveando "mais reps com a carga X" por `(gramas, loadBasis)`), backfill único para sessões
  pré-v6 (`app_metadata.pr_history_version`), gravação automática na finalização
  (`ActiveSessionRepository.finish`), recálculo atômico na exclusão lógica de sessão
  (`HistoryRepository.delete`), histórico cronológico em `ExerciseProgressFragment` (mais recentes
  primeiro, limite inicial de 10 com expandir/recolher, fora da janela `ProgressWindow` e oculto
  para peso corporal puro), e celebração apenas de superações reais no diálogo de finalização e no
  detalhe da sessão (cartão de PRs + selo `"PR"` por exercício em `SessionDetailFragment`,
  preservando `load_basis` `/halter` e `WeightUnit` `kg`/`lb`).
  - **Pergunta aberta #1 mantida como especificada na §10:** comparação exata em gramas preservada
    sem alteração silenciosa, com `load_basis` exibido no registro.
  - Mutação (**15/15 mortas** via `mut.py`): empate (`>=`) em `MAX_WEIGHT`, `isBaseline = false` na
    1ª ocorrência, ignorar `loadBasis` na chave de `MAX_REPS_AT_WEIGHT`, pular segmentos de drop-set
    em `MAX_WEIGHT` e incluir aquecimento em `PersonalRecordHistory`; pular gravação na finalização e
    vazar linha de base no resumo em `ActiveSessionRepository`; pular recálculo ao excluir sessão em
    `HistoryRepository`; remover filtro `is_baseline = 0` e guarda `deleted_at IS NULL` em
    `PersonalRecordDao`; omitir `index_personal_record_session_id` em `MIGRATION_5_6`; inverter
    ordem do histórico em `ExerciseProgressFragment`; omitir selo `"PR"` em `SessionDetailFragment`;
    e suprimir `/halter` ou fixar `KILOGRAM` em `PersonalRecordFormatter` — **todas matam** teste.
- ⬜ **Validar no aparelho (Histórico de recordes / v6):** migração v5 → v6 no SQLite real via
  `MigrationOnDeviceTest`, histórico de PRs em `ExerciseProgressFragment` e cartão/selo de PR em
  `SessionDetailFragment` e no diálogo de finalização a 360 dp com fonte ampliada e TalkBack.
- ✅ **1RM estimado (Epley, ≤ 10 reps, §10 / Q6)** (30/11/2026): sem migração (derivado puro no
  `:domain` em `EstimatedOneRm`, compatível com API 28+).
  - Fórmula de Epley (`carga × (1 + reps / 30)`) apenas para `1 ≤ reps ≤ 10` (valor exato em 1
    rep), ignorando aquecimento, exercícios por peso corporal e tempo, e usando
    `min(repsLeft, repsRight)` em séries unilaterais por lado (`PER_SIDE`).
  - Exibido em `ExerciseProgressFragment` sempre rotulado `"estimado"` (`1RM estimado · Epley`)
    com a série de origem (`carga × reps · data`), ou com nota explícita de indisponibilidade quando
    só existem séries acima de 10 reps.
  - Mutação (**4/4 mortas** via `mut.py`): guarda `reps > MAX_REPS` (`> 10`), divisor `30.0d → 20.0d`
    e retorno exato em `1` rep em `EstimatedOneRm`; omissão da linha em `ExerciseProgressFragment`.
- ⬜ **Validar no aparelho (1RM estimado):** linha de `1RM estimado` e nota de indisponibilidade (> 10
  reps) em `ExerciseProgressFragment` com fonte ampliada a 360 dp.
- ⬜ **Validar no aparelho**: a lista de grupos musculares com fonte ampliada a 360 dp, e o
  desempenho de um mês com muitas sessões (uma consulta por sessão).

### Fase 6 — Rotinas 🟡
- ✅ **Engine pura no `:domain` (`domain.routine`, ADR-0043)** (29/11/2026): regras de rotina
  semanal fixa (`ROU-01`, sem deslizar) e ciclo de N dias (`ROU-02`), eventos *append-only*
  `SHIFT`/`SKIP`/`SUBSTITUTE` com prévia antes/depois (`SchedulePreview`, sem reescrever o
  passado), resumo do próximo treino (`NextWorkoutSummary`, `ROU-03`), separação entre
  consistência (`ConsistencyMetrics`) e aderência (`AdherenceMetrics`, com percentuais `null` quando
  há 0 dias decididos, descanso/reagendado mantendo aderência, `SKIP` quebrando em Q2 e extra em
  descanso em Q3), metas semanais (`WeeklyGoal`/`WeeklyGoalProgress`, `ROU-05`) e cálculo do
  próximo lembrete (`RoutineReminderPolicy`, `ROU-04`). Compatível com API 28+ e banco v4.
  - Mutação (**18/18 mortas**): `WEEKLY` aceitando != 7 slots, rotina só de descanso, slot antes
    de `anchorDate`, `WEEKLY` permitindo `SHIFT` na prévia, `SKIP` aceito em descanso, `SHIFT +k`
    avançando ciclo sem adiar, `SHIFT -k` ignorando `deferredRemaining`, `SKIP` movendo ciclo,
    treino avulso diferente cumprindo slot sem `SUBSTITUTE`, `today` inacabado quebrando sequência
    de consistência, datas futuras entrando na consistência, `RESCHEDULED` deixando de ser aderente,
    `SKIPPED` deixando de quebrar aderência, percentuais inventando `0%` com 0 dias decididos,
    meta quebrando na semana atual em aberto, meta contando antes de `startsOn` e lembrete
    disparando no limite exato `now == triggerAt` — todas matam `:domain:test`.
- ✅ **Persistência v7, repositórios concretos e lembretes via WorkManager (`ADR-0044`)**
  (30/11/2026): banco na **versão 7** (`routine`, `routine_slot` com índice único
  `(routine_id, day_index)` e `CASCADE`, `routine_adjustment` *append-only* com `SET NULL` em
  `workout_session`, `goal`, e colunas anuláveis `workout_session.routine_id/.routine_date`;
  `MigrationTest` v1 → v7 e `SessionRecoveryTest` verdes; `MigrationOnDeviceTest` atualizado para
  v7), `GoalKind` no `:domain`, repositórios concretos (`RoutineRepository` com leitura atômica única
  de painel `HomeDashboard` e transações `advanceAndStart`/`substituteAndStart`, além de
  timestamp monotônico para ajustes consecutivos no mesmo milissegundo via `recordShift`/`recordSkip`,
  e `GoalRepository` com exclusividade por `kind` e isolamento por usuário), atualização automática
  de lembretes ao salvar/ajustar rotina, concluir ou excluir sessão, e agendamento via
  `androidx.work:work-runtime` (`2.12.0`, `RoutineReminderScheduler` + `RoutineReminderWorker` com
  revalidação de dia `PENDING` e cheque seguro de `POST_NOTIFICATIONS` na API 33+, testado com
  `WorkManagerTestInitHelper` e `TestWorkerBuilder`). Custo medido no APK release (R8): +240.767
  bytes (~+235 KB).
  - Mutação (**14/14 mortas** via `mut.py`): omitir índice único `index_routine_slot_routine_id_day_index`
    e `index_workout_session_routine_id` em `MIGRATION_6_7`; remover `deleted_at IS NULL` e guarda
    `owner_user_id` em `RoutineDao`; remover `owner_user_id` em `GoalDao`; omitir `deactivateAll`,
    marcar `SyncStatus.SYNCED`, pular `RoutineEngine.previewAdjustment`, quebrar atomicidade em
    `advanceAndStart` e omitir `sessionId` em `substituteAndStart` (`RoutineRepository`); omitir
    `routine_date` e pular `routineReminders.refreshSync()` (`ActiveSessionRepository`); pular
    `gateway.cancel()` (`RoutineReminderScheduler`); e remover guarda `DayStatus.PENDING`
    (`RoutineReminderWorker`) — **todas matam** teste.
- ✅ **Telas da Fase 6 (`ROU-01`..`ROU-05` UI)** (30/11/2026, JVM/Robolectric/Espresso):
  - `RoutineListFragment` / `RoutineListAdapter` (`ListDiffing.config` no `diskIO` + sem
    animação de mudança) e `RoutineEditorFragment` / `RoutineEditorViewModel` para criar, editar,
    ativar/desativar e excluir rotinas semanais fixas (`ROU-01`) e cíclicas de N dias (`ROU-02`),
    configurar lembrete (`ROU-04`: liga/desliga, horário `HH:mm` e antecedência) e escolher data
    âncora via `MaterialDatePicker` + `PickedDays` (UTC seguro).
  - `HomeFragment` / `HomeViewModel` (refresh automático na virada do dia em `onResume`) com cartão
    **"Próximo treino"** (`ROU-03`: iniciar planejado ligado à sessão, adiantar `-k`, remarcar
    `+k`, pular e treino diferente como substituição ou extra — prévia antes/depois obrigatória
    via `SchedulePreviewFormatter` antes de mutar o cronograma), cartão **Frequência** (§12.3) com
    **Consistência** e **Aderência** separadas (sem inventar `0%` em zero dias decididos) e cartão
    **Meta semanal** (`ROU-05`) com validação `1..14`, progresso da semana e remoção confirmada.
  - Mutação (**12/12 mortas** via `mut.py` contra `RoutineAndGoalFlowTest`): remover guarda
    `summary.canAdvance()` em `showAdvance`; pular diálogo de prévia ao pular (`SKIP`), remarcar
    (`RESCHEDULE`) ou substituir (`SUBSTITUTE`); inventar `"0%"` com zero dias decididos; ocultar
    resumo de consistência ou progresso de meta semanal; iniciar planejado sem vincular à rotina;
    forçar `RoutineKind.WEEKLY` ao selecionar ciclo; ignorar toggle do lembrete (`false`); ler
    `MaterialDatePicker` no fuso do sistema; e excluir rotina sem diálogo de confirmação — **todas
    matam** teste.
- ⬜ **Validar no aparelho (Fase 6 / v7 / WorkManager / UI):** migração v6 → v7 no SQLite real via
  `MigrationOnDeviceTest`, disparo real do `RoutineReminderWorker` em segundo plano / Doze / após
  reboot, comportamento com `POST_NOTIFICATIONS` negado, abertura do seletor de data
  (`MaterialDatePicker`) + teclado numérico para horário/antecedência/meta, e layout a 360 dp com
  fonte ampliada e TalkBack em `HomeFragment`, `RoutineListFragment` e `RoutineEditorFragment`.

### Fase 7 — Conquistas ✅ (código/JVM)
- ✅ **Catálogo, engine pura e persistência v8** (30/11/2026): pacotes `domain.achievement` (API
  28+, monotonicidade Q5 sem revogação ao apagar sessões), tabelas `achievement_definition`,
  `achievement_tier` e `user_achievement` (`ON DELETE SET NULL` em `session_id`, índice único
  `(owner_user_id, tier_id)` em `MIGRATION_7_8`), semente determinística para todas as 6
  categorias (`BundledAchievements`, 9 definições × 4 níveis = 36 medalhas), cálculo via
  `AchievementRepository` reaproveitando `SessionVolume`, `ConsistencyMetrics`, `AdherenceMetrics` e
  `PersonalRecordDao`, e avaliação automática ao finalizar em `ActiveSessionRepository.finish`.
- ✅ **UI de conquistas** (30/11/2026): resumo de finalização e `HIS-01` (`SessionDetailFragment` /
  `item_history_summary.xml`) com cartão dedicado, entrada `"Conquistas"` em `menu_progress` e tela
  `AchievementsFragment` com contagem total, filtro por categoria e progresso até o próximo nível.
- **Mutação (10/10 mortas via `mut.py`):** `AchievementEvaluator` (`>=` → `>`, remoção da guarda
  Q5 `prior != null`, `EXERCISE_MAX_WEIGHT_GRAMS` retornando 0), `ExercisePlanUpdate`
  (`TECHNIQUE_NOT_FOR_EXERCISES`), `TemplateMapper` (`techniqueId` perdido),
  `ActiveSessionRepository` (`techniqueId` perdido no snapshot e omissão de
  `evaluateAndUnlockSync`), `HistoryRepository` (`findUnlockedBySessionSync` omitido),
  `ActiveSessionFragment` (ocultação no resumo final) e `AchievementsViewModel` (ignorar filtro por
  categoria). Testado em `AchievementEvaluatorTest`, `TemplateDraftTest`,
  `AchievementRepositoryTest` e `AchievementsAndPyramidFlowTest`.
- ⬜ **Validar no aparelho (Fase 7 / v8 / Técnicas de exercício):** migração `v7 → v8` no SQLite
  real via `MigrationOnDeviceTest`, diálogo de finalização com múltiplas conquistas, barra de menu
  com `"Conquistas"` + `"Peso corporal"` na aba Progresso e layout de `AchievementsFragment` a
  360 dp com fonte ampliada e TalkBack.

### Fase 8 — Backend ✅ (código / JVM + PostgreSQL via Testcontainers)
- ✅ **Fundação Spring Boot 4.1.3 + PostgreSQL 17 + Flyway + OpenAPI (`backend/`, ADR-0045):**
  - Build Maven com Maven Wrapper (`backend/mvnw`, `backend/mvnw.cmd`, Java 21, ADR-0021),
    `backend/.env.example`, `backend/compose.yaml`, `application.yml` estritamente por variáveis de
    ambiente (sem segredos nem fallbacks inseguros; Swagger UI desligado por padrão; Actuator
    expondo apenas `health`) e job `backend` independente em `.github/workflows/ci.yml`.
  - Migração Flyway `V1__create_identity_tables.sql` (`app_user`, `user_credential`, `refresh_token`,
    `email_verification_token`, `password_reset_token`) validada por `hibernate.ddl-auto: validate`
    e testada em PostgreSQL 17 real (`FlywayMigrationTest`).
  - Módulo `shared` (`Ids` UUID v7 RFC 9562, `DomainException`, `ClockConfig`, `OpenApiConfig`,
    `SecurityConfig`, `ApiExceptionHandler` em RFC 7807 `ProblemDetail`) e módulo `identity`
    (`web` → `application` → `domain` → `persistence`):
    - Cadastro, login por e-mail/senha (`DelegatingPasswordEncoder`, guarda de tempo constante para
      conta ausente), verificação de e-mail (`verify-email` e `resend`), recuperação de senha com
      anti-enumeração (`password-reset/request` + `confirm` revogando todos os refresh tokens),
      login Google via `NimbusJwtDecoder.withJwkSetUri` (validando assinatura RS256, emissor,
      audiência e `email_verified = true`, com criação/vinculação de conta) e `GET /api/v1/me`.
    - Access tokens JWT HS256 curtos (15 min) + refresh tokens opacos de 256 bits armazenados apenas
      como hash SHA-256, com rotação, `logout` por família, `logout-all` e revogação da família
      inteira em `Propagation.REQUIRES_NEW` (`RefreshTokenRevocationService`) ao detectar reuso.
  - Contrato REST versionado em [`api/openapi.yaml`](../api/openapi.yaml) verificado em toda
    execução por `OpenApiContractTest`.
  - **Revisão adversarial (ADR-0028):** corrigidos 4 achados (`F-BE-1` `produces = application/json`
    nos controllers para o OpenAPI, `F-BE-2` `@Modifying(flushAutomatically = true, clearAutomatically = true)`
    nas bulk updates JPA, `F-BE-3` `saveAndFlush` + captura de `DataIntegrityViolationException` em
    `register` e teste de conta Google adicionando senha no reset, `F-BE-4` Swagger UI desabilitado
    por padrão); refutadas 2 hipóteses (`logout` vazar existência de token e `LoggingEmailDispatcher`
    registrar token ou e-mail).
  - **Mutação (11/11 mortas via Testcontainers + Surefire):** pular `revokeFamily` em reuso,
    remover `Propagation.REQUIRES_NEW`, pular `revokeAllActiveByUserId` no reset de senha, pular
    `passwordEncoder.matches` no login, vazar 404 em `requestPasswordReset`, pular
    `markEmailVerified`, aceitar `emailVerified == false` no Google, devolver token cru no
    `TokenHasher`, remover teto de 72 bytes UTF-8 no `PasswordPolicy`, pular `toLowerCase(Locale.ROOT)`
    em `EmailAddress` e alterar summary do OpenAPI em `AccountController` — **todas matam** a suíte.
- **Pendência operacional / Prontidão local e produção (`backend/`, ADR-0048, 02/12/2026):**
  - ✅ `backend/Dockerfile` multi-stage (build JDK 21 → runtime JRE 21 com usuário não-root `flowgym` e `HEALTHCHECK`), `backend/.dockerignore`, `backend/compose.yaml` (`postgres:17-alpine` + `api`) e `backend/.env.example` atualizados.
  - ✅ Página pública HTML `GET /s/{code}` (`PublicSharePageController`, `@Hidden`, escape XSS via `HtmlUtils.htmlEscape`, headers CSP/`nosniff`/`no-referrer`/`no-store`, status `200`/`404`/`410 Gone` e botão `flowgym://share/{code}` sem expor token opaco) e `GET /.well-known/assetlinks.json` (`WellKnownController` + `AppLinksProperties` com validação SHA-256 por env).
  - ✅ Rate limiting em memória por janela deslizante (`PublicRateLimiter` + `PublicEndpointRateLimitFilter`, `20 req/60s` em `POST /api/v1/auth/*` e `60 req/60s` em `GET /api/v1/shares/{codeOrToken}` e `GET /s/{code}`, ignorando `X-Forwarded-For` por padrão, resposta `429` + `Retry-After`). Portão backend: **48 testes** (`OpenApiContractTest` verde, 0 avisos).
  - **Mutação (6/6 mortas via Testcontainers/Surefire):** remover `HtmlUtils.htmlEscape` em `PublicSharePageController`, retornar `404` em vez de `410` para `SHARE_REVOKED`, omitir `Content-Security-Policy`, retornar sempre `allowed=true` em `PublicRateLimiter`, confiar em `X-Forwarded-For` sem `trustForwardedFor` em `PublicEndpointRateLimitFilter` e desativar validação regex SHA-256 em `AppLinksProperties` — **todas matam** teste.
- ⬜ **Validar em servidor local / nuvem + aparelho (ADR-0048):** subir `docker compose up --build -d` contra aparelho/domínio HTTPS, configurar SMTP real (`EmailDispatcher`), testar abertura de `https://<host>/s/{code}` no navegador do celular levando ao app (`flowgym://share/{code}`) e validar `/.well-known/assetlinks.json` com a fingerprint da keystore de release.

### Fase 9 — Sync ✅ (código / JVM + PostgreSQL via Testcontainers)
Conforme [`SYNC.md`](SYNC.md) e **ADR-0046**:
- ✅ **Domínio puro e banco local Room v8 → v9:**
  - Pacote `io.github.thiagojosetj.gym.domain.sync` compatível com API 28+ (`SyncEntityType`,
    `ConflictStrategy`, `SyncConflictRules`: estratégias distintas por tipo — cópia não destrutiva em
    template/exercício personalizado/rotina, arquivamento local em sessão, aviso em medição corporal,
    LWW em metas/configurações e união por UUID em eventos *append-only*).
  - Migração `MIGRATION_8_9` criando `sync_state` (`scope`, `cursor`, `last_success_at`,
    `updated_at`) e `sync_conflict`, além da coluna `sync_status TEXT NOT NULL DEFAULT 'PENDING'` em
    `routine_adjustment`, `personal_record` e `user_achievement`, com `9.json` exportado, `MigrationTest`
    (`v1→v9`) e `SessionRecoveryTest` verdes, e `MigrationOnDeviceTest` atualizado para **v9**.
- ✅ **Backend Flyway V2 + Sync & Catálogo (`backend/`):**
  - `V2__create_sync_and_catalog_tables.sql` (`catalog_release` com semente idempotente v3,
    `sync_aggregate` JSONB com `server_version BIGINT` e `deleted_at` para tombstones por 90 dias,
    `sync_event` *append-only*, `change_log` por usuário e `sync_user_retention` com `min_valid_cursor`).
  - Endpoints `/api/v1/catalog`, `/api/v1/sync/push` e `/api/v1/sync/pull` (push antes de pull,
    otimismo por `baseVersion`, idempotência por UUID, recusa explícita de sessão `ACTIVE`, ressincronização
    quando o cursor expira e job de expurgo de tombstones via `TombstonePurgeService`).
  - Contrato atualizado em [`api/openapi.yaml`](../api/openapi.yaml) e validado por `OpenApiContractTest`
    e `SyncIntegrationTest` / `CatalogIntegrationTest` contra PostgreSQL 17 real (Testcontainers).
- ✅ **Cliente HTTPS Android, Keystore, `SyncEngine` e UI de Conta (`android-app/`):**
  - `UrlConnectionHttpTransport` + `FlowGymApiClient` + `network_security_config.xml` (release exige
    HTTPS estrito e bloqueia cleartext; debug permite apenas loopback `10.0.2.2`/`127.0.0.1`/`localhost`).
  - `SecureTokenStore` cifrando sessão com AES-256-GCM (`AndroidKeyStore` em `noBackupFilesDir`,
    exclusão de backup/transferência e recuperação segura limpando arquivo corrompido).
  - `SyncEngine` (refresh automático em 401, push antes de pull excluindo sessões `ACTIVE`, guarda
    atômica `updated_at == pushedUpdatedAtMs` antes de marcar `SYNCED`, ressincronização completa e
    expurgo local de tombstones ausentes no snapshot, atualização read-only de catálogo), `SyncScheduler` /
    `SyncWorker` (`WorkManager` com `NetworkType.CONNECTED` e backoff exponencial, acionado ao finalizar
    treino e em conta autenticada) e `AccountRepository` + UI em `SettingsFragment` (cadastro, login
    e-mail/senha e Google, escolha explícita entre mesclar dados locais ou manter perfil separado, logout
    com opção de manter cópia local ou limpar conta autenticada restaurando o perfil local, e caixa de
    resolução de conflitos).
- **Mutação (21/21 mortas — 4 `:domain`/migração + 6 backend + 11 Android sync/HTTP/WorkManager/conta):**
  `SyncConflictRules` (estratégias e guarda de timestamp), `MIGRATION_8_9` (índice), `SyncService`
  (rejeitar `ACTIVE`, `baseVersion`, deduplicação de eventos, aviso de conflito em medição, `minValidCursor`,
  catálogo `upToDate`), `SyncDao` (guarda `updated_at` e filtro `!= 'ACTIVE'`), `SyncEngine` (push before pull,
  `CONFLICT_COPY`, `SERVER_WINS_ARCHIVE_LOCAL`, reconciliação de snapshot, refresh em 401), `SyncScheduler`
  (`NetworkType.CONNECTED`), `UrlConnectionHttpTransport` (bloqueio de `http://` em release) e
  `AccountRepository` (`KEEP_SEPARATE_PROFILE` e `wipeUserData` no logout).
- **Revisão adversarial (ADR-0028):** auditoria em `:domain` e `:app` confirmou 0 ocorrências de APIs
  proibidas na API 28+ (`List.of`, `Map.of`, `Set.of`, `isBlank`, `strip`, `LocalDate.ofInstant`),
  0 logs com tokens/PII e ausência de `INSERT OR REPLACE` com cascata no `SyncAggregateCodec`.
- ⬜ **Validar no aparelho (Fase 9 / v9 / Sync):**
  - Migração real `v8 → v9` via `MigrationOnDeviceTest` (`v1→v9 .. v8→v9`) e backup WAL antes de atualizar.
  - Geração/rotação real da chave AES-256-GCM no `AndroidKeyStore` (e limpeza em caso de chave invalidada).
  - Disparo real do `SyncWorker` (`WorkManager` com `NetworkType.CONNECTED` e backoff exponencial em Doze)
    e sincronização HTTPS ponta a ponta entre dois aparelhos reais com o backend rodando.
  - Fluxos de conta (cadastro, login/Google, diálogo de mesclagem, logout mantendo/limpando dados e lista
    de conflitos) a 360 dp com fonte ampliada e TalkBack, além do APK release (R8) em execução real.

### Fase 10 — Compartilhamento ✅ (código/JVM/Testcontainers; pendente no aparelho)
- ✅ **ADR-0047 + Regras puras em `:domain.sharing` (02/12/2026):**
  `ShareLinkParser` (códigos sem `0/1/I/L/O`, deep links `flowgym://share/...` e links HTTPS
  `/s/...`, fallback neutro `https://flowgym.example` pela ADR-0049), `ShareSanitizer` (whitelist sem histórico/PII, cargas e observações
  `false` por padrão), `ShareImportPlanner` (novos UUIDs, `TemplateOrigin.IMPORTED`, rotina importada
  inativa e `SyncStatus.PENDING`, criação de exercícios ausentes como personalizados sem sobrescrever
  catálogo) e `QrCodeMatrix` (encoder ISO/IEC 18004 puro em Java, ECC nível M, versões 1..10, **0
  dependências novas** no APK). Compatível com API 28+. **6/6 mutações mortas.**
- ✅ **Backend Flyway `V3` + REST + OpenAPI + Testcontainers (02/12/2026):**
  tabela `share_link` (`V3__create_sharing_tables.sql`), pacote `sharing` (`ShareController`,
  `SharingService`, `ShareCodeGenerator`, `ShareLinkEntity`), endpoints `POST /api/v1/shares`,
  `GET /api/v1/shares`, resolução pública anônima/autenticada `GET /api/v1/shares/{codeOrToken}`
  (`404` inexistente / `410 Gone` revogado ou expirado) e revogação pelo autor
  `DELETE /api/v1/shares/{id}`, contrato em [`api/openapi.yaml`](../api/openapi.yaml) e
  `SharingIntegrationTest` contra PostgreSQL 17 real (imutabilidade após edição, isolamento e
  sanitização). Portão backend verde (**39 testes**, `OpenApiContractTest` OK). **6/6 mutações mortas.**
- ✅ **Android Dados + Deep Links + UI (`QrCodeView`, `SharePublishSheet`, `ShareImportFragment`, 02/12/2026):**
  banco Room mantido na **v9** (sem migração desnecessária), `ShareJsonCodec`, endpoints em
  `FlowGymApiClient`, `ShareRepository` (`AppContainer.sharing`), `QrCodeView` em `Canvas`
  (quiet zone 4 módulos, alto contraste), `SharePublishSheet` (cargas e observações desligadas por
  padrão, cópia, `Intent.ACTION_SEND`, QR Code e revogação com confirmação), `ShareImportFragment` /
  `ShareImportViewModel` (busca manual ou via deep link `flowgym://share/...` e URLs `/s/...`
  coladas manualmente — filtro HTTPS de App Links removido de `AndroidManifest.xml` pela ADR-0049
  até haver domínio próprio —, prévia honesta
  avisando exercícios personalizados e cargas/observações omitidas, importação como cópia e erros
  explícitos para revogado/expirado/não encontrado/offline), e bloqueio de compartilhamento em
  templates arquivados. Portão Android verde (**301** `:domain` + **461** `:app` = **762 testes**,
  `0` falhas, `0` achados bloqueantes no lint XML/SARIF, release APK `4.544.890 bytes`, `+75.861 bytes`).
  **9/9 mutações mortas** (5 no repositório + 4 na UI; total na Fase 10: **21/21 mutações mortas**).
- **Revisão adversarial pós-Fase 10 (02/12/2026, ADR-0028):** auditoria em `:domain.sharing`,
  `sharing` (backend + Android), `api/openapi.yaml` e `app/schemas/` confirmou 0 chamadas proibidas na
  API 28+ nos arquivos da Fase 10 *(nota: a observação inicial sobre `TechniqueCatalog.java` era um
  falso positivo de comentário — o código já usava `Collections.unmodifiableList(...)`, e em
  02/12/2026 entrou o teste `DomainApiCompatibilityTest` protegendo todo o `:domain`)*,
  0 tokens/PII em logs, 0 falhas de preservação R8 em `mapping.txt` e Room mantido em `v9` sem alteração
  nos JSONs de schema `1..9`.
- ✅ **Gestão de links compartilhados no Android (`MySharesFragment`, 02/12/2026):**
  regra pura `ShareLinkStatus` (`ACTIVE`/`EXPIRED`/`REVOKED`, precedência de revogação sobre
  expiração e expiração exata no instante limite, compatível com API 28+ e coberta por
  `DomainApiCompatibilityTest`), `ShareRepository.listAllMyShares` preservando Room **v9**,
  `MySharesViewModel`/`MySharesAdapter` (`ListDiffing`, `setSupportsChangeAnimations(false)`), estados
  explícitos (`AUTH_REQUIRED`, `OFFLINE`, vazio e resumo com plurais pt-BR `one`/`many`/`other`),
  botões de copiar código/link, enviar e revogar com confirmação restritos a links ativos, e entradas
  via `SettingsFragment` (visível só quando autenticado), `TemplateListFragment` e `RoutineListFragment`
  (`SafeNavigation`). Testado em `ShareLinkStatusTest`, `ShareRepositoryTest` e `MySharesFlowTest`.
  - **Mutação (6/6 mortas):** `ShareLinkStatus.of` ignorando `revokedAt`, `expiresAt.isBefore(now)` na
    borda, `listAllMySharesSync` filtrando apenas ativos, `MySharesAdapter` mantendo ações visíveis em
    inativos, `MySharesFragment` revogando sem diálogo de confirmação e `SettingsFragment` exibindo
    `Meus links compartilhados` quando deslogado — **todas matam** teste.
  - **Revisão adversarial (02/12/2026, ADR-0028):** corrigida atomicidade por chave em `PublicRateLimiter`
    (`ConcurrentHashMap.compute`/`computeIfPresent`), `DiffUtilEquals` em `MySharesAdapter` e rolagem
    de `Snackbar` em `AccountFlowTest`; confirmados 0 APIs 30+ em `ui/sharing/*.java`, 0 alterações
    em Room `v9`/`api/openapi.yaml` e retenção de `MySharesFragment`/`MySharesViewModel` em `mapping.txt`
    (APK release: `4.564.310 bytes`, `+19.420 bytes`).
- ⬜ **Validar no aparelho (Fase 10 — Compartilhamento):**
  - Leitura real do `QrCodeView` pela câmera nativa / Google Lens abrindo o deep link em aparelho.
  - Despacho real pelo SO dos links `flowgym://share/{code}` com o
    app fechado e em segundo plano (`singleTop`), além de fluxo completo de compartilhamento/importação/
    revogação em HTTPS contra o backend real.
  - Conferência visual, fonte ampliada (`UiScale`), TalkBack e contraste a 360 dp em
    `SharePublishSheet`, `ShareImportFragment` e `MySharesFragment`.
- ⬜ **Pendência futura (Android App Links HTTPS — ADR-0049):**
  - Quando houver domínio próprio: configurar `SHARING_PUBLIC_BASE_URL` no backend e
    `APP_LINKS_ANDROID_SHA256_FINGERPRINTS` servindo `/.well-known/assetlinks.json`, e adicionar o
    `<intent-filter android:autoVerify="true">` correspondente em `AndroidManifest.xml`.

### Fase 11 — Bioimpedância ✅ (código/JVM)
- ✅ **Métricas opcionais de bioimpedância sobre o modelo v5** (30/11/2026): sem nova migração
  (banco permanece na **v8**; reutiliza `body_metric_definition` + `body_measurement` +
  `body_metric_value` semeando todas as definições via `BodyMetricDefinitionEntity.allBundled()`).
  - 6 métricas no `:domain` (`BioimpedanceMetric` + `BioimpedanceRules`): `% gordura`,
    `massa muscular`, `massa magra`, `massa gorda`, `% água` e `gordura visceral`, com intervalos
    biológicos plausíveis e aceitação livre de campos vazios.
  - Seção retrátil `"Bioimpedância (opcional)"` em `BodyWeightEntrySheet` (abre fechada em novo
    registro e expande automaticamente ao editar medições com bioimpedância), conversão `kg ↔ lb`
    nas métricas de massa (`WeightUnit`), persistência/limpeza atômica em
    `BodyMeasurementRepository` e resumo no cartão principal e nas linhas de `BodyWeightFragment`.
  - Mutação (**4/4 mortas** via `mut.py`): teto `maxValue` em `BioimpedanceRules`, inserção de
    `extraValues` e limpeza de valores antigos ao editar em `BodyMeasurementRepository`, e exibição
    de `latestBioimpedance` em `BodyWeightFragment` (além da chave geral/parsing das configurações
    §16 em `RoutineReminderScheduler` e `SettingsRepository`, completando **10/10** na Entrega 3).
  - Acessibilidade: `BodyWeightEntrySheet` atualiza `ViewCompat.setStateDescription`
    (`"Recolhido"` / `"Expandido"`) no botão `"Bioimpedância (opcional)"`.
- **Revisão adversarial pós-Entrega 3 (01/12/2026, ADR-0028):**
  - **4 achados corrigidos:** (`F-REV-1`) `R.id.progressFragment` adicionado a `MainActivity.TOP_LEVEL`
    mantendo a barra inferior visível e a troca direta entre as 5 abas; (`F-REV-2`)
    `RoutineReminderWorker.doWork` checa a chave global `routine_reminders_enabled`; (`F-REV-3`)
    foco pós-série dispara apenas via evento `confirmedSet` após gravação e suporta etapas de
    drop-set; (`F-REV-4`) `stateDescription` em `"Bioimpedância (opcional)"` e alinhamento de
    `TestContainers` para `UiPreferences.FILE_NAME` provando `fontScale` ampliado em
    `MainActivity.attachBaseContext`.
  - **3 suspeitas refutadas (registradas sem código extra):** retenção pelo R8 de
    `RoutineReminderWorker` e dos `*Row` verificada em `mapping.txt` via regras dos consumidores;
    invalidação do `LiveData` de `BodyMeasurementDao.observeBodyWeights()` ao alterar
    `body_metric_value` garantida pelo `JOIN body_metric_value`; e disparo do `AchievementDao.observeTrigger()`
    ao registrar ajuste de rotina garantido porque `RoutineRepository.insertAdjustmentAndTouch`
    atualiza `routine.updated_at`.
  - **Mutação (**6/6 mortas** via `mut.py`):** remoção de `progressFragment` de `TOP_LEVEL`,
    anulação do multiplicador `scale.factor()` em `MainActivity.attachBaseContext`, remoção de
    `remindersEnabled` em `RoutineReminderWorker`, omissão de `confirmedSet` em
    `ActiveSessionViewModel`, remoção da guarda `postSetAdvanceFocus()` em `ActiveSessionFragment`,
    e omissão de `ViewCompat.setStateDescription` em `BodyWeightEntrySheet`.
- ⬜ **Validar no aparelho (Bioimpedância):** formulário retrátil em `BodyWeightEntrySheet` com
  teclado real, rolagem até os últimos campos, faixa horizontal de chips de gráfico por métrica,
  leitura de ponto selecionado/aviso de registros omitidos e resumo em `BodyWeightFragment` a 360 dp
  com fonte ampliada e TalkBack.

## Pendências conhecidas (precisam de aparelho/emulador para validar)

- **Ordem do histórico depende do relógio do aparelho, e fica assim de propósito.** `started_at` é
  gravado sem trava de monotonicidade (`finish()` trava `ended_at`, o início não). Se alguém **acertar
  o relógio para trás manualmente** por mais tempo do que o intervalo entre dois treinos iguais, a
  lista inverte e a comparação pode pegar uma sessão posterior. Levantado e **verificado** na revisão
  de 28/09/2026; a decisão é **não corrigir agora**, porque as duas correções óbvias não funcionam:
  `ended_at` vem do mesmo relógio destravado, e o desempate por `id` também — o UUID v7 é construído
  a partir de `System.currentTimeMillis()`. A correção real seria travar `started_at` na criação, o
  que exige uma consulta extra dentro da transação de início e **gravar um instante que o aparelho
  nunca viu**, contra a política de nunca reescrever instantes (`SessionMapper.toClock`). Sync NTP
  comum não alcança isso: só uma sessão ativa por vez, então dois treinos do mesmo template estão a
  dias de distância.
- **Datas e números seguem o idioma do aparelho, mas os textos são pt-BR fixos.** Num aparelho em
  inglês o histórico mostra "Histórico"/"Hoje" ao lado de "Sep 28, 2026". A parte dos **números** já
  era assim antes da Fase 4 (`ExercisePlanSheet` e `Durations` já usavam `Locale.getDefault()`); as
  **datas** são novas porque esta é a primeira tela que mostra uma. O bilhete certo é "publicar um
  segundo idioma (`values-en`) ou fixar pt-BR explicitamente", não desinternacionalizar os
  formatadores.
- **Supersérie no aparelho.** O descanso por rodada, o rótulo A1/A2 com fonte grande, e a folha de
  agrupar com muitos exercícios na lista — nada disso roda em Robolectric de forma que prove a tela.
- **Etapas de drop-set no aparelho:** os dois campos da etapa com teclado real, e a linha da série
  com quatro botões no cabeçalho a 360 dp com fonte ampliada.
- **Calendário no aparelho:** a grade de 42 quadrados a 360 dp com fonte ampliada, e o **foco do
  TalkBack** ao tocar num dia — o reuso dos quadrados existe para preservá-lo, mas o Robolectric
  não roda TalkBack, então isso é raciocínio, não prova.
- **Comparação por exercício no aparelho:** a tabela com um treino longo, a rolagem com todas as
  séries abertas, e as quatro colunas da linha de série a 360 dp com fonte ampliada.
- **Observação da sessão no aparelho:** o campo de texto com teclado real, e se o que foi digitado
  sobrevive a sair pelo botão início (o `onPause` grava, mas só um aparelho mostra o caminho
  inteiro com o teclado aberto).
- **Progresso no aparelho:** a lista de grupos musculares com fonte ampliada a 360 dp, e quanto
  demora um mês com muitas sessões (é uma consulta por sessão); e, da v5/v6, peso corporal
  (`BodyWeightFragment`/`BodyWeightEntrySheet`), histórico de PRs (`ExerciseProgressFragment`) e
  cartão/selo `"PR"` (`SessionDetailFragment` e resumo ao finalizar) a 360 dp com fonte ampliada,
  TalkBack e migração real até a v6 via `MigrationOnDeviceTest`.
- **Exercícios personalizados (LIB-06) e catálogo v3 (81 exercícios) no aparelho:** formulário
  completo com teclado real (incluindo linhas múltiplas em "Como executar"), fonte ampliada a
  360 dp, diálogos de músculos/equipamentos com TalkBack, quebra do selo "Personalizado" na lista
  com nomes longos, além de rolagem, busca e filtros combinados da biblioteca com os 81 exercícios
  do catálogo v3.
- **O APK encolhido pelo R8 nunca foi aberto.** O portão prova que o `assembleRelease` **compila**;
  não prova que o app sobe depois de o R8 renomear e remover código. Uma regra `keep` faltando só
  aparece em tempo de execução, e o caminho mais provável é Room com reflexão. Agora que o CI
  publica o APK release assinado (ADR-0039), esse é o primeiro teste a fazer com ele: instalar,
  abrir, criar um treino, registrar uma série e finalizar.
- **A publicação do APK pelo CI depende de secrets que só o dono do repositório pode criar.** Até
  que `FLOWGYM_KEYSTORE_BASE64` e as três senhas existam, o passo anuncia no log que não há chave e
  o release continua saindo sem assinatura. Os comandos estão em `docs/DEVICE_SETUP.md` §8.

Levantadas pela revisão de 22/09/2026 e **não corrigidas às cegas**, porque dependem de ver a tela:

- **Snackbar do editor** pode aparecer mais alto que o necessário: o contêiner de conteúdo já recebe o
  inset da barra de navegação e o Snackbar pode somar o seu. Ajustar depois de medir em um aparelho.
- **Biblioteca em paisagem / telas baixas:** busca + chips + filtros ocupam um bloco fixo no topo e
  sobra pouco espaço para a lista. Provável solução: recolher o cabeçalho ao rolar (AppBarLayout).
- Validar em aparelho o teclado, o arrastar e soltar e o contraste real dos dois temas.
- **Fase 3, pendências manuais de aparelho:** cronômetro e contagem regressiva da notificação, som e
  vibração de fim de descanso com a tela apagada, `POST_NOTIFICATIONS` negado, force stop e reboot no
  meio do treino, e rolagem/foco com o teclado real numa sessão de 20 × 5 séries. (Promoção do
  foreground service com tipo `health` na API 37 e notificação contínua verificadas no Galaxy S24+
  via `ActiveWorkoutDeviceTest`.)

## Pendências de qualidade (não precisam de aparelho)

- **O lint fica vermelho com o tempo, sem ninguém commitar nada.** `GradleDependency` e
  `NewerVersionAvailable` perguntam a uma lista remota se existe versão mais nova, então aparecem
  sozinhos semanas depois de um portão verde. O CI trata **só** o `AndroidGradlePluginVersion`
  como aviso; os outros dois barram. Isso é de propósito e **não** vai virar aviso: subir um
  `lifecycle` de 2.11.0 para 2.11.1 é uma linha, e silenciar a regra deixaria o projeto envelhecer
  em silêncio. O preço é uma manutenção pequena e recorrente — quando o CI reclamar, suba a versão
  e rode o portão.

- ✅ **Plurais em pt com a categoria `many`, e `tools:locale` declarado** (27/11/2026). Os dois
  andavam juntos: declarar o locale faz o lint exigir `many` em **todos** os `<plurals>`, e não
  declarar fazia o lint corrigir a ortografia do arquivo como se fosse inglês ("eles" → "eels"),
  o que vinha sendo contornado reescrevendo a frase. Agora os 29 plurais têm `many` e o arquivo
  declara `pt-rBR`.
  - A exigência é **gramática, não burocracia**: em português, múltiplo exato de um milhão pede
    "de" — "1.000.000 **de** séries". Onde o numeral não quantifica um substantivo logo depois
    ("Dessas, %d foram de aquecimento"), a forma `many` é igual à de `other` de propósito, e o
    comentário no topo do arquivo pede para não "consertarem" isso.
  - **Declarar o locale acendeu uma regra nova e ela achou defeito de verdade** (`ImpliedQuantity`,
    2 achados): em pt a categoria `one` do CLDR cobre **0 e 1**, e duas strings na forma `one` não
    traziam o número. Uma delas cravava o algarismo no texto — "1 etapa de drop-set também será
    resolvida." — então, recebendo zero, o app **afirmaria "1"**. Os chamadores filtram o zero
    hoje, mas a string não pode depender disso. As duas agora carregam `%d`; "Ver a série" virou
    "Ver 1 série".
  - Mutação: a forma `one` voltando a cravar o "1", o rótulo perdendo o número, e a forma `many`
    perdendo o "de" — **todas matam** teste (`PortuguesePluralsTest`).

## Próxima etapa recomendada
**Todas as fases offline e de backend/sync/compartilhamento (Fases 0–11) estão concluídas no
código/JVM/Testcontainers (02/12/2026).** O que segue em aberto depende de aparelho físico (mantido
pendente sem marcar ✅) ou de decisão do dono sobre futuras evoluções:

1. **Validar no Galaxy S24+ conforme [`DEVICE_TESTING.md`](DEVICE_TESTING.md) (pendente de aparelho):**
   - Executar `./gradlew :app:connectedDebugAndroidTest` (**10 testes**: 8 em `MigrationOnDeviceTest`
     cobrindo todos os degraus `v1..v8 → v9` com preservação de dados reais, `ActiveWorkoutDeviceTest`
     e `DeviceSmokeTest` — compilado via `:app:assembleDebugAndroidTest`). *Nota:* as migrações
     **v5 a v9** ainda não rodaram contra um banco real em aparelho (o último uso em aparelho foi na
     v4 em 29/11/2026); na JVM, `MigrationTest` cobre os degraus `v1..v8 → v9` com preservação de dados.
   - Fazer backup WAL (3 arquivos) antes de migrar dados reais e testar também o primeiro boot do
     **APK release (R8)**.
   - Percorrer o roteiro manual §4.1–§4.9 (5 abas com barra visível na Progresso, `UiScale`, mapas
     anatômicos claro/escuro, `PIR`/`PIV`, foco pós-série com teclado real, `1RM estimado`,
     bioimpedância com TalkBack `"Recolhido"`/`"Expandido"`, rotinas/WorkManager com chave geral,
     Conquistas, fluxos de conta/sync da Fase 9 e compartilhamento/QR/deep links da Fase 10).
2. **Qualidade / hardening (02/12/2026):** ✅ `DomainApiCompatibilityTest` garante compatibilidade API 28+ em `:domain` (**3/3 mutações mortas**; falso positivo anterior sobre `TechniqueCatalog` corrigido) e avisos de compilação depreciada removidos do backend (`SharingIntegrationTest`).
3. **Arte opcional dos 81 exercícios:** prompts prontos em [`EXERCISE_ART.md`](EXERCISE_ART.md).
4. ✅ **Exportação legível dos dados do usuário (JSON + CSV, ADR-0050, 09/12/2026):**
   - Pacote puro `:domain.export` (`UserDataExport`, `UserDataJsonExporter`, `WorkoutHistoryCsvExporter`,
     `ExportFilename`, API 28+ verificada por `DomainApiCompatibilityTest`), `ExportRepository`
     transacional mantendo Room **v9**, e seção **"Seus dados"** em `SettingsFragment` usando
     `ActivityResultContracts.CreateDocument` (sem permissões novas) com aviso explícito de que o
     arquivo não é criptografado.
   - **Mutação (5/5 mortas):** remoção da neutralização de fórmula CSV (`WorkoutHistoryCsvExporter`),
     omissão de filtro `deleted_at == null`, inclusão de sessões não concluídas (`ACTIVE`/`DISCARDED`),
     omissão de isolamento por `owner_user_id` (`ExportRepository`) e troca de MIME type no seletor
     (`SettingsFragment`). Testado em `UserDataJsonExporterTest`, `WorkoutHistoryCsvExporterTest`,
     `ExportRepositoryTest` e `DataExportFlowTest`.
   - ⬜ **Validar no aparelho (Exportação JSON/CSV):** abertura real do seletor SAF (`CreateDocument`)
     na API 37 e inspeção dos arquivos `.json` e `.csv` gerados no aparelho.
5. ✅ **Localização completa em inglês (`values-en`, 09/12/2026):**
   - Tradução completa de `res/values/strings.xml` em [`values-en/strings.xml`](../android-app/app/src/main/res/values-en/strings.xml)
     (`tools:locale="en"`), mantendo chaves `translatable="false"` exclusivas no recurso padrão,
     respeitando especificadores posicional/numérico (`%1$s`, `%d`) e sem qualquer aviso do lint
     (`PluralsCandidate`, `MissingTranslation`, `ExtraTranslation`, `StringFormatMatches`).
   - Paridade estrutural garantida em [`StringResourcesParityTest`](../android-app/app/src/test/java/io/github/thiagojosetj/gym/StringResourcesParityTest.java)
     e navegação ponta a ponta das 5 abas principais + Configurações em `en-rUS` coberta por
     [`EnglishLocaleSmokeTest`](../android-app/app/src/test/java/io/github/thiagojosetj/gym/ui/EnglishLocaleSmokeTest.java).
   - **Mutação (2/2 mortas):** remoção de chave traduzível em `values-en/strings.xml` e troca de
     especificador `%d` → `%s` matam `StringResourcesParityTest`.
   - ⬜ **Validar no aparelho (Localização em inglês — 360 dp):** conferir truncamento, quebra de linha
     e leitura real de strings em inglês no aparelho com largura estreita (Robolectric mede 1 px/caractere).
6. ✅ **Restauração offline-first de backup JSON (ADR-0051, 09/12/2026):**
   - Parser estrito RFC 8259 no `:domain` ([`UserDataJsonParser`](../android-app/domain/src/main/java/io/github/thiagojosetj/gym/domain/export/UserDataJsonParser.java),
     [`BackupParseException`](../android-app/domain/src/main/java/io/github/thiagojosetj/gym/domain/export/BackupParseException.java),
     [`BackupImportReport`](../android-app/domain/src/main/java/io/github/thiagojosetj/gym/domain/export/BackupImportReport.java), API 28+ verificada por `DomainApiCompatibilityTest`),
     `inspectJsonBackup` + `importBackupSync` transacional e não-destrutivo em `ExportRepository` (Room **v9**),
     e botão **"Importar backup (JSON)"** (`OpenDocument`) com prévia e confirmação em `SettingsFragment`.
   - **Mutação (5/5 mortas):** desativação da validação `schemaVersion` (`UserDataJsonParser`), quebra de
     vínculo `parent_set_id` de drop-sets, remoção de guarda `sessionExists` para duplicatas, remoção da
     não-sobrescrita de rotina ativa (`ExportRepository`) e bypass do diálogo de prévia (`SettingsFragment`).
     Coberto por `UserDataJsonParserTest`, `BackupImportRepositoryTest` e `DataExportFlowTest`.
   - ⬜ **Validar no aparelho (Restauração JSON via SAF):** seleção real do `.json` pelo seletor
     nativo do sistema (`OpenDocument`), leitura da prévia e restauração no SQLite real da API 37.
7. ✅ **Exportação CSV de medidas corporais e bioimpedância (`BodyMeasurementCsvExporter`, 09/12/2026):**
   - Extração de formatação compartilhada RFC 4180 em `CsvCells` + [`BodyMeasurementCsvExporter`](../android-app/domain/src/main/java/io/github/thiagojosetj/gym/domain/export/BodyMeasurementCsvExporter.java)
     e `ExportFilename.csvBodyMeasurements` no `:domain` (API 28+ verificada por `DomainApiCompatibilityTest`).
     Métricas ausentes ficam sempre em branco (`""`, nunca `0`), mantendo gramas exatos + unidade configurada
     (`kg`/`lb`) e neutralização de fórmulas.
   - Conectado em `ExportRepository`, `SettingsViewModel` e botão **"Exportar medidas corporais (CSV)"** em
     `SettingsFragment` (`CreateDocument("text/csv")`), com strings e plurais em `pt-BR` e `en`.
   - **Mutação (3/3 mortas):** emitir `0` em métrica ausente, remover neutralização de fórmulas CSV e
     ignorar `WeightUnit.POUND` matam `BodyMeasurementCsvExporterTest`.
   - ⬜ **Validar no aparelho (Exportação CSV de medidas corporais):** salvar via `CreateDocument`
     na API 37 e validar leitura de bioimpedância em planilha.
8. ✅ **Endurecimento de payloads de sync no backend (`SyncProperties.maxPayloadBytes`, 09/12/2026):**
   - `SyncProperties` exige `maxPayloadBytes >= 1024` (padrão `262144` bytes via `SYNC_MAX_PAYLOAD_BYTES` em
     `application.yml` e `compose.yaml`); `SyncService.applyPushItem` rejeita payloads que não sejam
     objetos JSON (`400 INVALID_SYNC_PAYLOAD`) e payloads acima do limite em bytes UTF-8 (`413 PAYLOAD_TOO_LARGE`
     via `HttpStatus.CONTENT_TOO_LARGE`, sem avisos de depreciação).
   - **Mutação (2/2 mortas):** desativar validação `isObject()` e desativar checagem de tamanho UTF-8 matam
     `SyncPayloadHardeningIntegrationTest`.
9. ✅ **Gráficos de tendência de bioimpedância com omissão explícita (`domain.body` + `BodyWeightFragment`, 10/12/2026):**
   - Modelos puros no `:domain` ([`BodyChartMetric`](../android-app/domain/src/main/java/io/github/thiagojosetj/gym/domain/body/BodyChartMetric.java)
     com escala em décimos `×10` para `%`/nível visceral e gramas inteiras para massas, [`BodyMetricSeries`](../android-app/domain/src/main/java/io/github/thiagojosetj/gym/domain/body/BodyMetricSeries.java)
     e helpers em `BodyWeightHistory`, API 28+ verificada por `DomainApiCompatibilityTest`), mantendo Room **v9**.
   - Seletor horizontal de métricas em `BodyWeightFragment` / `BodyWeightViewModel` (exibido apenas
     quando há bioimpedância registrada, uma métrica por gráfico, retorno automático para peso corporal
     caso a última medição da métrica seja removida, conversão `kg`/`lb`, aviso explícito de registros
     do período sem a métrica e textos honestos para 0 ou 1 ponto).
   - **Mutação (6/6 mortas):** retornar `0L` para métrica ausente e omitir `× TENTHS_SCALE` em `BodyChartMetric`,
     listar todas as métricas sempre em `BodyWeightHistory`, remover fallback em `BodyWeightViewModel`,
     ocultar `chartOmittedNote` e ler `state.shown()` em `readOut` em `BodyWeightFragment` — todas matam
     `BodyMetricSeriesTest` / `BioimpedanceChartFlowTest`.
   - ⬜ **Validar no aparelho (Gráficos de bioimpedância):** rolagem horizontal dos chips de métrica,
     contraste/leitura do eixo com décimos e aviso de registros omitidos a 360 dp com fonte ampliada e TalkBack.
10. ✅ **Endurecimento de snapshots e cota de compartilhamento no backend (`SharingProperties`, 10/12/2026):**
    - `SharingProperties` agora exige `maxSnapshotBytes >= 1024` (padrão `262144` via `SHARING_MAX_SNAPSHOT_BYTES`)
      e `maxActiveSharesPerUser >= 1` (padrão `100` via `SHARING_MAX_ACTIVE_SHARES_PER_USER`, expostos em
      `application.yml`, `compose.yaml` e `.env.example`), mantendo Flyway em **V3**.
    - `SharingService.createShare` rejeita snapshots serializados acima do limite em bytes UTF-8
      (`413 SHARE_PAYLOAD_TOO_LARGE` via `HttpStatus.CONTENT_TOO_LARGE`) e aplica cota por usuário contando
      apenas links ativos via `ShareLinkRepository.countActiveByOwnerUserId` (`revokedAt IS NULL` e
      `expiresAt > now`, retornando `429 ACTIVE_SHARE_LIMIT_REACHED`).
    - **Mutação (5/5 mortas):** desabilitar limite de bytes, usar `.length()` de chars em vez de bytes UTF-8,
      desabilitar cota por usuário, contar links revogados e usar `>= :now` na borda de expiração matam
      `SharingHardeningIntegrationTest`.
11. ✅ **Expurgo seguro de tokens expirados/usados e agendador de manutenção no backend (`AuthTokenPurgeService` + `MaintenanceScheduler`, 11/12/2026):**
    - `AuthProperties.expiredTokenRetention` (`AUTH_EXPIRED_TOKEN_RETENTION_DAYS=7`) e
      `AuthTokenPurgeService.purgeExpiredTokens()` removem `refresh_token`, `email_verification_token` e
      `password_reset_token` expirados/consumidos além da janela de retenção sem Flyway novo (**V3**),
      preservando sempre linhas de `refresh_token` cuja família ainda possui irmão ativo
      (`NOT EXISTS (...)`) para nunca enfraquecer a detecção de reuso.
    - `MaintenanceProperties`, `MaintenanceSchedulingConfig` (`@EnableScheduling` condicional) e
      `MaintenanceScheduler` (`MAINTENANCE_SCHEDULING_ENABLED=true`, `MAINTENANCE_PURGE_CRON=0 0 3 * * *`
      em UTC) executam diariamente `TombstonePurgeService.purgeExpiredTombstones()` + `AuthTokenPurgeService.purgeExpiredTokens()`.
    - **Mutação (5/5 mortas):** desativar a guarda de irmão ativo na família (`NOT EXISTS`), inverter
      `rt.expires_at < ?` para `>`, pular expurgo de `email_verification_token` ou `password_reset_token`
      e zerar a janela de retenção (`cutoff = now`) matam `AuthTokenPurgeIntegrationTest`.
12. ✅ **Acessibilidade `48dp` em `item_plan_set.xml` + guardrails automatizados de layout e API 28+ no `:app` (11/12/2026):**
    - Corrigidos `@id/button_technique_info` e `@id/button_remove_set` em `item_plan_set.xml` de `40dp`
      para `@dimen/touch_target_min` (`48dp`, `PRODUCT_SPEC` §17), mantendo Room em **v9** e sem novas dependências.
    - Criado [`LayoutAccessibilityTest`](../android-app/app/src/test/java/io/github/thiagojosetj/gym/LayoutAccessibilityTest.java)
      barrando `textSize` fixo em `dp`/`px`, alvos de toque `< 48dp` e controles de imagem sem
      `contentDescription` (ou `tools:ignore="ContentDescription"` para ligação em tempo de execução) em
      todos os XMLs de layout.
    - Criado [`AppApiCompatibilityTest`](../android-app/app/src/test/java/io/github/thiagojosetj/gym/AppApiCompatibilityTest.java)
      estendendo ao `:app` a proteção automática contra chamadas Java 11+ / API 30–34 sem *core library
      desugaring* (`AGENTS.md` §8.1).
    - **Mutação (4/4 mortas):** encolher `button_technique_info` para `40dp` e pôr `textSize="14dp"` em
      `item_plan_set.xml` matam `LayoutAccessibilityTest`; inserir `List.of(...)` e `text.isBlank()` em
      `NumberInput.java` matam `AppApiCompatibilityTest`.
13. ✅ **Endurecimento do transporte HTTP Android (`UrlConnectionHttpTransport`, 11/12/2026):**
    - Teto padrão de `8 MiB` (`DEFAULT_MAX_RESPONSE_BYTES`, mínimo `1024`) verificado em `Content-Length`
      e por contagem real de bytes em `readUtf8Bounded` contra respostas truncadas/ilimitadas sem OOM;
      HTTP em texto claro em debug restrito estritamente a hosts loopback (`127.0.0.1`, `localhost`,
      `10.0.2.2`, `::1`, `[::1]`) via `isLoopbackHost`, e não-seguimento de redirecionamentos `302`
      verificado para evitar vazamento de `Authorization` (`FlowGymApiClientTest`).
    - **Mutação (5/5 mortas):** desabilitar `isLoopbackHost`, fazer `isLoopbackHost` retornar `true`,
      desativar teto em `readUtf8Bounded`, ligar `setInstanceFollowRedirects(true)` e remover guarda
      `maxResponseBytes < 1024` matam `FlowGymApiClientTest`.
14. ✅ **Endurecimento do loop de pull e integridade de snapshot no `SyncEngine` Android (11/12/2026):**
    - `SyncEngine.syncNow()` passa a rejeitar ciclos repetidos de `resyncRequired=true` (retornando
      `RETRY_TRANSIENT` em vez de sobrescrever o cursor com `0` ou retornar `SUCCESS` vazio),
      recusar snapshots parciais (`fullSnapshot && hasMore`) antes de `reconcileSnapshotDeletions`,
      barrar regressão/estagnação do cursor (`nextCursor < cursor` ou `hasMore && nextCursor <= cursor`),
      e limitar o *pull* por ciclo (`DEFAULT_MAX_PULL_PAGES = 200`) preservando o cursor já persistido
      para retomada segura pelo `WorkManager`, mantendo Room em **v9** e sem novas dependências.
    - **Mutação (5/5 mortas):** permitir *resync* repetido, aceitar snapshot parcial com `hasMore=true`,
      ignorar regressão de cursor sem `hasMore`, permitir cursor estagnado e remover o teto de
      páginas matam `SyncEngineTest`.
15. ✅ **Endurecimento da restauração offline-first e feedback honesto de omissões (11/12/2026):**
    - Adicionadas consultas somente-leitura com escopo de usuário em `SyncDao`
      (`exerciseVisibleToUser`, `templateOwnedBy`, `routineOwnedBy`, `sessionOwnedBy`), mantendo
      Room em **v9** e Flyway em **V3**.
    - `ExportRepository.importBackupSync` passa a deduplicar `dayIndex` em `routine_slot` e `metricId`
      em `body_metric_value` antes de inserir (evitando falhas `SQLiteConstraintException` nos índices
      únicos e contabilizando em `skippedUnresolved`), e valida proprietário antes de vincular ou
      inserir ajustes, treinos, sessões, recordes e conquistas entre contas locais.
    - `SettingsFragment.formatImportFeedback` (`pt-BR` com formas CLDR `one`/`many`/`other` e `en`)
      passa a exibir explicitamente os itens ignorados por referência incompatível
      (`skippedUnresolved`, `AGENTS.md` §6).
    - **Mutação (5/5 mortas):** permitir `dayIndex` duplicado em `routine_slot`, permitir `metricId`
      duplicado em `body_metric_value`, aceitar ajuste em rotina de outro usuário, aceitar recorde
      apontando para sessão de outro usuário e ocultar `skippedUnresolved` em `SettingsFragment`
      matam `BackupImportRepositoryTest` e `SettingsImportFeedbackTest`.
16. ✅ **Mapeamento `4xx` no backend, cabeçalho global `Referrer-Policy` e validação de faixa em compartilhamentos (11/12/2026):**
    - `ApiExceptionHandler` passa a mapear explicitamente `MethodArgumentTypeMismatchException`
      (`400 INVALID_PARAMETER`), `MissingServletRequestParameterException` (`400 MISSING_PARAMETER`),
      `HttpRequestMethodNotSupportedException` (`405 METHOD_NOT_ALLOWED`),
      `HttpMediaTypeNotSupportedException` (`415 UNSUPPORTED_MEDIA_TYPE`),
      `HttpMediaTypeNotAcceptableException` (`406 NOT_ACCEPTABLE`) e
      `NoResourceFoundException` (`404 NOT_FOUND`) em vez de cair no handler genérico `500`.
    - `SecurityConfig` passa a emitir `Referrer-Policy: no-referrer` globalmente em todas as
      respostas da API, mantendo Flyway em **V3** e sem alterar contrato OpenAPI.
    - `SharingService.sanitizeTemplate` rejeita faixas invertidas (`targetRepsMin > targetRepsMax`)
      com `400 INVALID_SHARE_PAYLOAD`.
    - **Mutação (5/5 mortas):** derrubar o mapeamento `400` de tipo de parâmetro, `405` e `415`
      para `500`, trocar `ReferrerPolicy.NO_REFERRER` por `UNSAFE_URL` e desativar a checagem de
      faixa invertida de repetições matam `WebHardeningIntegrationTest`.
17. ✅ **Clareza de erros `413`/`429` e higiene de sessão expirada no compartilhamento Android (11/12/2026):**
    - `ShareRepository.refreshSession` passa a limpar `SecureTokenStore` em `401`/`403` antes de
      disparar `AUTH_REQUIRED` (evitando manter *refresh token* revogado no aparelho, alinhado ao
      `SyncEngine`), mantendo Room em **v9** e sem novas dependências.
    - `ShareFailure` ganha `PAYLOAD_TOO_LARGE`, `ACTIVE_LIMIT_REACHED` e `RATE_LIMITED` mapeados a
      partir de `413 SHARE_PAYLOAD_TOO_LARGE` e `429` (`ACTIVE_SHARE_LIMIT_REACHED` vs. *rate limit*),
      conectados a mensagens dedicadas em `pt-BR`/`en` em `SharePublishSheet` e `ShareImportFragment`.
    - **Mutação (5/5 mortas):** pular `tokenStore.clear()` em `401`/`403`, desativar o mapeamento
      `413`, confundir `429 ACTIVE_SHARE_LIMIT_REACHED` com *rate limit*, omitir a mensagem de cota
      em `SharePublishSheet` e omitir `RATE_LIMITED` em `ShareImportFragment` matam
      `ShareRepositoryTest` e `ShareErrorMappingTest`.
18. ✅ **Endurecimento da hidratação de sync no `SyncAggregateCodec` (11/12/2026):**
    - `SyncAggregateCodec.applyCustomExerciseFromServer` passa a proteger exercícios customizados
      de outros usuários locais além dos do catálogo (`!ownerUserId.equals(existing.ownerUserId)`),
      mantendo Room em **v9** e Flyway em **V3**.
    - `applyBodyMeasurementFromServer` garante definições empacotadas em aparelho limpo via
      `SyncDao.insertBodyMetricDefinitionIfAbsent`, ignora métricas desconhecidas e deduplica
      `metricId` por medição; `applyRoutineFromServer` deduplica `dayIndex` em `routine_slot`
      antes dos índices `UNIQUE`.
    - `applyRoutineAdjustmentFromServer`, `applyPersonalRecordFromServer` e
      `applyUserAchievementFromServer` usam checagens por proprietário em `SyncDao` contra vínculos
      cruzados entre contas locais.
    - **Mutação (5/5 mortas):** permitir sobrescrever exercício de outro usuário, pular o seed de
      definições empacotadas, desativar deduplicação/validação de métricas, permitir `dayIndex`
      duplicado em rotinas e checar sessão sem escopo de dono em recordes matam
      `SyncAggregateCodecTest`.
19. ✅ **Endurecimento de mesclagem de contas e *logout* (`AccountRepository` + `SyncDao`, 11/12/2026):**
    - `SyncDao.reassignAllData` passa a verificar `hasActiveRoutine(toUserId)` e
      `hasActiveGoal(toUserId)` antes de reatribuir registros da conta local (`reassignRoutinesInactive`
      e `reassignGoalsInactive`), evitando duplicidade de rotina/meta ativa ao entrar na nuvem
      mantendo Room em **v9** e Flyway em **V3**.
    - `AccountRepository` passa a persistir `SecureTokenStore` apenas depois do commit da
      transação `activateAccountInDb` em `register`/`login`/`loginWithGoogle` (evitando token órfão) e
      a gravar `KEY_LOCAL_USER_ID` somente quando `previousUserId` é realmente perfil local
      (`prev != null && prev.isLocal`) para preservar o perfil offline em trocas entre contas
      remotas.
    - Criado [`AccountRepositoryTest`](../android-app/app/src/test/java/io/github/thiagojosetj/gym/data/repository/AccountRepositoryTest.java)
      (**4** testes cobrindo mesclagem, separação de perfis, troca entre contas remotas, *logout*
      com e sem cópia local e isolamento de conflitos).
    - **Mutação (5/5 mortas):** ignorar `hasActiveRoutine(toUserId)` ou `hasActiveGoal(toUserId)` na
      mesclagem, sobrescrever `KEY_LOCAL_USER_ID` com perfil remoto, pular `tokenStore.clear()` e
      pular `wipeUserData(...)` no *logout* sem cópia matam `AccountRepositoryTest`.
20. ✅ **Validação semântica no parser de backup JSON (`UserDataJsonParser` `:domain`, 11/12/2026):**
    - `UserDataJsonParser` (`:domain`, compatível com API 28+ verificado por
      `DomainApiCompatibilityTest`) passa a validar datas ISO (`LocalDate.parse` em
      `exportedOnLocalDate`, `localDate`, `routineDate`, `anchorDate`, `effectiveDate`, `startsOn`
      e `endsOn` não anterior a `startsOn`), fuso `ZoneId.of`, horário `HH:mm` (`LocalTime.parse`),
      avaliação `1..5`, duração de pausa não negativa, faixas `min <= max` de repetições, `dayIndex >= 0`
      e `implementCount`/`target >= 1`, rejeitando corrupções com `Reason.INVALID_VALUE` antes de
      gravar no Room (**v9**).
    - **Mutação (5/5 mortas):** desativar `LocalDate.parse` em `reqIsoDate`, `ZoneId.of` em
      `reqZoneId`, limites `1..5` em `optRating`, `LocalTime.parse` em `optHourMinute` e checagem
      `endsOn < startsOn` em `readGoal` matam `UserDataJsonParserTest`.
21. ✅ **Negociação bilíngue `Accept-Language` (`pt-BR` / `en`) nas páginas HTML públicas de compartilhamento e 429 (11/12/2026):**
    - Criado `PublicLocaleResolver` (`shared.web`) para avaliar `Accept-Language` ponderado via
      `Locale.LanguageRange.parse`, ignorando faixas com peso `q <= 0`, respeitando a prioridade
      entre `en*` e `pt*`, e retornando com segurança para `pt-BR` quando ausente, em outro idioma
      ou malformado, mantendo Flyway em **V3**, Room em **v9** e sem alterar o contrato OpenAPI.
    - `PublicSharePageController` (`/s/{code}` e erros HTML `404`/`410` revogado/expirado) e
      `PublicEndpointRateLimitFilter` (fallback HTML `429` para `/s/*`) passam a responder em inglês
      (`<html lang="en">`) ou português (`<html lang="pt-BR">`), com cabeçalho `Vary: Accept-Language`
      e todos os cabeçalhos de segurança e escape XSS preservados (`HtmlUtils.htmlEscape`,
      `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`,
      `Cache-Control: no-store`).
    - **Mutação (5/5 mortas):** ignorar `q=0` em `PublicLocaleResolver`, remover a checagem de
      prioridade `pt`, omitir `Vary: Accept-Language` em `PublicSharePageController`, fixar
      `english=false` no `@ExceptionHandler` e fixar `english=false` na resposta HTML `429` do
      filtro matam `PublicLocaleResolverTest`, `PublicEndpointRateLimitFilterTest` e
      `PublicWebAndRateLimitIntegrationTest`.
22. ✅ **Endurecimento de parsing remoto e validação de séries compartilhadas (`SharedSetSnapshot`, `ShareJsonCodec`, `FlowGymApiClient`, 11/12/2026):**
    - `SharedSetSnapshot` (`:domain`, compatível com API 28+ verificado por
      `DomainApiCompatibilityTest`) passa a validar métricas não negativas (`position`, `targetRepsMin`,
      `targetRepsMax`, `targetWeightGrams`, `targetDurationSeconds`, `restSeconds`) e faixas
      `targetRepsMin <= targetRepsMax` antes de qualquer planejamento ou persistência no Room (**v9**).
    - `ShareJsonCodec.reqString` exige presença de texto real nos campos obrigatórios (`name`,
      `label`, enums), evitando a conversão silenciosa de `JSONObject.NULL`/números em `"null"`.
    - `FlowGymApiClient` converte JSON inválido, *timestamps* malformados, enums desconhecidos e
      invariantes de domínio em respostas `2xx` para `ApiException(502, "INVALID_SERVER_RESPONSE")`
      em vez de lançar exceções não tratadas ou reportar falsamente `IOException` / `ShareFailure.OFFLINE`.
    - **Mutação (5/5 mortas):** desabilitar `targetRepsMin > targetRepsMax` e
      `targetWeightGrams < 0L` em `SharedSetSnapshot`, relaxar `ShareJsonCodec.reqString` para
      `json.getString`, devolver `IOException` em `parseJsonOrThrow` e remover `IllegalArgumentException` /
      `DateTimeParseException` em `resolveShare` matam `SharedSetSnapshotTest`, `ShareJsonCodecTest`,
      `FlowGymApiClientTest` e `ShareRepositoryTest`.
23. ✅ **Endurecimento do motor de sync no backend (`SyncService` + `SyncPushRequest`, 11/12/2026):**
    - `SyncPushRequest` rejeita itens `null` dentro de `changes` (`@NotNull` nos elementos) com `400 VALIDATION_ERROR`
      sem alterar o contrato OpenAPI nem o esquema Flyway (**V3**).
    - `SyncService.applyPushItem` faz `.trim()` no status de sessões (`ACTIVE_SESSION_NOT_SYNCABLE`),
      rejeita exclusões (`deleted=true`) em eventos *append-only* com `400 APPEND_ONLY_DELETE_NOT_ALLOWED`,
      e `applyAppendOnlyEvent` garante imutabilidade devolvendo `CONFLICT` + `serverRecord` canônico quando
      o mesmo UUID chega com payload distinto (mantendo idempotência `ACCEPTED` em retentativas exatas).
    - `SyncService.pull` força `resyncRequired=true` quando `cursor > highWater` (`Math.max(minValidCursor, findMaxSeqByOwnerUserId)`),
      recuperando clientes com cursor corrompido ou à frente do servidor.
    - **Mutação (5/5 mortas):** remover `@NotNull` de elemento em `SyncPushRequest`, remover `.trim()`
      de `sessionStatus`, aceitar `deleted=true` em *append-only*, pular `jsonEquals` em
      `applyAppendOnlyEvent` e remover `cursor > highWater` em `pull` matam `SyncPayloadHardeningIntegrationTest`.
24. ✅ **Honestidade de cargas assistidas no compartilhamento (`:domain`) + filtro `sourceId` e elementos `null` no backend (11/12/2026):**
    - `SharedSetSnapshot` (`:domain`, API 28+) alinha os limites de `targetWeightGrams` a
      `[-Weight.MAX_ABS_GRAMS, +Weight.MAX_ABS_GRAMS]` (`±1.000.000 g`), aceitando cargas negativas
      de assistência corporal (`PRODUCT_SPEC` §6.4) e rejeitando valores fora de faixa, enquanto
      `ShareSanitizer.hasAnyPlannedWeight` verifica `!= 0L` para não omitir pesos negativos na prévia
      de importação.
    - `SharingService.listMyShares` passa a aplicar `sourceId` também quando `kind == null`
      (`GET /api/v1/shares?sourceId=...`), adiciona checagens `< 0` defensivas em `groupPosition` /
      `templateIndex`, e os DTOs `SharedTemplateDto`, `SharedTemplateExerciseDto` e `SharedRoutineDto`
      exigem `@NotNull` nos elementos das listas (rejeitando `null` com `400 VALIDATION_ERROR`, sem
      alterar Flyway **V3**, Room **v9** nem o contrato OpenAPI).
    - **Mutação (5/5 mortas):** rejeitar `< 0L` e remover `> Weight.MAX_ABS_GRAMS` em `SharedSetSnapshot`,
      voltar `!= 0L` para `> 0L` em `ShareSanitizer.hasAnyPlannedWeight`, ignorar `sourceId` quando
      `kind == null` em `SharingService.listMyShares`, e remover `@NotNull` em
      `SharedTemplateDto.exercises` matam `SharedSetSnapshotTest`, `ShareSanitizerTest` e
      `SharingHardeningIntegrationTest`.
25. ✅ **Resiliência de exportação CSV (`:domain.export`) e configurações estritas (`SettingsRepository`, 14/12/2026):**
    - `BodyMeasurementCsvExporter.gramsOrNull` e `CsvCells.appendTrimmedDecimal` (`:domain`, API 28+)
      ignoram `Double.NaN` e `±Infinity` com célula em branco em vez de gravar `0` (o que inventaria
      medição — `AGENTS.md` §6) ou `"NaN"`/`"Infinity"` literais.
    - `CsvCells.neutralizeFormula` neutraliza também células iniciadas em `\n` e fórmulas precedidas
      por espaços em branco (`"  =..."`, `"\n=..."`), protegendo planilhas no Excel/Sheets.
    - `SettingsRepository.toSettings` usa `parseStrictBoolean` também para `KEY_REST_SOUND` e
      `KEY_REST_VIBRATION` (fazendo linhas corrompidas voltarem ao padrão `true` em vez de desligar
      alertas silenciosamente), e `setDefaultRestSeconds` valida `0..TemplateRules.MAX_REST_SECONDS`
      antes de persistir no Room (**v9**).
    - **Mutação (5/5 mortas):** remover `!Double.isFinite` em `gramsOrNull` e `appendTrimmedDecimal`,
      remover a varredura de espaços antes da fórmula em `neutralizeFormula`, reverter `KEY_REST_SOUND`
      para `Boolean.parseBoolean`, e remover a faixa em `setDefaultRestSeconds` matam
      `BodyMeasurementCsvExporterTest`, `WorkoutHistoryCsvExporterTest` e `SettingsRepositoryTest`.
26. ✅ **Limpeza de descanso em *drop-set* (`ActiveSessionRepository`) e resiliência de `RoutineMapper`/`RoutineReminderWorker` (14/12/2026):**
    - `ActiveSessionRepository.removeSet` passa a verificar antes do `DELETE` em cascata se o
      descanso ativo (`restSetLogId`) pertence a um dos segmentos de *drop-set* da série removida
      (`dao.findSegmentIds`), limpando o cronômetro de descanso em vez de deixá-lo órfão no Room (**v9**).
    - `RoutineMapper` protege `toReminderConfig` contra `reminderTime == null` e limita
      `reminderLeadMinutes` a `[0, RoutineRules.MAX_REMINDER_LEAD_MINUTES]`, faz `toWeeklyGoal`
      retornar `null` em linhas corrompidas sem derrubar o painel da Home, e faz `toAdjustments`
      pular ajustes inválidos mantendo os válidos.
    - `RoutineReminderWorker.doWork` verifica `getApplicationContext() instanceof GymApplication` e
      protege a avaliação de lembretes contra linhas corrompidas sem prender o WorkManager em *crash loop*.
    - **Mutação (5/5 mortas):** remover a checagem de segmentos em `ActiveSessionRepository.removeSet`,
      remover a guarda `reminderTime != null` ou o limite superior `MAX_REMINDER_LEAD_MINUTES` em
      `toReminderConfig`, e remover os catches de invariante em `toWeeklyGoal` e `toAdjustments` matam
      `ActiveSessionRepositoryTest` e `RoutineMapperTest`.
27. ✅ **Resiliência de `SessionMapper`/`TemplateMapper` contra linhas corrompidas e paridade de carga no backend (14/12/2026):**
    - `SessionMapper.weight` e `TemplateMapper.weight` tratam `IllegalArgumentException` de
      `Weight.ofGrams` devolvendo `null` (em vez de travar o treino ativo, histórico, progresso,
      recordes, conquistas ou editor de modelos quando uma linha em disco excede `±Weight.MAX_ABS_GRAMS`),
      enquanto cargas negativas de assistência dentro da faixa (`±1.000.000 g`) seguem preservadas.
    - `TemplateMapper.repRange` e `SessionMapper.repRange` alinham o mapeamento seguro de
      `RepRange` (`1..RepRange.MAX_REPS` com `min <= max`, aceitando também `targetRepsMin == null`
      com `targetRepsMax != null`), e ambos os mappers limitam descansos e posições negativas com
      `Math.max(0, ...)` sem alterar Room (**v9**).
    - `SharingService.sanitizeTemplate` no backend passa a rejeitar `targetWeightGrams` fora de
      `[-1_000_000L, +1_000_000L]` com `400 INVALID_SHARE_PAYLOAD`, alinhando a validação do servidor
      ao limite `Weight.MAX_ABS_GRAMS` do app Android sem alterar o contrato `api/openapi.yaml` nem
      o esquema Flyway (**V3**).
    - **Mutação (5/5 mortas):** remover `try/catch` em `SessionMapper.weight` e
      `TemplateMapper.weight`, remover a guarda de faixa em `TemplateMapper.repRange`, ignorar
      `targetRepsMax` quando `targetRepsMin == null`, e afrouxar `targetWeightGrams > 1_000_000L`
      em `SharingService.sanitizeTemplate` matam `SessionAndTemplateMapperTest` e
      `SharingHardeningIntegrationTest`.
28. ✅ **Isolamento multiusuário em escritas SQL (`SessionDao` / `TemplateDao`) e resiliência de rotina em `AchievementRepository` (14/12/2026):**
    - `SessionDao.softDeleteSession`, `rateSession` e `noteSession` passam a filtrar também
      `owner_user_id = CURRENT_USER_ID_SQL`, e `softDeleteSession` passa a exigir
      `status = 'COMPLETED'` (impedindo `HistoryRepository.delete` de excluir um treino `ACTIVE` ou
      sessões de outra conta local no Room **v9**).
    - `TemplateDao.softDelete`, `setArchived` e `touch` passam a filtrar
      `owner_user_id = CURRENT_USER_ID_SQL` no SQL.
    - `AchievementRepository.computeLongestAdherenceStreak` trata `IllegalArgumentException` e
      `DateTimeParseException` em rotinas ativas corrompidas devolvendo `0`, evitando que uma
      rotina malformada impeça a finalização de um treino (`ActiveSessionRepository.finish`) ou a
      abertura da tela de Conquistas.
    - **Mutação (7/7 mortas):** remover `owner_user_id` de `softDeleteSession`, `rateSession`,
      `noteSession`, `TemplateDao.softDelete` e `TemplateDao.setArchived`, remover
      `status = 'COMPLETED'` de `softDeleteSession`, e remover o `try/catch` de
      `AchievementRepository.computeLongestAdherenceStreak` matam `HistoryRepositoryTest`,
      `TemplateRepositoryTest` e `AchievementRepositoryTest`.
29. ✅ **Resiliência contra rotinas corrompidas em `RoutineReminderScheduler`, `RoutineRepository` e `RoutineMapper` (14/12/2026):**
    - `RoutineMapper.toRoutine` valida `entity == null || entity.anchorDate == null` com
      `IllegalArgumentException` (evitando `NullPointerException` não capturada antes de `LocalDate.parse`).
    - `RoutineReminderScheduler.refreshSync` isola `IllegalArgumentException | DateTimeParseException`
      cancelando lembretes obsoletos (`gateway.cancel()`) sem abortar transações de
      `ActiveSessionRepository.finish`, `HistoryRepository.delete` ou `RoutineRepository.deleteRoutine` (Room **v9**).
    - `RoutineRepository.readHomeDashboardSync` degrada com segurança apenas o bloco da rotina ativa
      corrompida preservando `consistency`, `activeGoal`, `goalProgress` e `templateNames` na Home,
      enquanto `mapRoutinesSync` pula linhas corrompidas sem ocultar rotinas válidas da lista.
    - **Mutação (5/5 mortas):** remover a guarda `anchorDate == null` em `RoutineMapper.toRoutine`,
      remover o `try/catch` ou `gateway.cancel()` em `RoutineReminderScheduler.refreshSync`, e
      remover os catches em `RoutineRepository.readHomeDashboardSync` e `mapRoutinesSync` matam
      `RoutineMapperTest`, `RoutineReminderSchedulerTest` e `RoutineRepositoryTest`.
30. ✅ **Resiliência em `BodyMeasurementRepository` e endurecimento OIDC no `NimbusGoogleIdTokenVerifier` (14/12/2026):**
    - `BodyMeasurementRepository.toHistory` ignora linhas corrompidas (`localDate == null`/inválido,
      `!Double.isFinite`, `<= 0` ou `> Weight.MAX_ABS_GRAMS`) preservando as medições válidas em
      `observeBodyWeightHistory()` sem alterar Room (**v9**), e `updateBodyWeight` interrompe
      imediatamente em `updatedHeader == 0` antes de tocar `body_metric_value`.
    - `NimbusGoogleIdTokenVerifier.buildValidator` exige explicitamente o *claim* `exp` (`jwt.getExpiresAt() != null`),
      e `verify` valida tipos de `email`, `name` e `email_verified` sem coerção nem `ClassCastException`
      (Flyway **V3** / `api/openapi.yaml` preservados).
    - **Mutação (5/5 mortas):** remover o `try/catch` de data/entrada ou a guarda
      `grams > Weight.MAX_ABS_GRAMS` em `BodyMeasurementRepository.toHistory`, e remover a checagem de
      `exp`, `instanceof String` em `email`, ou `Boolean.TRUE.equals(claims.get("email_verified"))` em
      `NimbusGoogleIdTokenVerifier` matam `BodyMeasurementRepositoryTest` e `NimbusGoogleIdTokenVerifierTest`.
31. ✅ **Imutabilidade do histórico na camada SQL (`SessionDao`/`ActiveSessionRepository`) e validação JWT (`SecurityConfig`, 14/12/2026):**
    - `SessionDao.updateTypedValues` restringe rascunhos digitados em SQL a séries `PENDING` de uma
      sessão `ACTIVE` do usuário atual (`MINE_SQL`), impedindo gravações tardias em treinos
      descartados, encerrados ou de outra conta (Room **v9**).
    - `SessionDao` (`findSetInSession`, `deleteSet`, `completeSet`, `uncompleteSet`,
      `uncompleteSegmentsOf`, `updateSetTechnique`, `updateSetNotes`, `updateExerciseNotes`) e
      `ActiveSessionRepository` passam a exigir `session_id = :sessionId`, impedindo que escritas
      via sessão ativa modifiquem séries ou notas de sessões históricas já encerradas (`AGENTS.md` §6).
    - `SecurityConfig.jwtDecoder` exige `exp != null` e `sub` em formato UUID válido no *access token*
      Bearer, devolvendo `401 Unauthorized` em vez de aceitar JWT sem expiração ou causar `500` em
      controllers (`UUID.fromString`, Flyway **V3** / `api/openapi.yaml` intactos).
    - **Mutação (6/6 mortas):** remover o escopo de sessão em `SessionDao.updateTypedValues`,
      `uncompleteSet`, `updateSetNotes` ou `ActiveSessionRepository.confirmSet`, e remover `exp != null`
      ou `UUID.fromString(subject)` em `SecurityConfig.jwtDecoder` matam `ActiveSessionRepositoryTest` e
      `WebHardeningIntegrationTest`.
32. ✅ **Escopo e isolamento de técnicas + saneamento de publicação no `ShareRepository` (14/12/2026):**
    - `ShareRepository.importResolvedSync` / `insertPlannedTemplate` indexam técnicas ativas por
      `(TechniqueScope, code)` filtrando `ownerUserId == null || ownerUserId.equals(ownerId)`,
      impedindo que técnicas de escopo trocado (`AQ` em grupo/exercício, `SS` em série) ou
      customizadas de outro usuário local sejam vinculadas na importação (Room **v9**).
    - `ShareRepository.buildTemplateSnapshot` e `techniqueIdToCodeMap(ownerId)` limitam descansos
      negativos e omitem cargas fora de `±Weight.MAX_ABS_GRAMS`, faixas de reps invertidas/negativas e
      durações/descansos negativos de séries locais corrompidas antes de publicar no backend.
    - **Mutação (5/5 mortas):** resolver técnicas de grupo/exercício com escopo `SET`, técnicas de série
      com escopo `GROUP`, remover o filtro de `ownerUserId` em `techniqueIdsByScope`, ou remover o
      saneamento de carga/reps em `buildTemplateSnapshot` matam `ShareRepositoryTest`.
33. ✅ **Isolamento de técnicas por escopo/dono no `ExportRepository` e resiliência no `CatalogSeeder` (14/12/2026):**
    - `ExportRepository.indexTechniques`/`resolveTechniqueId` indexam técnicas ativas apenas de
      `ownerUserId == null || userId.equals(ownerUserId)` por `TechniqueScope` (`GROUP`/`EXERCISE`/`SET`),
      impedindo que técnicas de escopo trocado (`AQ` em grupo/exercício, `SS` em série), inativas ou
      de outro usuário local sejam vinculadas na restauração de backup (Room **v9**), limpando também
      `ge.techniqueCode` em grupos de sessão não resolvidos e contabilizando cada falha em
      `skippedUnresolved`.
    - `ExportRepository.importCustomExercises` define `isPrimary = equipment.isEmpty()` em vez de `i == 0`,
      garantindo que o primeiro equipamento válido após um código desconhecido continue primário.
    - `CatalogSeeder.parseStoredVersion` (também reutilizado em `SyncEngine.refreshCatalogIfNewer`) trata
      `catalog_version` corrompido ou negativo como `0`; `CatalogSeeder.parse` trata explicitamente
      `JSONObject.NULL` via `item.isNull(...)` sem gerar `"null"` literal, valida `version > 0`,
      `implements >= 1`, enums válidos (convertendo `IllegalArgumentException` em `JSONException`) e
      rejeita equipamento duplicado no mesmo exercício.
    - **Mutação (7/7 mortas):** ignorar `expectedScope` em `resolveTechniqueId`, omitir o filtro de
      `ownerUserId` em `indexTechniques`, omitir `counts.skippedUnresolved++`, voltar a `i == 0` para
      `isPrimary`, remover a recuperação de `NumberFormatException` em `parseStoredVersion`, remover
      `item.isNull(key)` em `optionalString` e remover o wrap de `IllegalArgumentException` em `parseEnum`
      matam `BackupImportRepositoryTest` e `CatalogSeederTest`.
34. ✅ **Decodificação estrita tipada na hidratação de sync (`SyncAggregateCodec` + `SyncEngine`) e persistência limitada em `SecureTokenStore` (14/12/2026):**
    - `SyncAggregateCodec.optNullableLong` e `optNullableInt` passam a rejeitar valores não numéricos
      com `JSONException` (em vez de coagir `deletedAt`/`archivedAt`/`weightGrams`/`reps` malformados
      para `0L`/`0`), e `parseEnum` substitui os 17 `Enum.valueOf(...)` diretos convertendo
      `IllegalArgumentException` ou tipo inválido em `JSONException`.
    - `SyncAggregateCodec.applyTemplateFromServer` e `applySessionFromServer` filtram exercícios por
      `dao.exerciseVisibleToUser(exerciseId, ownerUserId)` antes de inserir, impedindo vínculo ou
      colisão de FK com exercícios customizados de outra conta local ou inexistentes no mesmo aparelho,
      e descartam séries órfãs correspondentes (Room **v9**).
    - `SyncEngine.applyPullResponse` e `resolveConflict` encapsulam `JSONException` em
      `SyncPayloadException` para preservar o *rollback* transacional do cursor sem derrubar o worker,
      retornando `SyncResult.permanentFailure(...)` em `syncNow()`.
    - `SecureTokenStore` limita leituras a `MAX_TOKEN_FILE_BYTES` (`64 KiB`) limpando arquivos
      gigantes antes de tentar descriptografar, substitui `storageFile` via `Files.move`
      (`REPLACE_EXISTING`, com limpeza de `.tmp` em `finally` e `clear()`), e rejeita *ciphertexts*
      menores que 4 bytes com `GeneralSecurityException`.
    - **Mutação (7/7 mortas):** reverter `optNullableLong`/`optNullableInt` para `optLong`/`optInt`,
      remover o `catch (IllegalArgumentException)` em `parseEnum`, remover `exerciseVisibleToUser` em
      `applyTemplateFromServer`, deixar de capturar `SyncPayloadException` em `SyncEngine.syncNow`,
      remover o teto `MAX_TOKEN_FILE_BYTES` em `SecureTokenStore.readAll` e remover a guarda
      `ciphertext.length < 4` em `SoftwareAesGcmCipherBox.decrypt` matam `SyncAggregateCodecTest`,
      `SyncEngineTest` e `SecureTokenStoreTest`.
35. ✅ **Consumo atômico de tokens de autenticação (`backend`) e honestidade de nota/PRs (`android-app`, 14/12/2026):**
    - `RefreshTokenRepository.markRotatedIfActive`, `EmailVerificationTokenRepository.markUsedIfUnused`
      e `PasswordResetTokenRepository.markUsedIfUnused` aplicam `UPDATE ... WHERE ... IS NULL`
      condicional em SQL dentro de `AuthService.refresh`, `verifyEmail` e `confirmPasswordReset`
      (Flyway **V3** / `api/openapi.yaml` preservados). Em rotação concorrente de *refresh token*,
      `saveAndFlush(replacement)` + `markRotatedIfActive(...) == 0` dispara
      `revocationService.revokeFamily(...)` e `REFRESH_TOKEN_REUSED`, encerrando a família inteira em
      PostgreSQL sem dupla emissão nem *deadlock*.
    - `HistoryRepository.detailOf` saneia notas armazenadas fora da escala `1..5` (`MIN_RATING..MAX_RATING`)
      para `null`, evitando renderizar avaliações inválidas de sessões históricas corrompidas.
    - `PersonalRecordDao.countByExercise` passa a exigir `JOIN workout_session s` com
      `s.owner_user_id = :ownerUserId AND s.deleted_at IS NULL AND s.status = 'COMPLETED'`, impedindo
      que recordes órfãos de sessões excluídas masquem uma primeira ocorrência ou histórico limpo (Room **v9**).
    - **Mutação (6/6 mortas):** ignorar `rotated == 0` ou omitir `revocationService.revokeFamily` em
      `AuthService.refresh`, ignorar `markUsedIfUnused == 0` em `verifyEmail` ou `confirmPasswordReset`,
      repassar `entity.rating` sem checar `MIN_RATING..MAX_RATING` em `HistoryRepository.detailOf` e
      remover `s.deleted_at IS NULL` em `PersonalRecordDao.countByExercise` matam
      `AuthServiceConcurrencyTest`, `HistoryRepositoryTest` e `PersonalRecordRepositoryTest`.
36. ✅ **Guarda contra duplo envio, preservação de rascunhos e validação de nota nos ViewModels (14/12/2026):**
    - `ActiveSessionViewModel` preserva `drafts` quando `confirmSet`, `removeSet` ou `removeSegment`
      falham (removendo apenas no `onSuccess`), evitando perda silenciosa do que foi digitado se a
      gravação em disco falhar, e bloqueia duplo clique concorrente em `finish()`/`discard()` via
      `closing` + `summary != null`.
    - `RoutineEditorViewModel` bloqueia duplo clique em `save()` enquanto `saving || loading`, e
      impede criar uma rotina duplicada caso a rotina editada tenha falhado ao carregar (`loadFailed`),
      mantendo `saving = true` no sucesso e liberando para nova tentativa apenas em erro.
    - `SessionDetailViewModel.rate` rejeita notas fora de `1..5` (`HistoryRepository.MIN_RATING..MAX_RATING`)
      via `ratingFailures` sem lançar exceção não tratada nem sobrescrever o estado e ignora cliques na
      mesma nota já salva (evitando gravações redundantes em `workout_session`); `TemplateEditorViewModel`
      garante `room >= 0` e pula `addExercises` vazio quando o template já está no limite.
    - **Mutação (6/6 mortas):** limpar `drafts` antes do sucesso em `confirmSet`, remover `closing || summary != null`
      em `finish`, remover `saving || loading` ou `loadFailed` em `RoutineEditorViewModel.save`, e
      remover a faixa `MIN_RATING..MAX_RATING` ou a guarda de igualdade em `SessionDetailViewModel.rate`
      matam `ActiveSessionViewModelTest`, `RoutineEditorViewModelTest` e `SessionDetailViewModelTest`.
37. ✅ **Guardas contra respostas obsoletas, reentrada concorrente e erro explícito `429` no compartilhamento e configurações (14/12/2026):**
    - `ShareImportViewModel` passa a usar contador geracional (`lookupGeneration`) para descartar resultados
      ou erros tardios de buscas antigas, bloqueia `lookup` enquanto `importing == true` e marca
      `importCompleted` em sucesso impedindo duplicação da cópia local antes da navegação de retorno.
    - `MySharesViewModel` adiciona contador geracional (`loadGeneration`) na listagem e separa
      `activeRevokingId` do estado da lista, preservando o bloqueio visual e de reentrada durante
      atualizações concorrentes sem limpar em falso quando `load()` dispara em paralelo.
    - `MySharesFragment.mapError` passa a mapear explicitamente `ShareFailure.RATE_LIMITED` para
      `share_error_rate_limited` em `pt-BR`/`en` (alinhado com `ShareImportFragment` e `SharePublishSheet`).
    - `SettingsViewModel` guarda operações concorrentes de conta (`accountBusy` em `register`, `login`,
      `loginWithGoogle`, `syncNow` e `logout`) e de dados (`dataBusy` em `exportJson`, `exportCsv`,
      `exportBodyMeasurementsCsv` e `importJsonBackup`), liberando em sucesso e falha antes de emitir *feedback*.
    - **Mutação (8/8 mortas):** ignorar `token != lookupGeneration` em `ShareImportViewModel.lookup`,
      permitir `lookup` com `importing == true`, ignorar `importCompleted` em `confirmImport`, ignorar
      `token != loadGeneration` em `MySharesViewModel.load`, zerar `revokingId` no estado de carregamento
      de `MySharesViewModel.load`, omitir `ShareFailure.RATE_LIMITED` em `MySharesFragment.mapError`, e
      remover `accountBusy`/`dataBusy` em `SettingsViewModel` matam `ShareImportViewModelTest`,
      `MySharesViewModelTest`, `ShareErrorMappingTest` e `SettingsViewModelTest` (**886** testes JVM Android:
      `327` `:domain` + `559` `:app`; Room **v9** / Flyway **V3**).

Quem for continuar o projeto começa por [`HANDOVER.md`](HANDOVER.md), depois do
[`AGENTS.md`](../AGENTS.md).
