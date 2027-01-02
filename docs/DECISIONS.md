# Registro de Decisões (ADRs)

Formato curto: **Contexto → Decisão → Consequências**. Decisões podem ser revistas; nesse caso, a
ADR antiga é marcada como *substituída* e uma nova é criada. Pontos levantados em revisão (Codex)
são respondidos aqui quando mudam ou confirmam uma decisão.

| # | Decisão | Status |
|---|---|---|
| 0001 | Monorepo com builds independentes | Aceita |
| 0002 | Android em Java + Views/XML (sem Compose) | Aceita |
| 0003 | compileSdk 37, targetSdk 37, minSdk 28 | Aceita |
| 0004 | Módulos `:app` + `:domain` (Java puro) | Aceita |
| 0005 | Injeção de dependência manual (AppContainer) | Aceita |
| 0006 | LiveData + executores (sem RxJava) | Aceita |
| 0007 | UUID v7 gerado no cliente como PK | Aceita |
| 0008 | Cargas em gramas (inteiro) | Aceita |
| 0009 | Enums para comportamento, tabelas para conteúdo | Aceita |
| 0010 | Política de segredos | Aceita |
| 0011 | Scripts Gradle em Kotlin DSL | Aceita (discutível) |
| 0012 | JUnit 4 + Robolectric no Android | Aceita |
| 0013 | Hierarquia muscular autorreferente (2 níveis hoje) | Aceita |
| 0014 | Busca por coluna normalizada + LIKE | Aceita |
| 0015 | Sincronização por agregado com versão do servidor | Aceita |
| 0016 | Catálogo inicial em JSON com UUIDs fixos | Aceita |
| 0017 | Repositórios concretos, sem interfaces por enquanto | Aceita (discutível) |
| 0018 | Navigation sem Safe Args | Aceita |
| 0019 | Edição de template com rascunho e "Salvar" explícito | Aceita |
| 0020 | Idiomas: código em inglês, docs/UI em pt-BR | Aceita |
| 0021 | Backend com Maven | Aceita |
| 0022 | Treino ativo: timestamps + foreground service `health` | Aceita (implementada, ver 0031–0034) |
| 0023 | Biblioteca de gráficos | **Pendente** (Fase 5) |
| 0024 | Android Auto Backup habilitado com regras explícitas | Aceita |
| 0025 | Kotlin embutido do AGP 9 mantido no padrão | Aceita (revisada) |
| 0026 | Pacote Java neutro; nome do app provisório | Aceita |
| 0027 | Testes de UI na JVM com `TestGymApplication` | Aceita |
| 0028 | Revisão multi-lente com verificação adversarial antes de fechar cada etapa | Aceita |
| 0029 | Preferências da conta no banco, do aparelho no SharedPreferences | Aceita |
| 0030 | Técnica por série (não por exercício) | Aceita |
| 0031 | Treino ativo: escrita imediata por ação, sem rascunho em memória | Aceita |
| 0032 | Uma sessão ativa garantida pela transação, não por índice | Aceita |
| 0033 | Pareamento com a sessão anterior é derivado, não armazenado | Aceita |
| 0034 | Foreground service é projeção, nunca pré-requisito | Aceita |
| 0035 | CI no GitHub Actions; o job falha em qualquer achado de lint | Aceita |
| 0036 | Sessão do histórico é carregada uma vez, não observada | Aceita |
| 0037 | Segmento de drop-set soma volume, mas conta como uma série só | Aceita |
| 0038 | Grupo é gravado na hora, fora do rascunho do editor | Aceita (com ressalva) |
| 0039 | O APK que vai para o celular é o **release assinado**, e a chave mora fora do repositório | Aceita |
| 0040 | As imagens de músculo são **nossas**, vetoriais e **geradas** de uma única fonte | Aceita |
| 0041 | Excluir uma sessão **não** fere a imutabilidade do histórico | Aceita |
| 0042 | Os gráficos são desenhados em `Canvas` neste projeto, sem biblioteca | Aceita |
| 0043 | Engine de rotinas, aderência e metas da Fase 6 no `:domain` (estado derivado via eventos `SHIFT`) | Aceita |
| 0044 | Proteger o histórico no backup e assinar somente após validar a main | Aceita |
| 0045 | Derivar a evolução dos recordes de sessões completas | Aceita |

---

### ADR-0001 — Monorepo com builds independentes
**Contexto:** Android, backend, contrato de API e documentação evoluem juntos; uma pessoa desenvolve
e o Codex revisa por diff.
**Decisão:** um repositório com `/android-app`, `/backend`, `/api`, `/docs`. Cada projeto tem seu
próprio build (Gradle no Android, Maven no backend).
**Consequências:** um PR pode mudar API + cliente + docs de forma atômica. CI precisará de jobs
separados por pasta.

### ADR-0002 — Java + Views/XML
**Contexto:** objetivo explícito de consolidar Java. Compose exige Kotlin.
**Decisão:** app em Java, layouts XML, Material Components, AndroidX (ViewModel, LiveData, Room,
Navigation, WorkManager).
**Consequências:** mais código de boilerplate (adapters, mapeamentos) que em Kotlin/Compose, e
algumas APIs AndroidX são pensadas primeiro para Kotlin (Room 2.8 ainda suporta
`annotationProcessor` em Java — verificado em 21/09/2026). Monitorar anúncios de fim de suporte a
Java nas bibliotecas.

### ADR-0003 — Níveis de SDK
**Decisão:** `compileSdk 37`, `targetSdk 37`, `minSdk 28`. Justificativa completa em
ARCHITECTURE §3 (requisito da Play ≥ 36 desde 31/08/2026; `java.time` nativo; WebP animado nativo;
~95% de cobertura).
**Consequências:** precisamos lidar desde já com os comportamentos do Android 17 (tela grande sempre
redimensionável → layouts adaptáveis; áudio em segundo plano exige foreground service).

### ADR-0004 — Módulo `:domain` em Java puro
**Contexto:** regras de negócio não podem ficar espalhadas na UI e devem ser portáveis para iOS.
**Decisão:** módulo `java-library` sem dependências Android contendo modelos, cálculos e validações.
**Consequências:** testes rápidos na JVM; mapeamento explícito entre entidades Room e modelos de
domínio (mais código, porém fronteira clara). Cuidado: o `:domain` compila contra a API do JDK, e
não contra a do Android — só usamos APIs presentes no Android 9 (sem `List.of`, `String.isBlank`
etc.). O lint do `:app` verifica dependências (`checkDependencies`).

### ADR-0005 — DI manual
**Contexto:** projeto de aprendizado; poucas dependências hoje.
**Decisão:** `AppContainer` criado no `Application` monta banco, executores e repositórios;
ViewModels recebem dependências por uma factory.
**Alternativas:** Hilt (padrão da indústria; anotações e geração de código, mais uma dependência
com acoplamento de plugin Gradle ao AGP).
**Consequências:** nada de singletons improvisados — o container é a única raiz de composição.
Reavaliar Hilt quando o container passar de ~20 dependências.

### ADR-0006 — LiveData + executores
**Decisão:** leituras observáveis com `LiveData` do Room; escritas em executor single-thread;
eventos únicos com `Event<T>`.
**Alternativas:** RxJava 3 (poderoso, curva alta, mais uma dependência grande); coroutines/Flow
(exigem Kotlin).
**Consequências:** operadores limitados (`map`, `switchMap`, `MediatorLiveData`) — suficiente para as
telas previstas.

### ADR-0007 — UUID v7 no cliente
**Decisão:** PKs `TEXT` com UUID v7 (RFC 9562) gerado por `Ids.newId()` no `:domain`.
**Consequências:** criação offline sem colisão; ordenação aproximada por criação; PostgreSQL usa
`uuid`. `TEXT` ocupa mais espaço que `INTEGER` no SQLite — irrelevante no volume esperado.

### ADR-0008 — Cargas em gramas
**Decisão:** toda carga é `INTEGER` em gramas; kg/lb é só exibição.
**Consequências:** igualdade exata para PRs de "reps com a carga X"; conversão lb ↔ kg arredonda ao
grama (erro < 0,01 lb, invisível na exibição).

### ADR-0009 — Enums vs tabelas
**Decisão:** enum Java (salvo como `TEXT`) quando o **código** se comporta diferente para cada valor
(tipo de rastreamento, base de carga, lateralidade, papel do músculo). Tabela quando é **conteúdo**
que pode crescer (músculos, equipamentos, técnicas avançadas, conquistas, métricas corporais).
**Consequências:** técnicas avançadas nunca ficam presas a uma enum.

### ADR-0010 — Segredos
**Decisão:** nada de segredo no Git: `local.properties`, keystores, `.env`, `google-services.json`,
`application-local.*` estão no `.gitignore`. Configuração sensível via variáveis de ambiente ou
arquivos locais com um `*.example` versionado.

### ADR-0011 — Gradle em Kotlin DSL (discutível)
**Contexto:** o pedido é "app em Java". Scripts de build não são código do app.
**Decisão:** `build.gradle.kts` + version catalog (`gradle/libs.versions.toml`), que é o padrão
atual do Android Studio e da documentação oficial, com checagem de tipos e autocomplete.
**Alternativa:** Groovy DSL (mais próxima da sintaxe Java, porém com menos suporte de IDE).
**Consequências:** o código-fonte do app permanece 100% Java. Trocar para Groovy é mecânico, se
preferido.

