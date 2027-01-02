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
- O teste do APK público (#100) registra uma série fictícia na 0.10.8 e exige o mesmo
  treino, exercício, carga e repetições no histórico antes e depois de atualizar. O teste
  usa o canal do próprio app e exige reinício do processo. O telefone permanece em #31.
- ✅ Treze cenários na JVM exercitam o Android 9 e o SDK alvo (#103). A navegação
  distingue a janela antiga com teclado dos limites separados a partir da API 30.
  As mesmas verificações cobrem ficha, biblioteca, encerramento, assistência e Progresso.
  O emulador do CI continua na API 35. O teclado físico e o TalkBack seguem em #29 e #71.
- O teste de atualização pública (#99) verifica o estado da opção e da tarefa no Android
  antes do consentimento, com o pedido ainda aberto, após cancelar, ao confirmar e ao
  desligar. A execução periódica em rede sem tarifa e as restrições do aparelho continuam
  em #71.
- ✅ Atualização pelo próprio app (ADR-0056, #80). A consulta é manual ou agendada com
  consentimento a partir do Android 12. O [teste de atualização do PR #87](https://github.com/thiagojosetj/flowgym/actions/runs/53198823845/job/164743555957)
  confirmou a troca da 0.10.8 para a 0.10.9 em AOSP 35, a recusa inicial, o SHA-256
  e a persistência do tema e da unidade. O aceite no aparelho segue em #31 e #71.
- ✅ Assinatura local no Windows (ADR-0053). Os nomes de teste e release
  identificam instalações com bancos separados. A verificação do nome
  de teste falhou com os dois rótulos iguais. O release é inspecionado
  no próprio APK. O aparelho físico permanece fora desta validação.
- ✅ ADR-0044. Proteção do backup nas APIs 28–30 e assinatura verificada só após o portão
  em push para `main`. O novo teste falhou com o XML anterior. A etapa de assinatura foi
  exercitada localmente sem chave, com configuração parcial e com uma chave de teste.
  A restauração em aparelho continua pendente. A assinatura local está no ADR-0053.
- ✅ Inspeção do ambiente; instalação do Android SDK mínimo (autorizada).
- ✅ Git, `.gitignore`, `.gitattributes`, `.editorconfig`.
- ✅ Documentação: produto, arquitetura, banco, sync, roadmap, decisões.
- ✅ Projeto Android em Java (AGP 9.4.1, Gradle 9.7.1, compile/target 37, min 28), módulos `:app` e `:domain`.
- ✅ Banco inicial (Room v1) com schema exportado e verificado por teste.
- ✅ Navegação (single-activity + bottom navigation) e design system (Material 3, paleta própria, claro/escuro).
- ✅ Seletor de tema nas configurações.
- ✅ Build de release com R8 (minify + shrink) validado.
- ✅ CI (GitHub Actions): `push` e `pull_request` rodam `:domain:test`, `:app:testDebugUnitTest`,
  `:app:lintDebug`, `assembleRelease` e `:app:assembleDebugAndroidTest`, com cache do Gradle e a plataforma `android-37.0` instalada
  explicitamente. O job **reprova em qualquer achado de lint**, não só em erro (ADR-0035). Badge no
  README. Execução confirmada nos PRs #3, #4 e #5. A etapa nova de emulador de API 35
  testa migrações, interface e abertura do release com chave descartável.
- 🟡 **Testes instrumentados (`androidTest`):** `MigrationOnDeviceTest` (1 → 4 e 2 → 4),
  `ActiveWorkoutDeviceTest` (serviço `health` + notificação na API 34+) e `DeviceSmokeTest`. Na
  1ª execução no Galaxy S24+ (API 37), os 4 falharam por defeitos nos próprios testes/classpath
  (F8 `kotlinx-serialization` 1.7.3 vs 1.8.1 no `SchemaBundle`, F9 espera ainda dentro do editor em
  `ActiveWorkoutDeviceTest` e F10 virtualização de `RecyclerView` com 81 exercícios em
  `DeviceSmokeTest`); corrigidos em código (29/11/2026). A seção **Verificado em APARELHO** documenta a segunda execução.

### Fase 1 — Biblioteca 🟡
- ✅ Com pouca altura, busca e filtros rolam em uma área própria (#91). A lista preserva
  espaço para resultados e as ações ficam abaixo dela. As medições com texto nativo a
  200% cobrem 640 × 264, 640 × 180 e 360 × 245 dp, inclusive seleção, aviso de busca
  vazia e retorno à altura original. O teclado e o TalkBack físicos seguem em #29 e #71.
- ✅ Grupos/subgrupos hierárquicos (13 grupos, 38 subgrupos), 14 equipamentos, **81 exercícios** (catálogo **v3**) com textos próprios em pt-BR (JSON com UUIDs fixos).
- ✅ Lista, busca tolerante a acentos e apelidos, filtros combinados (grupo + subgrupo + equipamento + papel).
- ✅ Detalhe do exercício (principal em destaque, secundários, instruções, dicas, erros comuns, como registrar).
- ✅ Mídia. O **filtro de subgrupo é por imagem** — silhueta com a parte acesa, 13 grupos +
  38 subgrupos, desenhados neste projeto e gerados de `tools/musclemap.py` (ADR-0040).
  Cada exercício oficial tem duas posições vetoriais, legendas e instruções offline (#83, ADR-0057).
  Os testes verificam 81 pares distintos e evitam atribuir imagens a exercícios pessoais.
  A animação é opcional em LIB-05. As verificações com TalkBack no aparelho seguem em #29.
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
- Em 29/11, `DeviceSmokeTest` falhou ao fechar o teclado no aparelho. Após a inclusão das
  esperas pelo teclado, a [execução da 0.10.14](https://github.com/thiagojosetj/flowgym/actions/runs/53302252431/job/165070497096)
  passou nos 11 testes instrumentados no emulador API 35. Falta a nova conferência no Galaxy (#30).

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
- ✅ **Técnicas de escopo exercício (PIR e PIV)**. Seletor, explicação, remoção,
  rotação, cópia da ficha e snapshot independente por bloco na v8. O histórico
  conserva o método anterior. O app não sugere cargas nem muda as séries
  automaticamente. Falta conferir a rolagem na tela pequena com o teclado real.

### Fase 3 — Treino ativo 🟡
- ✅ O treino preserva a assistência planejada e digitada nos exercícios de peso corporal (#95).
  Séries e etapas aceitam o sinal pelo teclado ou por **Trocar sinal**. Sete testes conferem
  a indicação, os gramas gravados em kg e lb, a rotação e a distinção entre zero e vazio.
  Teclado e TalkBack em aparelho continuam em #29 e #71.
- ✅ O relógio, Pausar/Retomar, Finalizar e os quatro controles do descanso se ajustam
  ao espaço disponível (#82). As medições com texto nativo incluem 320 e 360 dp, paisagem,
  fonte de 200%, interface Grande, descanso de uma hora, altura reduzida pelo teclado e
  recuperação da altura original. O uso com teclado real e TalkBack segue em #29 e #71.
- ✅ **ACT-04** (21/12/2026). As notas da sessão entram no exercício e na série.
  O histórico separa nota da ficha, do exercício e da série. Testes cobrem o
  caminho da ficha ao histórico, rotação, limite de tamanho, remoção confirmada
  e reaproveitamento de uma linha. As colunas já existiam.
- ⬜ Validar os botões e o teclado em uma sessão longa, com TalkBack e fonte grande.
- ✅ **ACT-06 e ACT-07** (21/12/2026). Opção de aviso silencioso ao terminar o
  descanso, independente de som e vibração. A confirmação do vencimento confere
  a série e o instante no banco. A notificação pública oculta o nome e os
  botões de pausa e retomada identificam a sessão original. Testes cobrem
  prazo alterado, toque atrasado, privacidade, pausa e permissão negada.
- ⬜ Verificar entrega e cronômetro na tela bloqueada do telefone, inclusive
  quando o Android restringir o app em segundo plano.

- ✅ Uma sessão ativa não autoriza corrigir outra. A gravação do rascunho exige sessão ativa
  do usuário na mesma instrução SQL. As demais operações conferem exercício e série na
  transação. Testes rejeitaram os dois casos de regressão ao retirar as guardas.
- ✅ A recriação da tela durante um treino mantém o estado do pedido de notificação. O teste
  observou uma solicitação inicial e falhou ao retirar a restauração. Uma nova abertura
  independente pode pedir novamente se o Android permitir.
- 🟡 O teste instrumentado de edição de plano espera o teclado abrir no telefone sem teclado
  físico, fechar no diálogo e permanecer fechado ao voltar ao editor. Falta repetir no S24+.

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
- ✅ A revisão de encerramento (#90, §8) usa os dados digitados, inclusive em foco, e separa
  séries prontas, parciais, vazias e etapas. Uma etapa pronta sem a série principal leva
  à correção dessa série. A tela e o Room conferem os valores antes de salvar ou descartar.
  Uma falha na transação deixa o treino aberto para nova tentativa. O resumo informa
  quantas séries ficaram fora do volume. A validação com teclado físico está em #71.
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
- ⬜ **Validar no aparelho**: promoção do serviço com tipo `health` na API 34+, som e vibração com a
  tela apagada, `POST_NOTIFICATIONS` negado, force stop e reboot, teclado real, e o switch de
  pré-preenchimento em Configurações com fonte ampliada.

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
- ✅ Resumo (HIS-01, menos recordes e medalhas): duração total e efetiva, séries, repetições, volume e
  a linha "N séries não incluídas no volume", calculados pelo mesmo `SessionVolume` que a tela de
  finalização usa.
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
- ✅ A barra inferior e a seta de voltar usam as mesmas cinco abas do menu (#97).
  O teste de navegação cobre a seleção de Progresso, a abertura de Peso corporal e o
  retorno, além dos limites de janela com e sem teclado. Conferir os rótulos no aparelho
  com fonte ampliada e TalkBack em #29.
- ✅ A carga máxima da sessão, o recorde e as repetições por carga incluem cada etapa
  concluída de um drop-set. A série continua contando uma vez. Retirar os segmentos
  do cálculo fez o teste falhar.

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
- ✅ **PRG-05** — registro, histórico textual, gráfico e exclusão confirmada de peso
  corporal em kg ou lb. Banco v5. A suíte detectou a quebra da migração, a perda do
  fuso e do isolamento por usuário e o dobro do peso salvo. A revisão identificou
  e corrigiu perda do rascunho ao excluir uma medição. Validação em aparelho pendente.
- ✅ **Histórico de recordes** por exercício (ADR-0045). Testes de empates, blocos repetidos,
  primeira medição elegível, halteres, assistência, filtro, paginação e rotação. Aceitar
  empate ou ocultar as entradas com o painel aberto fez a suíte falhar. A revisão
  também identificou a necessidade de bloquear o gráfico quando há bases diferentes
  no mesmo treino. Conferir o painel com fonte ampliada no aparelho.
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
- ✅ **Calendário no app e banco v6** (21/12/2026). A Home abre a rotina e
  mostra o próximo treino. A tela separa consistência, aderência e meta semanal.
  Ajustes têm prévia e confirmação. O treino extra preserva o planejamento.
  A substituição do plano mantém os dados anteriores ao reabrir o banco.
- ✅ O reagendamento do ciclo preserva as sessões concluídas e os dias
  pulados. Um treino em andamento não pode perder seu dia por uma alteração.
  O cartão inicial mostra o plano atual ou explica como montar a rotina.
- 🟡 **Lembretes locais** via AlarmManager (ADR-0046). Testados em Robolectric.
  Faltam reinício, troca de fuso, economia de bateria e tela bloqueada em aparelho.
- As mutações de índice, validação transacional, meta, botão de pular, entrega
  e privacidade foram detectadas pelos testes. Ainda falta validar a atualização
  com dados reais em aparelho, sempre depois do backup.

### Fase 7 — Conquistas 🟡
- ✅ Catálogo local, quatro níveis, progresso por regra e resumo de desbloqueios.
  O banco v7 preserva a origem mesmo quando o treino sai do histórico (Q5).
  A revisão conferiu a separação de usuários, o tratamento de empates e a
  retomada após uma interrupção antes de gravar os níveis.
- ⬜ Validar o resumo com TalkBack, várias conquistas e fonte ampliada em aparelho.

### Fase 8 — Backend ⬜
Spring Boot 4 + PostgreSQL + Flyway + OpenAPI; contas (e-mail/senha, recuperação, verificação,
tokens com renovação, logout, Google).

### Fase 9 — Sync ⬜
Conforme [SYNC.md](SYNC.md).

### Fase 10 — Compartilhamento ⬜
Link, código, deep link e QR; importação como cópia; revogação.

### Fase 11 — Bioimpedância 🟡
- ✅ Registro manual de oito métricas opcionais e histórico, com horário local,
  conversão kg/lb para massas e exclusão confirmada do conjunto completo.
  A tela de peso corporal também mostra o peso da medição e protege o conjunto
  contra exclusão acidental. A rotação preserva os campos em edição.
- ✅ Evolução de uma métrica por vez, com data e valor selecionáveis, histórico
  textual e contagem separada de ausências e medições inválidas. A legenda do
  valor mais recente tem prioridade quando faltaria espaço para a do máximo.
- ⬜ Validar a digitação no teclado virtual do aparelho, fonte ampliada e TalkBack.
  Não há pareamento com balanças nem interpretação médica.

### Ajustes e acessibilidade
- ✅ Voltar da tela de backup não grava valores da hierarquia antiga na conta nova (#89).
  O teste com Room verifica os cinco ajustes e as datas originais, o retorno sem restauração,
  uma edição legítima e a preservação do texto em foco ao recriar Configurações.
- ✅ Falha de gravação mostra um aviso e recupera a preferência persistida daquele
  controle. Cada campo mantém a própria resposta enquanto a tela está inativa.
  Uma edição mais recente de descanso mantém sua digitação, mesmo se inválida.
  Som e vibração usam o padrão se o valor armazenado for desconhecido.
- ✅ A preferência local de espaçamento altera margens e intervalos dos layouts.
  O teste seleciona cada modo e mede a margem do conteúdo de Ajustes após recriar
  a tela (12, 16 e 20 dp). Confere também alvos de pelo menos 48 dp nos seletores.
- ⬜ Conferir a combinação de fonte grande e espaçamento ampliado no treino ativo
  em tela estreita e com o teclado aberto.

### Privacidade offline
- ✅ Backup manual com senha e restauração em uma instalação vazia. A leitura
  após a gravação precisa coincidir com a cópia gerada. Testes com dois bancos
  cobrem preservação da identidade, vínculos, destino ocupado e rollback.
  No emulador de API 35, o teste EncryptedSnapshotDeviceTest também passou
  com o provedor criptográfico do Android e dois bancos em memória.
- ⬜ Conferir o seletor de documentos e o fluxo debug → release com cópia de
  teste no aparelho. Preservar a instalação anterior até conferir o histórico.
- ✅ ADR-0050. Exclusão da nuvem, regras de transferência direta e verificação
  do manifesto de release e das permissões do APK no CI. O portão inspeciona
  também o conteúdo de cada variante das regras de backup no APK otimizado.
- ⬜ Verificar uma transferência local entre aparelhos compatíveis, usando
  dados de teste e conferindo a instalação de origem antes de qualquer limpeza.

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
- **Linhas do editor de série no aparelho, depois dos alvos de 48 dp.** O `item_plan_set` cresceu
  8 dp em altura quando os dois `ImageButton` de 40 dp subiram para `@dimen/touch_target_min`
  (PR #24, 28/12/2026). O `LayoutAccessibilityTest` prova a **dimensão declarada**, não a tela: o
  Robolectric mede texto a 1 px por caractere, então quantas séries cabem sem rolar, e se a linha
  ainda respira a 360 dp com fonte ampliada, continua sendo coisa de aparelho. Ver também se o
  ícone de 24 dp dentro do alvo maior não ficou solto do rótulo.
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
  demora um mês com muitas sessões (é uma consulta por sessão).
- **Exercícios personalizados (LIB-06) e catálogo v3 (81 exercícios) no aparelho:** formulário
  completo com teclado real (incluindo linhas múltiplas em "Como executar"), fonte ampliada a
  360 dp, diálogos de músculos/equipamentos com TalkBack, quebra do selo "Personalizado" na lista
  com nomes longos, além de rolagem, busca e filtros combinados da biblioteca com os 81 exercícios
  do catálogo v3.
- **Abertura e atualização da versão oficial.** O [ensaio da 0.10.15](https://github.com/thiagojosetj/flowgym/actions/runs/53303374424/job/165076316088)
  instalou a 0.10.8 no emulador API 35, atualizou pelo app e preservou tema e unidade. O fluxo
  com a assinatura definitiva no telefone e a conclusão de uma sessão nele continuam em #31.
- O [canal de distribuição](ATUALIZACOES.md) usa a identidade original de assinatura e
  um link permanente. A publicação depende do ambiente restrito da main e da verificação
  do pacote, versão e certificado. Consulte o resultado de cada entrega no GitHub Actions.

Levantadas pela revisão de 22/09/2026 e **não corrigidas às cegas**, porque dependem de ver a tela:

- **Snackbar do editor** pode aparecer mais alto que o necessário: o contêiner de conteúdo já recebe o
  inset da barra de navegação e o Snackbar pode somar o seu. Ajustar depois de medir em um aparelho.
- **Biblioteca em paisagem e telas baixas.** Após #91 os filtros rolam separadamente.
  Conferir o último resultado e a confirmação da seleção com teclado e TalkBack no aparelho.
- Validar em aparelho o teclado, o arrastar e soltar e o contraste real dos dois temas.
- **Fase 3, nada disso roda em Robolectric:** promoção do foreground service com tipo `health` na
  API 34+ (um tipo errado ou uma permissão-pré-requisito faltando só falha no aparelho, no momento em
  que o usuário toca "Iniciar treino"), cronômetro e contagem regressiva da notificação, som e
  vibração de fim de descanso com a tela apagada, `POST_NOTIFICATIONS` negado, force stop e reboot no
  meio do treino, e rolagem/foco com o teclado real numa sessão de 20 × 5 séries.

## Pendências de qualidade (não precisam de aparelho)

- ✅ Em 02/01/2027, o [lint da main](https://github.com/thiagojosetj/flowgym/actions/runs/53299148226/job/165060797115)
  detectou a versão 4.19 do Robolectric depois da aprovação do PR #92 no CI. A versão
  de testes foi atualizada (#93). O critério do lint continua o mesmo.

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

Verifique a [última publicação do Android](ATUALIZACOES.md) e acompanhe as
[pendências de aparelho](https://github.com/thiagojosetj/flowgym/issues/28). Antes de
qualquer teste no telefone, preserve a instalação com dados e siga o
[roteiro de cópia e validação](DEVICE_TESTING.md). Faltam os testes reais de teclado,
TalkBack, migração, primeira abertura, arquivos, retomada e avisos com a tela bloqueada.