### ADR-0012 — JUnit 4 + Robolectric
**Decisão:** JUnit 4 em `:app` e `:domain`. Robolectric para Room/ViewModel/UI na JVM.
**Motivo:** o runner do Robolectric e o `AndroidJUnit4` são baseados em JUnit 4; usar a mesma versão
nos dois módulos Android evita misturar APIs de assert/anotações. O backend usará JUnit 5 (padrão do
Spring Boot).
**Achados da implementação (21/09/2026):**
- Robolectric 4.17 no JDK 21 exige `--add-exports java.base/jdk.internal.access=ALL-UNNAMED`
  (configurado só na JVM de testes, em `app/build.gradle.kts`).
- **Dívida técnica:** o `MigrationTestHelper` do Room 2.8.5 falha sob Robolectric **no Windows** (o
  driver compara caminhos usando `/`). Por isso, na JVM, o `SchemaTest` compara o schema exportado
  com o gerado pelas entidades (pega "mudou a entidade e esqueceu a versão"), e os testes de
  migration de verdade (a partir da versão 2) ficarão em `androidTest`, rodando em aparelho/emulador
  ou em CI. Reavaliar a cada atualização do Room.

### ADR-0013 — Hierarquia muscular
**Decisão:** tabela `muscle` autorreferente (`parent_id`); dois níveis usados hoje.
**Alternativas:** duas tabelas fixas (grupo/subgrupo) — impede vincular um exercício a um grupo sem
subgrupo; *closure table* — excessiva para dois níveis.

### ADR-0014 — Busca
**Decisão:** `search_text` normalizado (sem acentos, minúsculas, com apelidos) + `LIKE '%termo%'`
com escape. **Por que não FTS:** FTS casa prefixos de tokens, não trechos no meio da palavra, e o
catálogo é pequeno.

### ADR-0015 — Sincronização por agregado
Ver [SYNC.md](SYNC.md). Concorrência otimista via `server_version`; cópias de conflito para
templates; eventos append-only para ajustes de rotina, PRs e conquistas. LWW apenas onde o risco
foi analisado e aceito.

### ADR-0016 — Catálogo em JSON
**Decisão:** `app/src/main/assets/catalog/catalog.json` com UUIDs fixos, um campo raiz `version`,
músculos (grupos com subgrupos aninhados), equipamentos e exercícios (que referenciam músculos e
equipamentos pelo `code`). O `CatalogSeeder` roda quando a constante `CatalogSeeder.BUNDLED_VERSION`
é maior que `app_metadata.catalog_version` — assim uma inicialização normal não precisa ler o JSON. O
`version` do JSON precisa ser igual a `BUNDLED_VERSION` (o `CatalogSeederTest` garante), então os dois
sobem juntos a cada mudança de catálogo.
**Regras do re-seed:** *upsert* (nunca DELETE+INSERT, que quebraria as FKs dos treinos); exercícios que
saírem do JSON são apenas **desativados**, e mantêm seus vínculos de músculos e equipamentos, porque
treinos antigos e estatísticas por grupo muscular ainda os usam.
**Alternativas:** banco pré-empacotado (`createFromAsset`) — binário, impossível de revisar por diff.
**Consequências:** o mesmo arquivo poderá alimentar a migration de seed do backend. Os textos do
catálogo são **autorais** (não copiados de nenhum produto).

### ADR-0017 — Repositórios concretos (discutível)
**Decisão:** repositórios são classes concretas; sem `interface` + `Impl` enquanto existir uma única
implementação.
**Motivo:** YAGNI e menos arquivos para quem está aprendendo. Os testes usam Room em memória
(Robolectric), que exercita o comportamento real.
**Gatilho para rever:** a Fase 9 (fonte remota) ou a necessidade de *fakes* em testes de ViewModel.

### ADR-0018 — Navigation sem Safe Args
**Decisão:** argumentos via `Bundle` com métodos de fábrica estáticos (`ExerciseDetailFragment.args(id)`).
**Motivo:** evita um plugin Gradle a mais acoplado à versão do AGP; poucos argumentos por tela.

### ADR-0019 — Edição de template
**Decisão:** o editor trabalha num **rascunho** (`TemplateDraft`, do `:domain`) guardado no ViewModel,
e o usuário salva explicitamente. Voltar com alterações pede confirmação.
**Consequências:** o rascunho sobrevive a rotação, mas não à morte do processo durante a edição
(risco aceito: edições curtas e raras). O **treino ativo** (Fase 3) terá persistência progressiva.

### ADR-0020 — Idiomas
Código, identificadores e commits em inglês; documentação e interface em pt-BR (`values/strings.xml`
é pt-BR; outros idiomas entram como `values-xx`).

### ADR-0021 — Backend com Maven
Maven é o padrão do ecossistema Spring e já está instalado; Gradle no Android é obrigatório. Aprender
os dois é útil. Maven Wrapper será versionado.

### ADR-0022 — Treino ativo
Tempo sempre derivado de timestamps persistidos; notificação com cronômetro nativo; foreground
service tipo `health` (+ `HIGH_SAMPLING_RATE_SENSORS`) enquanto houver treino ativo; sem
`SYSTEM_ALERT_WINDOW`; WorkManager não é usado para o descanso. Detalhes em ARCHITECTURE §6.

**Complementos ao implementar (27/09/2026):**
- O alerta de fim de descanso é um `Handler.postDelayed` dentro do serviço, sempre re-derivado de
  `rest_ends_at` e idempotente pelo id da série que já alertou. **Sem** `SCHEDULE_EXACT_ALARM`
  (restrito a apps de despertador e calendário) e **sem** `WAKE_LOCK` (um foreground service em
  execução não é congelado).
- Permissões declaradas: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH`,
  `HIGH_SAMPLING_RATE_SENSORS` (exigência da plataforma para o tipo `health`; o app não lê sensor
  nenhum — suprimido no lint com essa justificativa), `POST_NOTIFICATIONS`, `VIBRATE` e `WAKE_LOCK`.
- **Correção de 28/09/2026 (revisão):** esta ADR dizia "sem `WAKE_LOCK`, porque um foreground service
  em execução não é congelado". Isso confundia duas coisas: o processo não é congelado, mas a fila de
  mensagens é movida por `SystemClock.uptimeMillis()`, que **não avança enquanto o aparelho está
  suspenso**. Com o celular no bolso, um descanso de 90 s podia tocar minutos depois. O serviço agora
  segura um `PARTIAL_WAKE_LOCK` **com timeout**, apenas enquanto um descanso está correndo. Alarme
  exato continua descartado (permissão restrita a despertador e calendário).
- A atualização por segundo **não** é um LiveData observado pelo adapter (isso reenviaria a lista
  inteira a cada segundo), e sim um ticker que alimenta dois TextViews fixos fora da RecyclerView.

### ADR-0023 — Gráficos (pendente) — **SUBSTITUÍDO pela ADR-0042 em 26/11/2026**
> Esta entrada ficou **resolvida** pela [ADR-0042](#adr-0042--os-gráficos-são-desenhados-em-canvas-neste-projeto-sem-biblioteca):
> views próprias com `Canvas`, sem biblioteca. O texto abaixo fica como está, porque é o registro
> do que se sabia em setembro; a decisão está na 0042, não aqui.

Candidatos avaliados preliminarmente em 21/09/2026:
- **MPAndroidChart** — Java, Apache 2.0, mas sem release desde 2020 (efetivamente sem manutenção).
- **Vico** — mantida, Apache 2.0, porém API pensada para Kotlin.
- **Views próprias com `Canvas`** — zero dependências, controle total de acessibilidade; mais trabalho.

Tendência: views próprias para linha/barra, a confirmar na Fase 5.

### ADR-0024 — Auto Backup
> A política de backup foi substituída pelo ADR-0050 em 21/12/2026.

**Decisão:** `allowBackup=true` com `dataExtractionRules` explícitas (banco e preferências; nada de
cache).
**Motivo:** até existir conta/sync (Fase 9), o backup do Android é a única proteção contra perda do
celular. O backup em nuvem do Android é criptografado com a credencial de bloqueio da tela.
**Revisar** na Fase 9 (dados restaurados + sync).

### ADR-0025 — Kotlin embutido do AGP 9 mantido no padrão
**Contexto:** o AGP 9 liga o suporte embutido a Kotlin por padrão, mesmo em projetos só-Java. A
primeira versão desta ADR desligava-o com `android.builtInKotlin=false`, mas o próprio AGP 9.4
avisou (21/09/2026) que essa opção está **obsoleta e será removida no AGP 10**.
**Decisão:** manter o padrão. Sem fontes Kotlin, as tarefas de compilação Kotlin não fazem nada.
**Consequências:** nenhuma migração forçada no AGP 10. O código do app continua 100% Java; o
`kotlin-stdlib` já chegava de qualquer forma como dependência transitiva das bibliotecas AndroidX
escritas em Kotlin (Room, Lifecycle, Navigation).

### ADR-0026 — Nome e pacote
**Decisão:** pacote/namespace `io.github.thiagojosetj.gym` (neutro em relação à marca, baseado na conta
GitHub do autor); nome "FlowGym" só em `app_name`, `applicationId` e docs.
**Consequências:** trocar a marca = alterar 1 string + `applicationId` (antes da 1ª publicação). O
`applicationId` definitivo precisa ser decidido antes de publicar na Play (não pode mudar depois).

### ADR-0027 — Testes de UI na JVM com `TestGymApplication`
**Contexto:** não há emulador nem aparelho neste ambiente, mas o fluxo principal (biblioteca → treino →
salvar → reabrir) precisa de teste automatizado pela interface real.
**Decisão:** testes de UI em `app/src/test` com Robolectric + Espresso. Uma `TestGymApplication`
(só nos testes) sobrescreve `GymApplication.createContainer()` e monta o app sobre um banco em memória
com executores síncronos; a produção não tem nenhum gancho de teste além desse método protegido.
**Consequências:** testes rápidos e determinísticos, sem *idling resources*. Robolectric não substitui um
aparelho (teclado real, gestos, desempenho): os mesmos cenários devem ganhar versões em
`app/src/androidTest` quando houver dispositivo/CI com emulador.

### ADR-0028 — Revisão multi-lente com verificação adversarial
**Contexto:** o Claude implementa e o Codex revisa; ainda assim, erros sutis passam pelo autor.
**Decisão:** antes de fechar cada etapa, uma revisão com várias lentes independentes (regras de
domínio, dados, ciclo de vida/threads, UI/acessibilidade, build/segurança/privacidade, docs × código),
em que cada achado só é aceito se a maioria de três verificadores independentes (rastreamento de
código, comportamento da plataforma, intenção do produto) não conseguir refutá-lo.
**Primeira execução (22/09/2026):** confirmou, entre outros, que o re-seed do catálogo apagava os
vínculos musculares de exercícios aposentados, que a duplicação podia gravar um nome acima do limite,
que `Weight` aceitava `NaN`/`Long.MIN_VALUE`, e várias afirmações falsas nesta documentação. Todos
corrigidos com testes de regressão (ver histórico do Git).

### ADR-0029 — Preferências: conta no banco, aparelho no SharedPreferences
**Contexto:** o usuário pediu descanso padrão, som e vibração editáveis. Algumas preferências fazem
sentido seguir a conta para outro aparelho; outras são do aparelho.
**Decisão:** preferências **da conta** (descanso padrão, som e vibração do descanso, e no futuro
unidade e pré-preenchimento) ficam na tabela `user_setting`, chave-valor por usuário, com
`sync_status` — sincronizam por chave com última-escrita-vence (docs/SYNC.md §6). Preferências **do
aparelho** (tema, tamanho da interface) continuam em SharedPreferences (`UiPreferences`).
**Consequências:** um valor inválido no banco não pode derrubar o app: `SettingsRepository` cai no
padrão e registra um aviso. Chaves desconhecidas (de uma versão mais nova) são ignoradas, não apagadas.

### ADR-0030 — Técnica por série, não por exercício
**Contexto:** aquecimento, drop-set e rest-pause acontecem em **séries** específicas; pirâmide descreve
a sequência de séries; supersérie liga **exercícios**.
**Decisão:** `template_set.technique_id` guarda a técnica de cada série, e o editor passou a permitir
edição série a série (`ExercisePlanUpdate` recebe um `SetSpec` por série). O domínio valida que a
técnica existe e que seu escopo é `SET`; escopos `EXERCISE` e `GROUP` já existem no catálogo e ficam
disponíveis quando os grupos de exercícios entrarem.
**Consequências:** o card do treino mostra os badges das técnicas usadas, e cada opção do seletor tem um
ⓘ com descrição e instruções (o app explica o método em vez de mostrar só uma sigla).

### ADR-0031 — Treino ativo: escrita imediata por ação, sem rascunho em memória
**Contexto:** a ADR-0019 usa rascunho em memória + "Salvar" no editor de template. O treino ativo é
outra coisa: 90 minutos, tela apagada, processo morto a qualquer momento, e nenhum botão "salvar".
**Decisão:** cada gesto do usuário é uma transação (`ActiveSessionRepository`), e o ViewModel não
guarda nada que possa ser perdido — só o **texto em digitação** e quais cards estão recolhidos. A tela
observa o banco e renderiza o que está gravado.
**Consequências:** a série confirmada está no disco quando o método retorna; um kill só pode perder
digitação não confirmada, que por PRODUCT_SPEC §6.5 ainda não é resultado. Isso é provado pelo
`SessionRecoveryTest`, que fecha o banco em arquivo e reabre com um container novo.
Estende (não contradiz) a [[ADR-0019]], cuja última frase já previa persistência progressiva aqui.

### ADR-0032 — Uma sessão ativa por usuário: transação, não índice
**Contexto:** duas sessões ativas quebrariam o cronômetro, o descanso e a notificação.
**Decisão:** `countActive()` + inserção dentro de `runInTransaction` na thread única de disco. O
`observeActive()` ainda usa `LIMIT 1` como cinto de segurança.
**Por que não um índice único parcial:** o Room não declara `@Index(... WHERE status='ACTIVE')`, e criar
o índice por fora da declaração faz a validação de esquema do Room falhar ao abrir o banco. Uma tabela
de "lock" seria pior: criaria uma **segunda definição** de "ativo", que pode divergir de `status`.

### ADR-0033 — O pareamento com a sessão anterior é derivado, não armazenado
**Contexto:** PRODUCT_SPEC §11 pareia **séries de trabalho** pela posição. A primeira versão do SQL
pareava por `position` bruta: um aquecimento acrescentado hoje deslocava todo o "anterior" em um.
**Decisão:** o ordinal entre séries de trabalho é calculado em `:domain` (`WorkingSetPairing`), a
partir do `counts_as_working_set` da técnica. O SQLite da API 28 não tem funções de janela, então isso
não dá para fazer na consulta.
**Por que não uma coluna `working_position`:** exigiria migration e poderia divergir das técnicas.
Dado derivado se corrige com um release.

### ADR-0034 — O foreground service é projeção, nunca pré-requisito
**Contexto:** nada do serviço roda em teste de JVM, e as regras de tipo de serviço da API 34+ só
falham no aparelho — exatamente no momento em que o usuário toca "Iniciar treino".
**Decisão:** a sessão é gravada **antes** de qualquer tentativa de iniciar o serviço; o start fica em
try/catch; o serviço não guarda estado, observa o banco e se encerra sozinho quando não há sessão
`ACTIVE`; `POST_NOTIFICATIONS` negado degrada apenas a notificação.
**Consequências:** o pior caso é treinar sem notificação, nunca perder uma série. Falta validar em
aparelho (ROADMAP, pendências).

### ADR-0035 — CI no GitHub Actions, e o job falha em **qualquer** achado de lint
**Contexto:** o portão verde (`:domain:test`, `:app:testDebugUnitTest`, `:app:lintDebug` e
`assembleRelease`) só existia na máquina de quem desenvolve; o repositório é público e não havia como
provar que o `main` compila. A régua do projeto é **zero** achado de lint, mas `abortOnError = true`
só derruba o build em achados de severidade *erro*: um *warning* novo entraria sem ninguém ver.
**Decisão:** um workflow em `push` e `pull_request` roda as quatro tarefas na ordem em que dão
retorno mais rápido, e um passo seguinte lê `app/build/reports/lint-results-debug.xml` e falha se
houver **qualquer** `<issue>`. Esse passo também falha quando o relatório **não existe** — um passo
que não acha o que conferir não pode passar em silêncio. A plataforma `android-37.0` é instalada
explicitamente (`packages:`), em vez de confiar no que a imagem do runner traz naquele mês.
**Por que não `lint { warningsAsErrors = true }`:** seria uma linha em vez de um passo, mas mudaria
também o build local e o de release — uma regra nova de lint numa versão futura do AGP passaria a
quebrar o trabalho do dia em vez de aparecer como falha de CI. A régua de zero achado é do
repositório, não do compilador de quem está codando; o lugar de cobrá-la é o job.
**Consequências:** quem roda o portão localmente continua vendo *warnings* de lint sem falhar, e é o
CI que reprova. Se o caminho ou o formato do relatório mudar numa versão futura do AGP, o passo falha
com "relatório não encontrado" — ruidoso de propósito, porque o jeito errado de falhar é passar.
`assembleRelease` fica no job para que uma regra de *keep* faltando no R8 apareça aqui, e não na
véspera de publicar.

### ADR-0036 — Uma sessão do histórico é **carregada uma vez**, não observada
**Contexto:** todo o resto do app observa o banco por LiveData, e foi o certo em toda tela até aqui.
Mas as três piores falhas da Fase 3 foram da mesma família: uma tela montada a partir de **duas ou
três** consultas renderizava com o que respondesse primeiro (o `MediatorLiveData` de `observeSession`
ainda emite uma sessão com a lista de exercícios vazia se o cabeçalho chega antes das linhas). Os
testes não pegam isso, porque usam executores síncronos — nenhuma consulta chega "depois".
**Decisão:** a tela de uma sessão concluída usa `loadDetail(...)`, uma leitura única na thread de
disco que devolve tudo pronto. A **lista** continua observada, porque ela muda de verdade: um treino
finalizado em outra tela precisa aparecer nela — mas é **uma** consulta e um `map`, nunca fontes
combinadas.
**Por que isto não é inconsistência com a ADR-0006:** LiveData existe para refletir dado que muda.
Uma sessão concluída **não muda** — o histórico é imutável (PRODUCT_SPEC §2.3). Observá-la seria
esperar por uma segunda emissão que nunca vem, e pagar por isso com um estado intermediário que pode
ser desenhado. Carregar uma vez elimina a classe de bug inteira em vez de testá-la.
**Consequências:** rotacionar não relê o banco (o ViewModel sobrevive, como em `ExerciseDetailViewModel`).
Se algum dia o histórico ganhar edição (avaliação 1–5, observação da sessão), esta ADR precisa ser
revista — aí passa a haver o que observar, e a escolha certa muda junto.

### ADR-0037 — Um segmento soma no volume, mas o drop-set inteiro conta como **uma** série
**Contexto:** `set_log.parent_set_id` existe desde a v3 e nunca foi escrito. Antes de escrever a
primeira linha era preciso decidir o que cada etapa de um drop-set (`40×10 → 30×8 → 20×6`) faz com os
números, porque a escolha muda o valor em toda tela que mostra volume — e mudar depois reescreveria
sessões passadas.
**Decisão:** volume e repetições **somam todos os segmentos**; a contagem de **séries** conta **uma**.
**Por que não contar 3 séries:** "séries feitas" viraria uma métrica inflada, e as estatísticas de
séries por grupo muscular por semana (Fase 5) — que é métrica de treino de verdade, usada para
programar volume semanal — passariam a contar um drop-set como o triplo de um exercício feito em
séries normais. Duas pessoas com o mesmo treino teriam números incomparáveis por causa da técnica
escolhida.
**Por que não contar só a carga do topo no volume:** descartaria as 8 repetições a 30 kg e as 6 a
20 kg, que foram executadas. O §9 já proíbe descartar em silêncio; somar os segmentos é a mesma regra
de sempre aplicada a cada etapa, não uma regra nova.
**Consequências:** a linha "N séries não incluídas no volume" passa a contar **séries-pai**, senão um
drop-set com um segmento sem carga apareceria dentro e fora do volume ao mesmo tempo. Nenhuma
consulta que conta séries muda: todas já filtram `parent_set_id IS NULL`, e a primeira etapa **é** a
série-pai. Sem mudança de esquema — o banco continua na v3.
**Em aberto (Fase 5):** para recordes, o segmento de maior carga é o que vale para "maior carga".
Anotado no PRODUCT_SPEC §9.1; não implementado aqui.

### ADR-0038 — Grupo é gravado **na hora**, e não no "Salvar" do editor
**Contexto:** a ADR-0019 diz que o editor de treino trabalha com **rascunho** e só grava no "Salvar"
explícito. Os grupos de exercícios fogem disso: `TemplateRepository.createGroup`/`removeGroup`
gravam imediatamente, e o editor chama os dois na hora.
**Por quê:** o rótulo (A, B, C) é **derivado** e renumerado pela camada de dados a partir da ordem
dos exercícios — criar um grupo acima de outro renumera, apagar o A promove o B. Um grupo que
existisse só no rascunho não teria rótulo até salvar, ou obrigaria a UI a derivar letras por conta
própria, que é exatamente a duplicação que `GroupLabels` existe para impedir. O editor diz isso
antes de confirmar ("O grupo é gravado na hora").
**Consequência, e ela é real:** descartar o editor **não desfaz** um grupo. Isso é inconsistente com
o resto da tela e o usuário pode se surpreender. Fica assim por ora porque a alternativa — modelar
grupos no rascunho e reconciliar no salvar — é uma camada inteira a mais, e a parte que importa
(perder supersérie em silêncio ao editar ou duplicar o treino) já foi resolvida na camada de dados.
**Quando revisar:** se aparecer mais alguma coisa que precise ser gravada na hora, ou se o
"descartar" passar a confundir de verdade, o certo é levar os grupos para o rascunho reutilizando
`GroupLabels.forIndex` em vez de recalcular letras na UI.
**Também não feito ainda:** editar descanso ou técnica de um grupo depois de criado (`updateGroup`
existe, sem interface) e escolher a técnica do grupo (SS/BI/TRI/GS continuam sem uso).

### ADR-0039 — O APK que vai para o celular é o **release assinado**, e a chave mora fora do repositório
> O ADR-0044 substitui a política de assinatura no CI deste ADR.

**Contexto:** até aqui, pôr uma versão nova no aparelho exigia cabo e `./gradlew :app:installDebug`.
O `assembleRelease` produzia `app-release-unsigned.apk`, que o Android recusa instalar.
**Decisão:** o `build.gradle.kts` ganha um `signingConfig` de release lido de **variáveis de
ambiente** (`FLOWGYM_KEYSTORE_FILE`, `..._PASSWORD`, `..._KEY_ALIAS`, `..._KEY_PASSWORD`). Sem elas,
o release sai sem assinatura, exatamente como antes. O CI preenche essas variáveis a partir de
*secrets* do repositório, e publica o APK assinado como artefato de cada execução.
**Por que o release e não o debug:** o debug fica na chave que o próprio SDK gera. Assiná-lo com
outra chave faria o build instalado pelo cabo e o baixado se recusarem mutuamente — mesmo
`applicationId`, assinaturas diferentes — e a única saída seria desinstalar, **apagando o histórico
de treinos**. Como o release não tem o sufixo `.debug`, os dois **convivem** no aparelho, com bancos
separados: o do cabo para desenvolver, o baixado para usar de verdade.
**Efeito colateral que é na verdade o maior ganho:** o release passa pelo R8 (`isMinifyEnabled`), e
rodar esse APK no aparelho é a única forma de descobrir uma regra `keep` faltando. O gate só provava
que o R8 **compila**; nada ali prova que o app abre depois de encolhido.
**Segredo:** a chave **não** é versionada e eu nunca a vejo — quem a gera e a guarda como secret é o
dono do repositório (`docs/DEVICE_SETUP.md` tem os comandos). Um fork, ou um pull request vindo de um
fork, não recebe secrets: lá o passo anuncia que não há chave, o release sai sem assinatura e o
portão continua verde. Perder essa chave significa não conseguir mais atualizar por cima de um APK
já instalado, então ela precisa de backup fora do GitHub.
**Alternativas:** assinar o debug com uma chave fixa compartilhada (quebra o fluxo pelo cabo, acima);
commitar a keystore (o repositório é público, e a regra é não versionar keystore nenhuma).
**Pendente de aparelho:** que o APK encolhido pelo R8 realmente abre e funciona. Nada aqui prova isso.

### ADR-0040 — As imagens de músculo são **nossas**, vetoriais e **geradas** de uma única fonte
**Contexto:** o filtro da biblioteca tem 38 subgrupos com nomes como "vasto intermédio" e
"semitendinoso e semimembranoso". Quem não sabe anatomia não escolhe numa lista de nomes — e os
subgrupos existem exatamente para quem está afunilando o que quer treinar.
**Decisão:** uma silhueta esquemática em vetor, com a região acesa. Todo traço é escrito à mão em
`tools/musclemap.py`; nada é decalcado de produto nenhum nem de prancha anatômica com direitos.
**Por que não imagem pronta:** o repositório é público e a ADR-0016 já registra que o texto do
catálogo é autoral; a imagem não pode ter padrão mais baixo. Não existe conjunto gratuito,
consistente e devidamente licenciado de anatomia para usar.
**Por que vetor e não foto:** poucos KB, nítido em qualquer densidade, e **tingido pelo tema** — o
modo escuro sai de graça em vez de exigir um segundo conjunto de arquivos. Para "onde fica isso no
corpo", um esquema basta e é mais honesto que uma foto: não finge ser atlas.
**Gerado, não desenhado 51 vezes:** `tools/gen_muscle_drawables.py` produz os 53 VectorDrawables, e
`tools/preview_musclemap.py` produz a folha de revisão, das **mesmas** definições — a imagem revisada
e a instalada não podem divergir. Músculo par é desenhado **uma vez** e espelhado por
`<group android:scaleX="-1">`; desenhar os dois lados garantiria que eles fossem divergindo. Os 13
grupos **não são desenhados**: um grupo é a união dos seus subgrupos, composta na hora, então ganhar
um subgrupo atualiza o grupo de graça.
**Silhueta e região são arquivos separados**, sem cor assada, para a tela poder tingir corpo e
músculo com cores diferentes.
**A tabela dos 51 é escrita à mão** em `MuscleArt`, e não montada do código do músculo em tempo de
execução: nome vindo de string é invisível para o R8, que removeria os desenhos ou forçaria manter
todos os recursos do app, e o erro apareceria no aparelho em vez de no build.
**Garantia:** `MuscleArtTest` lê o `catalog.json` que o app embarca e falha se qualquer músculo
ficar sem imagem, ou se dois códigos apontarem para o mesmo desenho. Foi verificado por mutação, não
por confiança.
**Custo:** +38 KB no APK release (3.307.891 → 3.346.855 bytes).
**Alternativas recusadas:** miniatura de músculo na lista de exercícios (o dono do projeto preferiu
ilustrações do movimento ali — ver `docs/EXERCISE_ART.md`); PNG gerado por IA para a anatomia (perde
o tema e pesa muito mais).
**Pendente de aparelho:** a linha com fonte ampliada, e se as regiões pequenas (glúteo mínimo,
transverso, manguito rotador) ainda se distinguem a 40 dp.

### ADR-0041 — Excluir uma sessão **não** fere a imutabilidade do histórico
**Contexto:** o `HistoryRepository` dizia, no próprio Javadoc, "read-only by construction: history is
immutable, and there is no write on this class to make it otherwise". Mas registrar um treino errado
— começar o treino errado, confirmar série que não aconteceu — não tinha saída: a coluna `deleted_at`
existia e **nunca era escrita**, e o número ficava nas suas estatísticas para sempre.
**Decisão:** HIS-05. A lista do histórico ganha "Excluir do histórico" por linha, com confirmação que
nomeia a sessão.
**Por que isso não contradiz a imutabilidade:** "imutável" sempre significou que os números de uma
sessão **não são reescritos depois** — editar um treino não altera uma sessão passada (ADR-0036).
Excluir não reescreve nada: a sessão sai **inteira**. A regra existe para impedir que o passado seja
*corrigido*, não para obrigar alguém a conviver com um registro falso.
**Soft delete, como o descarte:** a linha permanece e `deleted_at` é marcado, porque apagar a linha
deixaria o servidor com uma sessão que este aparelho não sabe mais que existiu, e nada para mandar
removê-la. Toda leitura já filtrava `deleted_at IS NULL` pelo `MINE_SQL`, então a escrita foi o único
pedaço que faltava.
**Excluir duas vezes não é erro:** `delete` responde `false` em vez de lançar. A tela não tem nada
diferente a fazer, e a linha já saiu da lista observada.
**Consequência conhecida e NÃO resolvida:** o pareamento "anterior" (ADR-0033) é gravado no início da
sessão em `previous_session_exercise_id` e **não** filtra sessões excluídas. Uma sessão posterior
continua comparando com a sessão que você excluiu. Está errado — se você apagou porque foi engano, os
números dela não deviam guiar o próximo treino — e consertar exige repareamento, que é trabalho de
outro tamanho. Fica registrado como lacuna, não como detalhe.
**Mesma linha, a avaliação (HIS-06):** gravar a nota 1–5 numa sessão encerrada também é escrita em
sessão terminada, e também não é reescrita de resultado — a nota é **comentário de quem treinou**,
não medição. Nenhuma série, carga ou duração é tocada. É por isso que ela mora no
`HistoryRepository`, ao lado da exclusão: as duas escritas em sessão encerrada ficam no mesmo
lugar, onde a regra pode ser lida de uma vez.
**Alternativas:** apagar a linha de verdade (quebra o sync); permitir editar a sessão em vez de
excluir (aí sim feriria a imutabilidade, e é o que a ADR-0036 recusa).

### ADR-0042 — Os gráficos são desenhados em `Canvas` neste projeto, sem biblioteca
**Contexto:** a PRG-01 pede gráficos de carga, volume e repetições. A decisão "biblioteca de
gráficos ou `Canvas` próprio" estava registrada como pendente desde a PRG-04, e nem uma barra
proporcional foi desenhada enquanto ela estava aberta — barra proporcional já é gráfico.
**Decisão:** `View` própria desenhando em `Canvas`. **Nenhuma dependência nova.**
**Por quê:**
- O que este app precisa é **uma série por vez** sobre algumas dezenas de pontos, com eixos
  discretos. São ~300 linhas de desenho. Biblioteca se paga quando se precisa de zoom, pan,
  combinação de tipos, milhares de pontos — nada disso está pedido.
- **As candidatas reais não servem.** A MPAndroidChart é Java/Views e encaixaria, mas está sem
  release há anos: seria uma dependência que este projeto não consegue atualizar, num app cujo
  `minSdk`/`target` sobem. Vico e as alternativas modernas são **Compose primeiro**, e Compose está
  vetado neste projeto. AnyChart/Highcharts são licença comercial ou `WebView` — um `WebView` para
  desenhar oito pontos é absurdo, e leva a superfície de rede para dentro de um app offline-first.
- **Estilo.** Toda biblioteca traz o próprio sistema de cores e tipografia, que briga com os tokens
  do Material 3 daqui. Desenhando, o gráfico lê `?attr/colorPrimary` e companhia e acerta claro e
  escuro de graça, pelo mesmo tema do resto.
- **Testável onde este projeto testa.** O desenho roda na JVM (Robolectric com gráficos nativos):
  dá para renderizar num `Bitmap` e afirmar coisas sobre o resultado, e até salvar o PNG e olhar.
  Isso não substitui aparelho, e está dito no ROADMAP.
**Regras que o gráfico obedece, registradas para não serem rediscutidas:**
- **Nunca dois eixos Y.** Carga (kg), volume (kg) e repetições (contagem) são escalas diferentes, e
  dois eixos no mesmo desenho inventam uma correlação que não está no dado. Por isso é **uma medida
  por vez**, escolhida por botão — e não três séries empilhadas.
- **Uma cor só, e os recordes marcados por forma, não por cor.** Isto saiu de uma medição, não de
  gosto: rodando o validador de paleta com a `colorPrimary` e a `colorTertiary` deste app como duas
  fatias de gráfico, o par **reprova** — ΔE 14,0 no claro (o piso para visão normal é 15), e no
  escuro as duas caem fora da faixa de luminosidade. Teal escuro e âmbar escuro são difíceis de
  separar até com visão de cores completa. Com **uma** série não existe par para confundir: a linha
  é a `colorPrimary` (contraste 5,83:1 no claro e 9,52:1 no escuro contra a superfície do cartão,
  bem acima do piso de 3:1), e o ponto que detém recorde se distingue por marcador maior com anel e
  por rótulo escrito.
- **Grade e eixos recessivos** (1 px, sólidos, uma lasca acima da superfície: 1,53:1 no claro,
  1,75:1 no escuro — baixo **de propósito**, grade não é dado), **texto nunca na cor do dado**, e
  **rótulo só no extremo e no último ponto** — número em cima de cada ponto não é lido.
- **O gráfico nunca é o único caminho para um valor.** A lista sessão por sessão embaixo é a visão
  em tabela, e ela existia antes do gráfico de propósito.
- **Toque no lugar de hover.** Celular não tem hover: tocar perto de um ponto o seleciona e os
  valores daquela sessão aparecem como texto, com a coluna inteira como área de toque.
**Consequências:** o desenho, os eixos e o toque são nossos para manter, e não há zoom nem pan (não
está pedido; se for pedido, reabrir esta decisão). Acessibilidade exige `contentDescription` no
desenho, porque um `Canvas` é invisível para o leitor de tela — a tabela embaixo é o que garante o
acesso ao valor.
**Alternativas:** MPAndroidChart (sem manutenção), Vico (exige Compose), `WebView` com biblioteca JS
(rede e peso num app offline-first), e "sem gráfico nenhum" (que era o estado até aqui, e deixa a
PRG-01 inteira de fora).

---

### ADR-0043 — Engine de rotinas, aderência e metas da Fase 6 no `:domain` (estado derivado via eventos `SHIFT`)
**Contexto:** a migração v3 → v4 ainda aguarda validação em aparelho com dados reais, impedindo
qualquer tabela nova (migração v5) para persistir rotinas e metas (`DATABASE.md` §3 Fase 6). Ao
mesmo tempo, as regras puras de cronograma, ajustes (*append-only*), consistência vs. aderência,
metas semanais e política de lembretes (`PRODUCT_SPEC` §4.6 e §12) não dependem de SQLite nem de
UI para existir e serem provadas.
**Decisão:** implementar todo o motor da Fase 6 no pacote `domain.routine` do `:domain` antes da
migração v5, representando o avanço/adiamento de ciclos (`RoutineAdjustment.Kind.SHIFT`) por uma
máquina de estados `O(eventos)` com contador de dias adiados (`deferredRemaining`) e índice no
ciclo (`cycleIndex`), mantendo rotinas semanais fixas imutáveis a `SHIFT`.
**Por quê:**
- **Sem reescrita do passado:** cada ajuste só atua a partir de `effectiveDate`; dias anteriores ao
  evento não são recalculados retroativamente e mantêm o registro histórico intacto.
- **Cancelamento exato entre adiar e adiantar:** quando há dias adiados pendentes
  (`deferredRemaining > 0`), um evento negativo (`SHIFT -k` / "Adiantar") cancela primeiro os
  descansos reagendados antes de avançar `cycleIndex`, evitando deslocar o ciclo além do esperado.
- **Rotina semanal nunca desliza:** tentar prever `SHIFT` em `RoutineKind.WEEKLY` falha com
  `IllegalArgumentException`, e a avaliação ignora `SHIFT` nela (regra explícita da §12.1).
- **Honestidade nas métricas:** dias `PENDING` de hoje não quebram sequências em andamento nem
  entram no denominador decidido; com zero dias decididos (ou zero dias de treino decididos), os
  percentuais de aderência retornam `null` em vez de inventar `0%` ou `100%`. Consistência
  (`ConsistencyMetrics`) e aderência (`AdherenceMetrics`) são calculadas separadamente, e treinos
  em dias de descanso entram em `extraSessions` sem quebrar a aderência (§12.3 + Q2/Q3).
**Consequências:**
- Quando a v4 for validada no aparelho e a v5 abrir as tabelas `routine`, `routine_slot`,
  `routine_adjustment`, `goal` e `workout_session.routine_id/.routine_date`, DAO/repositório e UI
  já terão um motor 100% testado na JVM e compatível com API 28+.
- A engine assume os alinhamentos provisórios de Q2 (`SKIP` quebra a aderência) e Q3 (treino em
  dia de descanso não quebra a aderência e conta como extra); se o dono inverter Q2 ou Q3 antes de
  implementar a UI/v5, a mudança fica concentrada em `PlannedDay`/`RoutineEngine`.
**Alternativas:**
- **Guardar contador mutável `current_slot_index` no banco:** rejeitada por tornar ajustes futuros,
  prévia antes/depois e exclusão/correção de histórico frágeis (já descartada também em `DATABASE.md` §3).
- **Esperar a migração v5 para escrever as regras:** atrasaria sem necessidade a validação das regras
  puras de negócio que não precisam de Android nem de SQLite.
- **Retornar `0%` ou `100%` quando não há dias decididos:** rejeitada por violar a regra de
  honestidade de dados (`AGENTS.md` §6).

### ADR-0044 — Proteger o histórico no backup e assinar somente após validar a main

**Contexto.** Nos Android 9 a 11, as regras incluíam banco e preferências sem exigir
criptografia no cliente. No CI, o Gradle recebia o material de assinatura durante testes
e builds de branches com acesso aos secrets.

> O ADR-0050 substituiu a parte de backup desta decisão. A assinatura continua valendo.

**Decisão.** Exigir `clientSideEncryption` para ambos os domínios na API 28–30.
Na API 31+, manter a política de nuvem criptografada e a transferência direta separada.
O fluxo de CI assina apenas em push para `main`, depois dos testes e do lint, com
`apksigner`. A etapa verifica o APK, apaga a chave temporária mesmo em caso de erro
e libera o artefato apenas após a verificação. A assinatura local opcional continua disponível.

**Por quê.** O histórico é privado. A compilação e os testes não precisam da chave.
Uma atualização instalada no telefone deve vir de um commit integrado.

**Consequências.** Na API 28–30, transportes que não indicam criptografia no cliente
podem não copiar os dados, inclusive em migrações entre aparelhos. Confira o histórico
no destino antes de apagar a origem. Sem os quatro secrets configurados não há APK de
instalação. Uma configuração parcial falha com diagnóstico. A regra no workflow reduz
a exposição acidental. Para proteger a chave de alterações ao próprio workflow, o dono
também pode restringir os secrets a um ambiente protegido no GitHub.

**Alternativas.** Desativar todo backup eliminaria a recuperação após perda do telefone.
Assinar em todo push distribuiria versões experimentais. A assinatura externa mantém
a mesma chave do ADR-0039 sem fornecê-la ao Gradle do CI.

### ADR-0045 — Histórico de recordes calculado a partir dos treinos

**Contexto.** O histórico de exercícios já contém cada carga, repetição e dia local.
Um exercício pode ocorrer em vários blocos do mesmo treino. A tela contava blocos como
sessões e podia subestimar o volume máximo de uma sessão.

**Decisão.** Preservar os blocos no mapeamento e agrupá-los por identificador da sessão
ao calcular os pontos e os recordes. Para cada métrica, emitir o primeiro valor elegível
como base e depois uma linha por melhora estrita, considerando o melhor resultado final
da sessão. Para repetições, cada par (gramas, base de carga) tem seu próprio histórico.
A maior carga continua sendo o maior número registrado, na unidade de registro (§10).
O volume usa a carga efetiva. O gráfico de carga omite comparações entre bases distintas,
inclusive em blocos de um mesmo treino, com uma explicação.

**Por quê.** Uma tabela de recordes precisaria ser reconstruída após a exclusão de um
treino. O cálculo sobre os dados originais obtém a mesma sequência ao reabrir a tela
e preserva as bases, os empates e o dia das sessões sem duplicar dados pessoais.

**Consequências.** A lista de recordes considera todo o histórico e mostra dez entradas
por página. Excluir um treino altera o conjunto de dados para o próximo cálculo.
Esse histórico acompanha as sessões disponíveis. O custo de leitura cresce com a
quantidade de séries do exercício. A versão do Room permaneceu em 5.

**Alternativas.** Persistir uma tabela derivada exigiria migração, recomposição e
tratamento próprio na sincronização. Registrar cada aumento intermediário dentro de
um treino confundiria aquecimento progressivo com vários recordes do mesmo dia.

## ADR-0046 — Rotinas versionadas e lembretes locais aproximados (21/12/2026)

**Contexto.** O calendário do ADR-0043 precisa sobreviver ao encerramento do app.
Alterar o plano ou mudar o fuso pode invalidar tanto uma tela aberta quanto um aviso
já agendado. Um aviso de treino é opcional e pode revelar uma preferência pessoal.

**Decisão.** Arquivar a rotina ao substituí-la, registrar ajustes como eventos
e vincular a sessão planejada por identificador e data. Conferir a escolha
na transação de início. Persistir a meta separadamente. Usar um único alarme
inexato do Android, com receptor privado e nova leitura do banco na entrega.
Recalcular ao reiniciar ou ajustar o relógio e usar conteúdo genérico na versão
pública da notificação. O usuário ativa os avisos.

**Por quê.** O histórico continua legível depois de uma troca de plano.
O alarme atende a um horário local aproximado com a API já disponível no app.

**Consequências.** A v6 acrescenta quatro tabelas e duas colunas opcionais.
O app recebe o aviso de reinício do sistema. Restrições de bateria podem atrasar
a entrega. A permissão e o canal de notificações precisam estar habilitados.

**Alternativas.** Regravar a rotina ativa perderia a interpretação dos vínculos
anteriores. WorkManager acrescentaria uma dependência para uma única entrega
local. Alarmes exatos exigiriam acesso adicional sem necessidade de precisão.

## ADR-0047 — Catálogo local e registro permanente de níveis (21/12/2026)

**Contexto.** Uma sessão pode superar vários marcos. Pelo §18 Q5, excluir o
treino deve preservar as conquistas, enquanto o progresso reflete as sessões
disponíveis. A gravação do treino tem prioridade sobre qualquer celebração.

**Decisão.** Usar definições e quatro níveis em JSON, com limites ilustrativos
para sete regras. Persistir o primeiro cruzamento de cada nível por usuário
com instante, sessão e dia registrado. Após o commit da sessão, calcular em
segundo plano. Repetir na abertura para recuperar trabalho interrompido.
Mostrar as conquistas no resumo existente. A carga do supino usa somente
registros totais. Recordes usam as mesmas primeiras marcas e melhoras da §10.

**Por quê.** O índice único torna a retomada idempotente. Separar a gravação
preserva o treino se a leitura do catálogo falhar. Um aviso no resumo deixa
o registro de séries livre de interrupções.

**Consequências.** A v7 acrescenta três tabelas. O cálculo percorre o histórico
em lote e o custo cresce com o número de séries. A leitura do resumo consulta
apenas as definições, os níveis e os desbloqueios. Os limites podem ser
revistos no catálogo. Eles não orientam a escolha da carga do treino.

**Alternativas.** Derivar tudo ao abrir a tela revogaria conquistas após uma
exclusão. Guardar apenas um total acumulado não preservaria a origem de cada
nível e exigiria compensações ao apagar sessões.

## ADR-0048 — Avisos de descanso privados e vinculados ao treino (21/12/2026)

**Contexto.** Durante o treino pode haver pausa, extensão, cancelamento ou troca de
série antes da execução de um aviso. O nome do treino pode conter texto pessoal.
O serviço já controla o cronômetro e o som e a vibração são configuráveis.

**Decisão.** Oferecer um aviso visual local e silencioso, inicialmente desligado,
com canal próprio. Antes de avisar, conferir sessão, série e instante previstos
na mesma transação que limpa o descanso. Descartar avisos com um minuto ou mais
de atraso e pedir ao sistema que remova o aviso ao terminar o minuto. Usar uma
versão pública genérica para as notificações. As ações imutáveis da notificação
persistente carregam a sessão de origem.

**Por quê.** Uma notificação entregue tarde pode induzir a pessoa a interromper
outra série. Um canal independente permite silenciar esse tipo de aviso no Android.

**Consequências.** O controle fica no aparelho. Uma permissão negada preserva
o registro e os controles de som e vibração. A entrega real com economia de
bateria e o comportamento da tela bloqueada precisam ser validados no telefone.

**Alternativas.** Reutilizar o canal da notificação persistente confundiria dois
controles diferentes. Agendar um segundo alarme manteria duas fontes de tempo e
exigiria sincronizá-las a cada ajuste.

## ADR-0049 — Pirâmides por bloco do treino (21/12/2026)

**Contexto.** Uma pirâmide descreve a sequência de séries de um exercício.
Dois blocos do mesmo exercício podem ter métodos diferentes. Uma alteração
posterior do catálogo ou da ficha deve preservar o histórico.

**Decisão.** Guardar a referência opcional da técnica na linha da ficha.
Ao iniciar, copiar identificador, código e nome para o bloco da sessão.
Aceitar novas escolhas somente se forem ativas, visíveis e do escopo de
exercício. Preservar uma técnica desativada já atribuída à mesma linha,
permitindo a remoção explícita. Manter todos os valores digitados.

**Por quê.** A sequência é uma escolha do usuário. Uma carga de uma série
não fornece dados suficientes para calcular as demais.

**Consequências.** A migração v8 acrescenta campos opcionais. As fichas
antigas abrem sem pirâmide. O editor exige rolagem em telas menores.

**Alternativas.** Repetir o método em cada série conflitaria com a escolha
individual de aquecimento ou drop-set. Consultar o catálogo ao mostrar o
histórico permitiria que uma renomeação alterasse treinos anteriores.

## ADR-0050 — Manter dados locais e excluir o backup automático em nuvem (21/12/2026)

**Contexto.** O dono escolheu priorizar o Android offline sem enviar dados.
O app não usa internet. O transporte de backup do sistema é independente
dessa permissão. A política anterior permitia cópias na nuvem com criptografia.

**Decisão.** Excluir todos os domínios do backup em nuvem no Android 12+.
No Android 9 a 11, exigir o sinal de transferência direta entre aparelhos.
Em ambos os casos, limitar a transferência a banco e preferências. O CI
inspeciona as referências no manifesto de release e as permissões do APK.
A configuração segue as [regras de backup do Android](https://developer.android.com/identity/data/autobackup).

**Por quê.** O modo de uso deve respeitar a escolha de manter treinos,
observações e medições com o usuário até uma transferência intencional.

**Consequências.** Não contar com restauração em nuvem ao perder o telefone.
A transferência entre aparelhos depende do sistema e do fabricante. A mudança
só vale após atualizar e não apaga cópias prévias. O comportamento em aparelhos
reais ainda precisa de verificação.

**Alternativas.** Exigir criptografia continuaria permitindo envio. Desativar
todo backup com um único atributo poderia impedir uma migração local esperada.

## ADR-0051 — Uma medição para todos os valores informados (21/12/2026)

Um registro de bioimpedância usa a origem `MANUAL_COMPOSITION` e uma linha por
métrica disponível. O banco v8 já suporta essa estrutura. As duas telas usam
a definição WEIGHT em gramas. A conversão de lb arredonda ao grama mais próximo.
Os percentuais usam centésimos de ponto percentual e o índice visceral é inteiro.
A coluna REAL só recebe inteiros representáveis exatamente, conferidos antes
da gravação. A leitura informa quantos registros incompatíveis omitiu.

A exclusão lógica do registro apaga o conjunto da exibição. Para evitar que
uma ação sobre o peso retire também as demais medidas, a exclusão em Peso
aceita apenas a origem MANUAL. A tela de bioimpedância confirma o conjunto.

## ADR-0052 — Backup manual offline com restauração transacional (21/12/2026)

O backup automático na nuvem continua desligado. O usuário pode criar um arquivo
local em Ajustes, inclusive para passar de uma instalação de testes a uma
instalação de release vazia. O app pede um documento local ao Android e só
aceita os provedores de armazenamento e Downloads do sistema. Não guarda a URI.

**Formato 1**. Um retrato lógico das tabelas Room v8 inclui o usuário local,
o catálogo v3, treinos e sessões, notas, medições, rotinas, metas, conquistas,
preferências da conta e registros removidos logicamente. O limite é 8 MiB
antes da criptografia, com até 1 MiB por campo de texto. O app não exporta
preferências específicas do aparelho. Ler as tabelas em uma transação inclui
também os dados recentes que podem estar no WAL.

O arquivo começa com FLOWGYM e o byte de versão 1. O cabeçalho inclui salt de
16 bytes e nonce de 12 bytes, novos a cada cópia com SecureRandom. A senha de
12 a 128 caracteres alimenta PBKDF2-HMAC-SHA256 (600 mil iterações). AES-256-GCM
autentica o cabeçalho e o conteúdo com uma tag de 128 bits. Só o arquivo cifrado
chega ao provedor. O app relê a cópia antes de exibir sucesso. Usa as APIs da
plataforma, sem dependências novas. Referências de implementação incluem
[Android](https://developer.android.com/privacy-and-security/cryptography) e
[parâmetros PBKDF2 da OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html#pbkdf2).

A restauração exige confirmação, autentica todo o arquivo antes de ler as linhas
e só substitui os dados iniciais se não houver dados pessoais. O teste de destino
vazio ocorre dentro da mesma transação que valida a identidade, tabelas, tipos,
relações, datas, unidades e dados restaurados. As consultas usam tabelas e colunas
fixas e parâmetros vinculados. Nenhum SQL vem do arquivo. A operação recusa
treino ativo ou pausado. Uma falha durante a leitura ou gravação reverte a
transação. Uma nova versão do banco ou catálogo exige rever a compatibilidade
e o teste de restauração antes de publicar a atualização.

O Robolectric usa o provedor do JDK na JVM de testes para evitar a colisão do
Conscrypt simulado com a verificação dos JARs. O teste instrumentado usa o
provedor real do Android e dois bancos temporários em memória.

## ADR-0053 — Assinatura local e identificação da versão de teste (21/12/2026)

A versão de uso diário pode ser assinada fora do GitHub. O utilitário para
Windows cria uma chave PKCS12 fora do repositório, com senha gerada localmente
e protegida por DPAPI para o perfil atual. A pasta tem uma lista de acesso
restrita ao usuário. A senha é repassada ao processo filho pelo ambiente.
A geração valida o arquivo antes de publicar a pasta, sem substituir uma chave
existente. A cópia portátil requer uma nova senha escolhida pelo usuário.
O [guia local](LOCAL_RELEASE.md) descreve guarda e recuperação.

A assinatura verifica o pacote, o nome, a variante e a versão do APK.
O apksigner valida a assinatura antes da publicação do arquivo. A opção do
CI permanece independente. Nenhum upload de chave é necessário. Os nomes
de launcher FlowGym e FlowGym Teste distinguem bancos que podem coexistir.

## ADR-0054 — A `main` é o tronco; a linha paralela não mescla (28/12/2026)

O repositório bifurcou. Até o banco **v4**, mesclado pelo
[PR #2](https://github.com/thiagojosetj/flowgym/pull/2) em 30/11/2026, as duas linhas eram a mesma
coisa. Depois disso a `main` cresceu por 18 PRs vindos de branches `codex/*` e chegou à **v8**,
enquanto a branch `claude/determined-mccarthy-u3ttk4` seguiu sozinha até a **v9**, somando 67
commits, 518 arquivos e cerca de 76 mil linhas que nunca entraram no tronco. O último commit dela é
de 17/12/2026.

As duas linhas não são complementares: elas se contradizem. As versões **v5, v6, v7 e v8 existem dos
dois lados com esquemas diferentes**, cada uma com `identityHash` próprio. O Room guarda esse hash no
`room_master_table` e o confere ao abrir; com o mesmo número de versão ele **não roda migração
nenhuma**, encontra o hash diferente e lança exceção. Como não existe
`fallbackToDestructiveMigration` em lugar algum deste repositório — e isso está certo —, instalar um
APK da outra linha por cima de um banco existente **quebra o app ao abrir, e a única saída é
desinstalar**, perdendo o histórico. É o oposto do que o `PRODUCT_SPEC` exige.

Pior que a numeração: as mesmas funcionalidades foram desenhadas de formas incompatíveis. Em
`session_exercise`, a `main` guarda o snapshot da técnica em três colunas
(`exercise_technique_code`, `exercise_technique_id`, `exercise_technique_name`) e a branch guarda uma
referência única (`technique_id`). Em `achievement_definition`, uma tem `rule_params` e a outra
`exercise_id`. Um merge de teste em memória (`git merge-tree`) acusa **75 arquivos em conflito**, 23
deles em `data/` e 14 em `ui/`. Isso não se resolve escolhendo um lado: são decisões de modelagem
diferentes sobre o mesmo problema.

**A decisão do dono, em 28/12/2026: a `main` é o tronco.** Ela é a linha publicada — versão
0.9.1 (10), 20 PRs mesclados, assinatura local de release (ADR-0053), backup offline com restauração
transacional (ADR-0052) e, desde o PR #17, testes em **emulador real na API 35** exercitando as
migrações SQLite no CI. Nada disso se abre mão para absorver a outra linha.

Em consequência:

1. **A branch `claude/determined-mccarthy-u3ttk4` não será mesclada.** Ela não é apagada: fica como
   arquivo histórico e como fonte de resgate. Nenhum PR deve ser aberto a partir dela.
2. **As migrações v5 a v9 daquela branch estão descartadas.** O tronco mantém a sua própria v5..v8.
   Qualquer esquema novo continua a partir da **v9 da `main`**, com migração explícita e teste de
   migração, como sempre.
3. **Nenhum APK daquela branch pode ser instalado num aparelho que já rodou o tronco**, nem o
   contrário. A ADR-0044 já proíbe o CI de oferecer APK de branch não mesclada; esta ADR estende a
   proibição à instalação manual.
4. **As Fases 8, 9 e 10 (backend, sincronização e compartilhamento) voltam a ser não começadas no
   tronco.** Se o dono quiser backend, ele recomeça sobre a v8 da `main`, com ADR própria — o código
   da branch serve de referência de desenho, não de base para merge.
5. **O endurecimento do lado Android daquela branch deve ser resgatado**, commit a commit, naquilo
   que não toca em esquema: isolamento de usuário nas escritas de SQL, guardas de reenvio em
   ViewModel, consumo atômico de token de uso único e as guardas contra linha corrompida. Cada
   resgate é um PR próprio contra a `main`, com portão verde e mutação, não um merge em bloco. O que
   toca no backend evapora junto com o item 4.

O custo desta decisão é conhecido e aceito: perdem-se as migrações e o backend daquela linha. O custo
da alternativa — renumerar v5..v9 sobre a v8 e reconciliar os dois desenhos — era de semanas e crescia
a cada PR novo no tronco.

## ADR-0055 — Publicar APK assinado de cada main verificada (31/12/2026)

**Contexto.** O uso diário precisa de um endereço estável e de atualizações compatíveis com a versão 0.9.1 mesmo quando o PC está desligado. O responsável autorizou a guarda da chave existente e da senha como segredos do Actions exclusivamente neste repositório.

**Decisão.** Substituir a distribuição por artefato temporário da ADR-0044 por [GitHub Releases](ATUALIZACOES.md). A versão acompanha o primeiro pai da main. O portão de testes entrega um artefato sem assinatura. A assinatura usa o ambiente restrito à main num executor separado, sem checkout nem acesso de escrita. Só o executor de publicação tem permissão de escrita. Ele confere o certificado fixo, o pacote, a versão e o estado da main antes de publicar. O link também é testado depois da entrega.

**Por quê.** A identidade comum permite atualizar o pacote instalado. O código cresce mesmo com merges e reexecuções. A separação reduz a exposição da chave a ferramentas de build.

**Consequências.** As versões e seus resumos são públicos. É preciso revisar alterações de workflow, proteger o acesso à main e conservar a chave original. O procedimento local da ADR-0053 continua disponível. Uma entrega ultrapassada cede a vez à atual. Um erro mantém a versão já publicada disponível.

**Alternativas.** Assinar apenas no PC exigiria que ele estivesse ligado a cada entrega. Guardar chaves no repositório ou embutir credenciais no app exporia a identidade de assinatura.

## ADR-0056 — Atualização opcional com dados de treino locais (01/01/2027)

**Contexto.** A entrega da ADR-0055 oferece um link permanente. O titular autorizou o uso de internet exclusivamente para atualização do próprio app. Registrar, consultar e restaurar treinos continua independente da rede. Esta é a única exceção à regra anterior de ausência de chamadas de rede.

**Decisão.** Consultar a última versão pública em HTTPS por toque, ou após consentimento explícito para o agendamento. O cliente recebe apenas metadados públicos e um diretório privado de cache. Aceita o APK oficial com versão crescente, tamanho delimitado, URL prevista, um redirecionamento permitido e SHA-256 correspondente. Antes de submeter os bytes ao Android, o instalador também exige o pacote e certificado já instalados, ausência de permissões novas e a mesma identidade da ADR-0055. O pedido manual exige confirmação. Em segundo plano o instalador jamais abre telas sem um gesto.

**Por quê.** Os treinos e a atualização têm necessidades diferentes. A escolha de consultar não concede permissão para instalar. O agendamento, disponível a partir do Android 12, exige autorização de instalação e consentimento local separado. O Android pode adiar a entrega ou exigir confirmação. O navegador continua disponível no Android 9 ou posterior.

**Consequências.** A permissão de rede vale para o processo inteiro. O verificador do CI revisa as APIs de rede usadas, o manifesto, os arquivos de backup compilados e a lista de permissões do APK. A revisão humana continua necessária. Na consulta, o GitHub recebe dados normais da conexão, como o IP de origem, e o identificador genérico FlowGym. Nenhum conteúdo do treino ou identificador pessoal do app é transmitido. Cache, escolha automática e sessão de instalação ficam fora do backup e da transferência. A ativação em um aparelho não autoriza outro. A verificação final de treino e a criação da sessão de treino passam pela mesma fila de transações do Room.

**Alternativas.** Um atualizador genérico aceitaria fontes arbitrárias e ampliaria as permissões de instalação. Chaves de API embutidas no APK seriam públicas. A entrega usa exclusivamente recursos públicos do próprio repositório e o instalador do Android. Mudanças futuras no certificado, no esquema de versões, nos domínios ou no conjunto de permissões exigirão revisão de compatibilidade.

**Referências.** [JobService](https://developer.android.com/reference/android/app/job/JobService), [rede escolhida pelo Android](https://developer.android.com/reference/android/net/Network#openConnection(java.net.URL)), [regras de confirmação do instalador](https://developer.android.com/reference/android/content/pm/PackageInstaller.SessionParams#setRequireUserAction(int)).

## ADR-0057 — Duas posições vetoriais por exercício oficial (01/01/2027)

**Contexto.** LIB-05 pede duas posições do movimento. O catálogo tem 81 exercícios com instruções locais. O mapa muscular continua disponível na seleção de subgrupo.

**Decisão.** Representar cada posição com geometria própria em Java e renderizar os caminhos com o Canvas do Android. Os desenhos, os equipamentos e as legendas são originais deste projeto e seguem a licença MIT do repositório. Para a prancha e o superman há uma posição de preparação e outra de sustentação. Nos movimentos alternados, o par diferencia os lados. O título identifica as vistas de cima.

**Por quê.** O catálogo pode ser consultado sem conexão e sem manter centenas de arquivos de imagem. O par de posições compartilha escala e enquadramento. A tela prepara a geometria ao abrir o exercício. As legendas visíveis e o passo a passo fornecem a descrição textual para leitores de tela.

**Consequências.** O detalhe recebe o código estável já armazenado para exercícios oficiais. A associação ignora nomes e nunca se aplica a conteúdo pessoal. Um código sem desenho oculta a seção. A mudança preserva o esquema, as dependências e as permissões. A verificação automatizada cobre a associação, as duas legendas, o contraste, os limites e a distinção dos quadros. O alinhamento, a perspectiva e o equipamento exigem também revisão visual. Os desenhos são referências esquemáticas e não avaliam a técnica do usuário.

## ADR-0058 — Observar o treino em andamento no teste de atualização (02/01/2027)

**Contexto.** O teste do APK público chegou a zero de três séries no Android 15 e em seguida passou 35 segundos sem obter os identificadores dos campos. A tela atualiza o relógio a cada segundo. O [comando de captura do Android 15](https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/android-15.0.0_r1/cmds/uiautomator/cmds/uiautomator/src/com/android/commands/uiautomator/DumpCommand.java#L83) exige um segundo sem eventos de acessibilidade. O registro da falha não prova o motivo exato da ausência dos campos.

**Decisão.** Durante a sessão fictícia, consultar a janela ativa com [UiAutomation](https://developer.android.com/reference/android/app/UiAutomation#getRootInActiveWindow()) e conferir o estado esperado com prazo limitado. O executor compila o código de `tools/workout_probe` com o SDK, gera uma chave descartável e instala esse pacote de teste somente no emulador isolado do GitHub. A instrumentação aponta para o próprio pacote de teste. As telas fora da sessão continuam no percurso normal de automação.

**Por quê.** A confirmação precisa exercitar o aplicativo oficial, com sua assinatura original e o cronômetro funcionando. O observador devolve a estrutura da tela do FlowGym, os limites e o estado dos controles previstos e somente textos fixos do ensaio. Os toques continuam dependendo do pacote, da identidade de cada controle e da série correta.

**Consequências.** O pacote auxiliar não solicita permissões, não abre o banco e não compõe o APK distribuído. O executor de teste não tem a chave de publicação. Uma janela de outro aplicativo não fornece campos aceitos e a saída do observador não é impressa. Acompanhamos a atualização em uma instalação limpa, com dados fictícios. As verificações de aparelho permanecem abertas.

**Alternativas.** Repetir a espera por uma tela parada continua dependendo do ritmo do relógio. Um toque em coordenadas pré-definidas poderia preencher outra série. Substituir a chave do aplicativo ou gravar o treino por fora da interface invalidaria o ensaio dos APKs publicados.
