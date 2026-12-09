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
| 0039 | Release assinado via variáveis de ambiente e secrets | Aceita |
| 0040 | Imagens de músculo vetoriais geradas de fonte única | Aceita |
| 0041 | Exclusão lógica de sessão não fere a imutabilidade do histórico | Aceita |
| 0042 | Gráficos desenhados em `Canvas` sem biblioteca | Aceita |
| 0043 | Engine pura de rotinas, aderência e metas da Fase 6 no `:domain` | Aceita |
| 0044 | Agendamento de lembretes de rotina via WorkManager | Aceita |
| 0045 | Base do backend (Fase 8): Spring Boot 4.1, PostgreSQL/Flyway, JWT/Nimbus e contrato OpenAPI | Aceita |
| 0046 | Camada de rede Android, `AndroidKeyStore`, Room v9 e PostgreSQL V2 (Fase 9) | Aceita |
| 0047 | Compartilhamento imutável no backend V3, Room v9, deep links e QR puro sem biblioteca (Fase 10) | Aceita (parcialmente substituída pela ADR-0049) |
| 0048 | Prontidão operacional do backend: Docker multi-stage, `/s/{code}` HTML, `assetlinks.json` e rate limit em memória | Aceita (parcialmente substituída pela ADR-0049) |
| 0049 | Proxy confiável no rate limiter, remoção do domínio não possuído `flowgym.app` e endurecimento do `compose.yaml` | Aceita |
| 0050 | Exportação offline-first de dados do usuário em JSON e CSV via Storage Access Framework | Aceita |
| 0051 | Restauração offline-first de backup JSON via SAF com prévia e mesclagem não-destrutiva | Aceita |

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

---

### ADR-0044 — Agendamento de lembretes de rotina via WorkManager (`androidx.work:work-runtime`)
**Contexto:** a ROU-04 (`PRODUCT_SPEC` §4.6) exige notificação configurável ("Treino de hoje: Pull"
com liga/desliga, horário e antecedência em minutos) respeitando o cronograma já ajustado por
`SHIFT`/`SKIP`/`SUBSTITUTE` e sem acordar o usuário em dias de descanso ou quando a sessão planejada
do dia já foi concluída. A política pura já existe em `domain.routine.RoutineReminderPolicy`
(**ADR-0043**). Falta escolher o mecanismo de agendamento em segundo plano.
**Decisão:** adicionar `androidx.work:work-runtime:2.12.0` (`androidx.work:work-testing` apenas em
`testImplementation`, zero bytes no APK) e encadear um único `OneTimeWorkRequest` com
`ExistingWorkPolicy.REPLACE` calculado por `RoutineReminderPolicy.nextReminder(...)`, executado pelo
`RoutineReminderWorker`, que revalida no SQLite se o dia segue pendente antes de notificar e já
enfileira o lembrete do próximo dia de treino.
**Por quê:**
- **Sobrevive a reinício do processo e reboot do aparelho** via `JobScheduler` gerenciado pelo
  WorkManager sem exigir receptor `BOOT_COMPLETED` manual nem tabela extra de estado de alarme.
- **Dispensa permissão restrita `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM`:** o Google Play e a API
  34+ restringem alarmes exatos a despertadores e calendários; para um lembrete de treino diário com
  antecedência configurável, um trabalho adiado gerenciado pelo sistema é a API sancionada.
- **Um evento por vez, sem acordar em descanso:** ao contrário de `PeriodicWorkRequest`, que
  dispararia todo dia inclusive em descansos ou após pular o treino, um único `OneTimeWorkRequest`
  encadeado aponta exatamente para a próxima data elegível (`PENDING`/`UPCOMING`) e é recalculado ou
  cancelado em tempo real sempre que a rotina muda, ocorre um ajuste, ou uma sessão termina ou é
  excluída do histórico.
- **Revalidação na execução + respeito à permissão:** antes de emitir a notificação em
  `RoutineReminderNotifications`, o worker consulta o estado real no Room e exige `POST_NOTIFICATIONS`
  na API 33+, falhando silenciosamente sem derrubar o app se negada.
**Custo medido no APK release (R8):** `3.894.089` bytes (v6) → `4.134.856` bytes (v7 + WorkManager),
acréscimo real de **+240.767 bytes (~+235 KB)**. (`work-testing` fica fora do release.)
**Consequências:**
- Entra a primeira biblioteca nova desde a base inicial, exigindo manutenção contínua da versão em
  `gradle/libs.versions.toml` para manter zero achados de `GradleDependency`/`NewerVersionAvailable`.
- Testes em JVM com `WorkManagerTestInitHelper` e `TestWorkerBuilder` provam enfileiramento,
  cancelamento e filtragem de condição no `Worker`; **não** provam entrega real sob Doze Mode,
  restrições de bateria de fabricante ou reboot físico — pendência registrada em `docs/ROADMAP.md`.
**Alternativas descartadas:**
- **`AlarmManager` exato (`setExactAndAllowWhileIdle`):** bloqueado pela política de
  `SCHEDULE_EXACT_ALARM` para apps fora de alarme/calendário na API 34+ e já rejeitado em
  `AndroidManifest.xml`.
- **`AlarmManager` inexato + `BroadcastReceiver` de `BOOT_COMPLETED`:** obrigaria manter lógica
  própria de reagendamento pós-boot, tratamento de fusos e filas que o WorkManager já entrega testado.
- **`JobScheduler` direto:** perde compatibilidade uniforme e reexecução encadeada sem ganhar nada em
  tamanho que compense manter código de agendamento de plataforma à mão.
- **`PeriodicWorkRequest` diário:** acordaria o app em dias de descanso e após treinos já feitos ou
  pulados, além de ignorar antecedência variável sem nova camada de filtro.

---

### ADR-0045 — Base do backend (Fase 8): Spring Boot 4.1, Flyway/PostgreSQL, OAuth2 Resource Server e contrato OpenAPI
**Contexto:** a Fase 8 inicia o módulo `/backend` (Java 21 + Maven, ADR-0021) e o contrato REST em
`/api/openapi.yaml` para contas de usuário (cadastro por e-mail/senha, verificação de e-mail,
recuperação de senha, login Google, tokens de acesso + rotação de refresh tokens). O app Android
segue 100% offline-first sem chamadas de rede até a Fase 9.
**Decisão:** estruturar `/backend` como monólito modular em **Spring Boot 4.1.3** + **Flyway** sobre
**PostgreSQL 17** (`hibernate.ddl-auto: validate`), usando `spring-boot-starter-security-oauth2-resource-server`
(Nimbus JOSE/JWT) tanto para assinar/validar access tokens **HS256** quanto para validar ID tokens
**RS256** do Google contra o JWK Set oficial, acoplado a refresh tokens opacos de 256 bits
armazenados apenas como hash SHA-256 com revogação da família em transação `REQUIRES_NEW`, envio de
e-mails abstraído por `EmailDispatcher` (implementação padrão `LoggingEmailDispatcher` sem vazar
tokens nem endereços em log) e validação contínua de `/api/openapi.yaml` via `springdoc-openapi` +
`OpenApiContractTest`.
**Por quê:**
- **Sem biblioteca JWT de terceiros nem SDK pesado do Google:** o módulo oficial do Spring Security
  já traz Nimbus completo (`JwtEncoder`, `JwtDecoder` HS256 e `NimbusJwtDecoder.withJwkSetUri`
  RS256 com cache de chaves e validação de `iss`/`aud`/`exp`), reduzindo superfície de dependências.
- **Revogação de família em `Propagation.REQUIRES_NEW` (`RefreshTokenRevocationService`):** quando
  `AuthService.refresh` detecta reuso de um refresh token já revogado/rotacionado ou expirado e lança
  `DomainException` (401), a transação externa sofre rollback pelo Spring; delegar a revogação a um
  serviço `REQUIRES_NEW` garante que a família inteira seja persistida como revogada no PostgreSQL.
- **Anti-enumeração e limites explícitos de senha:** `EmailAddress` normaliza em `Locale.ROOT`;
  `PasswordPolicy` exige `8` caracteres e no máximo `72` bytes UTF-8 (evitando truncamento silencioso
  do BCrypt); `login` executa verificação dummy com `PasswordEncoder` quando o usuário não existe; e
  `requestPasswordReset` responde `204` tanto para contas existentes quanto inexistentes.
- **Contrato testado como código:** `OpenApiContractTest` falha no CI se qualquer endpoint, schema
  ou código HTTP mudar em Java sem atualizar `api/openapi.yaml`. Swagger UI vem desativado por
  padrão (`SWAGGER_UI_ENABLED: false`), expondo apenas `/v3/api-docs` e `/actuator/health`.
**Consequências:**
- O CI passa a rodar um job `backend` independente (`./mvnw --batch-mode verify`) usando Docker
  real via Testcontainers (`postgres:17-alpine`), sem tocar no job Android.
- Envio real de e-mail SMTP/transacional fica desacoplado atrás de `EmailDispatcher`, pronto para
  ganhar implementação de produção quando houver provedor configurado via variáveis de ambiente.
**Alternativas descartadas:**
- **Biblioteca `jjwt` + `google-api-client`:** duplicaria parsers JWT que já existem no Spring
  Security OAuth2 Resource Server e puxaria dependências transitivas extras sem ganho funcional.
- **H2 em memória nos testes do backend:** não valida SQL específico do PostgreSQL (`uuid`,
  `timestamptz`, índices parciais `WHERE deleted_at IS NULL`, constraints `CHECK`).
- **Refresh token como JWT stateless:** impede revogação imediata no logout/reset de senha e
  detecção de roubo/reuso por família.
- **Escrever `openapi.yaml` à mão separado dos controllers:** diverge facilmente do código e perde a
  revisão atômica por diff.

---

### ADR-0046 — Camada de rede do Android, armazenamento seguro de tokens, banco local v9 e modelo PostgreSQL V2 (Fase 9)
**Contexto:** a Fase 9 conecta o app Android à API REST criada na Fase 8 (`docs/SYNC.md`) mantendo o
princípio offline-first (`AGENTS.md` §2 e §12: o repositório é público e nenhum segredo ou dado de
treino pode vazar). O `:app` precisa realizar chamadas HTTP autenticadas para conta, sync
(`push`/`pull`) e catálogo, persistir access/refresh tokens com segurança fora de backups em claro,
armazenar cursores e conflitos de sincronização no Room (**v8 → v9**) e sincronizar com um modelo
PostgreSQL versionado pelo Flyway (**V2**).
**Decisão:**
1. **Cliente HTTP nativo (`HttpURLConnection` + `org.json`):** encapsular a comunicação REST em
   `data/remote/` atrás de `HttpTransport` e `FlowGymApiClient` usando apenas `java.net.HttpURLConnection`
   e `org.json` (já utilizado pelo `CatalogSeeder`), com `network_security_config.xml` bloqueando
   tráfego cleartext (`cleartextTrafficPermitted="false"`) fora de `debug-overrides` e recusa explícita
   de `http://` em builds release dentro do cliente.
2. **Armazenamento seguro de tokens via Android Keystore (`SecureTokenStore`):** cifrar a sessão
   autenticada (`accessToken`, `refreshToken`, `userId`, metadados) com chave simétrica **AES-256-GCM**
   no `AndroidKeyStore` (`KeyGenParameterSpec`, IV aleatório de 12 bytes e tag de 128 bits), gravando
   em `Context.getNoBackupFilesDir()` com exclusão explícita em `backup_rules.xml` e
   `data_extraction_rules.xml`. Uma interface `CipherBox` permite testar o fluxo de criptografia e
   persistência em JVM/Robolectric sem hardware Keystore.
3. **Migração Room `v8 → v9`:** adicionar `sync_state` (`scope`, `cursor`, `last_success_at`,
   `updated_at`) e `sync_conflict` (`id`, `owner_user_id`, `entity_type`, `entity_id`, `strategy`,
   `local_payload`, `server_version`, `summary`, `created_at`, `resolved_at`), além da coluna
   `sync_status TEXT NOT NULL DEFAULT 'PENDING'` nas três tabelas *append-only* (`routine_adjustment`,
   `personal_record`, `user_achievement`) para rastrear eventos já enviados por união.
4. **Modelo PostgreSQL Flyway `V2`:** criar `catalog_release` (catálogo autoritativo v3 somente
   leitura via `GET /api/v1/catalog`), `sync_aggregate` (`JSONB` + `server_version BIGINT` + `deleted_at`
   para retenção de tombstones por 90 dias), `sync_event` (*append-only* por união idempotente de UUID),
   `change_log` (`seq BIGSERIAL` monotônico por usuário) e `sync_user_retention` (`min_valid_cursor`
   para detectar cursors expirados e exigir ressincronização completa).
**Por quê:**
- **Zero dependências novas de rede e ~0 KB no APK release:** `HttpURLConnection` + `org.json` evitam
  adicionar Retrofit/OkHttp/Moshi/Gson, eliminam regras extras de reflexão no R8 e não criam novos
  alvos recorrentes de `GradleDependency`/`NewerVersionAvailable` no lint para apenas ~12 endpoints.
- **Keystore AES-GCM direto em vez de `EncryptedSharedPreferences`:** a biblioteca
  `androidx.security:security-crypto` foi depreciada pelo Google e exige dependência/tink extra;
  AES-256-GCM com `AndroidKeyStore` já é nativo desde a API 23 (`minSdk 28`).
- **`sync_aggregate` em `JSONB` no PostgreSQL:** preserva exatamente os agregados definidos em
  `SYNC.md` §3 (raiz + filhos com seus UUIDs) como unidades atômicas de versão otimista (`baseVersion`),
  sem risco de aplicar metade de uma edição e permitindo evolução aditiva de campos sem migrar dezenas
  de colunas em sincronia com cada tabela SQLite.
- **`sync_status` nas tabelas de eventos:** garante que eventos *append-only* já aceitos pelo servidor
  não sejam reenviados em toda execução do `SyncWorker`, mantendo o push enxuto sem perder a união
  idempotente no servidor.
**Consequências:**
- O `:app` passa a declarar `android.permission.INTERNET` mantendo 100% do registro de treinos,
  rotinas, medições e biblioteca funcional sem conta nem rede.
- Em dispositivo físico, a migração `v8 → v9` (e o disparo de `AndroidKeyStore` + `WorkManager` com
  `NetworkType.CONNECTED`) segue pendente de validação via `MigrationOnDeviceTest` atualizado e roteiro
  em `docs/DEVICE_TESTING.md`.
- **Custo medido no APK release (R8) ao fechar a Fase 9:** `app-release-unsigned.apk` com **4.469.029 bytes** (~4,26 MiB), mantendo `io.github.thiagojosetj.gym.service.SyncWorker` sem ofuscação em `app/build/outputs/mapping/release/mapping.txt`.
- *Detalhe de serialização interna no `SecureTokenStore`:* o envelope AES-256-GCM serializa os 8 campos da `AuthSession` em formato binário `DataOutputStream`/`DataInputStream` (UTF-8) para que testes JVM puros (`SecureTokenStoreTest`) exercitem a criptografia AES-256-GCM real sem stubs do `org.json` do `android.jar`, enquanto `FlowGymApiClient` e `SyncAggregateCodec` usam `org.json`.
**Alternativas descartadas:**
- **Retrofit + OkHttp + Moshi/Gson:** aumentaria o APK release, adicionaria geração/reflexão para R8
  manter e traria dependências transitivas frequentes no lint para um contrato REST enxuto.
- **`androidx.security:security-crypto` (`EncryptedSharedPreferences`):** depreciada oficialmente,
  sem ganho sobre `AndroidKeyStore` AES-GCM direto em `noBackupFilesDir`.
- **Espelhar todas as ~25 tabelas Room em entidades JPA separadas no V2:** multiplicaria pontos de
  divergência entre esquema local e remoto e quebraria a atomicidade de agregado exigida por `SYNC.md` §3.

---

### ADR-0047 — Compartilhamento de treinos e rotinas: Flyway V3, Room v9, deep links e QR Code puro sem biblioteca (Fase 10)
**Contexto:** a Fase 10 (`PRODUCT_SPEC` §14 + Q4) exige publicar treinos e rotinas por link, código curto, deep link e QR Code com token aleatório, revogação pelo autor, expiração opcional, pré-visualização e importação como **cópia independente** sem vazar histórico, sessões, peso corporal, bioimpedância ou PII, e mantendo `AGENTS.md` §2 (sem adicionar dependências sem justificativa de custo/alternativas) e a cadeia local Room v9 sem migração desnecessária.
**Decisão:**
1. **Backend — Flyway `V3__create_sharing_tables.sql` (`share_link`):**
   - Armazenar snapshots estruturais imutáveis *whitelisted* em `JSONB` para `WORKOUT_TEMPLATE` ou `ROUTINE`, vinculados ao autor (`owner_user_id`), com `share_code` único de 8 caracteres sem ambiguidade (`ABCDEFGHJKMNPQRSTUVWXYZ23456789` — sem `0, 1, I, L, O`), `share_token` opaco de 256 bits (Base64URL), `include_planned_weights` (`false` por padrão), `include_notes` (`false` por padrão), `expires_at` opcional e `revoked_at` para revogação imediata.
   - Endpoints REST `/api/v1/shares`: criação (`POST`, autenticado), listagem do autor (`GET`, autenticado), resolução pública (`GET /api/v1/shares/{codeOrToken}` permitindo acesso anônimo e autenticado, retornando `404` se inexistente e `410 Gone` se revogado ou expirado) e revogação pelo autor (`DELETE /api/v1/shares/{id}`, `404` para outro usuário).
   - Sanitização em defesa em profundidade: DTOs tipados no controller rejeitam qualquer campo fora da lista branca (sem sessões, histórico ou PII) e o servidor zera cargas planejadas e observações quando os respectivos flags são `false`.
2. **Android — Manter o banco Room na versão 9 (sem migração v10):**
   - Importar grava diretamente nos agregados existentes: `workout_template` (com `origin = TemplateOrigin.IMPORTED`, `origin_template_id`, novos UUIDs e `SyncStatus.PENDING`), `template_exercise`, `template_exercise_group`, `template_set`, `routine` (`is_active = false`, `SyncStatus.PENDING`), `routine_slot` e, quando um exercício não existe no catálogo local por `code`, um novo exercício personalizado (`exercise` + `exercise_muscle` + `exercise_equipment` conforme LIB-06).
   - A gestão de links publicados (listar/revogar) consulta o servidor sob demanda, evitando duplicar estado remoto em cache local que ficaria defasado offline.
3. **Android — QR Code em Java puro (`:domain`) + `Canvas` (`QrCodeView`) e Deep Links sem permissão de câmera:**
   - Implementar encoder ISO/IEC 18004 puro no `:domain` (`QrCodeMatrix`: modo Byte UTF-8, correção de erros nível M, versões 1..10 até 213 bytes, Reed-Solomon em GF(256), 8 máscaras e BCH(15,5)) desenhado em `Canvas` por `QrCodeView` (mesma filosofia do `SessionChartView` da ADR-0042, **0 dependências novas** e alto contraste preto-no-branco independente do tema).
   - Receber deep links no `AndroidManifest.xml` (`MainActivity`, `launchMode="singleTop"`) via `ACTION_VIEW` para URI customizada (`flowgym://share/...`) e HTTPS (`https://flowgym.app/s/...`), complementados por digitação/colagem de código ou link dentro do app.
   - *Nota sobre `autoVerify`:* o filtro HTTPS declara `https://flowgym.app/s/` com `android:autoVerify="false"` explícito (sem acionar `AppLinkWarning` nem desabilitar regras de lint) até haver domínio em produção servindo `/.well-known/assetlinks.json`.
**Por quê:**
- **Snapshot imutável separado de `sync_aggregate`:** editar, arquivar ou apagar o treino original depois de publicar não quebra nem altera links já compartilhados, e isola completamente a área pública de qualquer tabela privada de usuário ou histórico.
- **Zero dependências externas no APK:** evita `com.google.zxing:core` ou scanners com `CameraX`/ML Kit, mantém o APK release enxuto e evita novas regras de lint `GradleDependency`/`NewerVersionAvailable`, além de respeitar o princípio de privilégio mínimo ao não pedir `android.permission.CAMERA` (câmera nativa/Google Lens do sistema já dispara o deep link).
- **Manter Room v9:** toda a estrutura de importação já foi prevista na modelagem desde a v1 (`TemplateOrigin.IMPORTED` e `origin_template_id`), evitando criar e validar uma v10 apenas para cache transitório de URLs.
**Consequências:**
- O usuário pode importar treinos e rotinas por código ou link **sem estar logado** (offline-first: o único requisito de rede é baixar o snapshot no momento da importação; a publicação e revogação exigem conta autenticada para atribuir autoria).
- O APK ganha custo mínimo medido ao fechar a Fase 10: release APK `4.544.890 bytes` (**`+75.861 bytes`**, ≈ `+74 KB` sobre o release pré-Fase 10 de `4.469.029 bytes`), com `SharePublishSheet`, `ShareImportFragment`, `ShareImportViewModel`, `QrCodeView`, `ShareRepository` e `QrCodeMatrix` retidos no `mapping.txt` do R8.
- Pendente de validação em aparelho físico (`docs/ROADMAP.md` e `docs/DEVICE_TESTING.md`): abertura real de deep link pelo sistema/leitor QR externo, contraste/tamanho legível do `QrCodeView` em tela real, e fluxo completo contra servidor HTTPS.
**Alternativas descartadas:**
- **Adicionar `com.google.zxing:core` (~550 KB) ou ML Kit/CameraX (vários MB + permissão `CAMERA`):** peso e superfície de permissões desnecessários quando um encoder QR v1..10 em Java puro tem ~350 linhas sem dependência e o sistema já lê QR nativamente para abrir URLs.
- **Compartilhar apontando para `sync_aggregate` do autor:** acoplaria o link às edições futuras do autor, exigiria controle de acesso complexo sobre dados privados e quebraria a imutabilidade exigida pela §14.
- **Criar tabela local `shared_link` (Room v10):** acrescentaria migração, DAO e sincronização para estado que pertence ao servidor e precisa refletir revogações em tempo real.

---

### ADR-0048 — Prontidão operacional do backend: containerização multi-stage, `/s/{code}` HTML, App Links e rate limiting em memória
**Contexto:** com as APIs das Fases 8–10 implementadas e testadas via Testcontainers, o próximo passo para validar o fluxo real no aparelho (`docs/DEVICE_TESTING.md` §4.8–§4.9) e preparar deploy é subir `api + postgres` com um único comando, atender navegadores que abrem links compartilhados (`https://flowgym.app/s/{code}`), preparar a verificação de Android App Links (`/.well-known/assetlinks.json`) e proteger os endpoints públicos (`/api/v1/auth/*`, `GET /api/v1/shares/{codeOrToken}` e `GET /s/{code}`) contra abuso sem adicionar novas dependências pesadas (`AGENTS.md` §2).
**Decisão:**
1. **Containerização multi-stage e `compose.yaml` completo (`backend/Dockerfile`, `backend/.dockerignore`, `backend/compose.yaml`):** compilar em `eclipse-temurin:21-jdk-alpine` e executar o jar em `eclipse-temurin:21-jre-alpine` com usuário não-root (`flowgym`) e `HEALTHCHECK` em `/actuator/health`, orquestrado com `postgres:17-alpine` (`service_healthy`) exigindo `AUTH_JWT_SECRET` explícito sem fallback inseguro.
2. **Página HTML pública `GET /s/{code}` e Digital Asset Links `GET /.well-known/assetlinks.json`:** `PublicSharePageController` (`@Hidden` no OpenAPI) reutiliza `SharingService.resolveShare(code)`, escapa todos os campos dinâmicos com `HtmlUtils.htmlEscape`, aplica `Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer` e `Cache-Control: no-store`, exibe apenas o código formatado (`XXXX-XXXX`), resumo estrutural, transparência de cargas/notas e botão `flowgym://share/{code}` (retornando HTML `404` / `410 Gone` sem vazar token opaco). `WellKnownController` (`@Hidden`) lê `APP_LINKS_ANDROID_PACKAGE` e `APP_LINKS_ANDROID_SHA256_FINGERPRINTS` validados por regex SHA-256 (`[]` quando vazio).
3. **Rate limiting leve em memória (`shared.ratelimit`):** `PublicRateLimiter` implementa janela deslizante exata por `(escopo, clientIp)` usando `Clock` injetado e teto de `10.000` entradas com evicção automática (padrão: `20 req/60s` em `POST /api/v1/auth/*` e `60 req/60s` em `GET /api/v1/shares/{codeOrToken}` e `GET /s/{code}`). `PublicEndpointRateLimitFilter` roda dentro do `SecurityFilterChain` antes do `BearerTokenAuthenticationFilter`, ignora `X-Forwarded-For` por padrão (`RATE_LIMIT_TRUST_FORWARDED_FOR=false`) contra spoofing e responde `429 Too Many Requests` com `Retry-After` e `ProblemDetail` (`RATE_LIMIT_EXCEEDED`) na API ou HTML na rota `/s/{code}`.
**Por quê:**
- **Zero dependências novas (`pom.xml` intacto):** Bucket4j ou Redis aumentariam superfície operacional e complexidade de deploy para uma única instância Spring Boot; o limitador em memória com `Clock` é determinístico, testável na JVM/Testcontainers e suficiente para uma instância.
- **Não anotar o filtro com `@Component`:** registrá-lo apenas no `SecurityFilterChain` evita execução duplicada pelo container Servlet fora da cadeia de segurança.
- **Anti-spoofing seguro por padrão:** confiar cegamente em `X-Forwarded-For` permitiria burlar o limite trocando o cabeçalho; o suporte só liga explicitamente atrás de proxy reverso confiável.
**Consequências:**
- Subir o ambiente local para testes com aparelho resume-se a configurar `backend/.env` (a partir de `.env.example`) e executar `docker compose up --build -d` em `backend/`.
- Rate limiting é por processo (em memória): caso o backend escale horizontalmente para múltiplas réplicas no futuro, o armazenamento dos contadores deverá migrar para Redis ou gateway de borda.
- O contrato REST em `api/openapi.yaml` permanece inalterado (rotas HTML/`.well-known` ficam marcadas com `@Hidden`).
**Alternativas descartadas:**
- **Bucket4j + Redis:** dependência extra e serviço adicional no `compose.yaml` sem demanda multi-instância neste momento.
- **Template engine (Thymeleaf) para `/s/{code}`:** puxaria mais uma dependência só para uma página estática simples com 4 campos escapados via `HtmlUtils.htmlEscape`.
- **Deixar `/s/{code}` apenas no domínio Android sem resposta HTTP:** abrir o link em desktop, WhatsApp Web ou celular sem o app instalado cairia em `404` sem orientação.

---

### ADR-0049 — Proxy confiável no rate limiter, remoção do domínio não possuído `flowgym.app` e endurecimento do `compose.yaml`
**Contexto:** a revisão adversarial de 05/12/2026 (`REVISAO_PENDENTE.md`) apontou três riscos operacionais e de privacidade nas decisões da ADR-0047 e da ADR-0048:
1. A chave binária `RATE_LIMIT_TRUST_FORWARDED_FOR` (`false` ou `true`) não tinha valor seguro: com `false`, qualquer deploy atrás de proxy reverso concentrava a internet inteira num único balde de IP (`getRemoteAddr()` do proxy); com `true`, confiava no primeiro item de `X-Forwarded-For` enviado pelo cliente, permitindo burlar o limite a cada chamada.
2. O domínio `flowgym.app` não pertence ao dono do repositório. Mantê-lo como fallback de `SHARING_PUBLIC_BASE_URL`, em `FlowGymApiClient.DEFAULT_BASE_URL`, em `ShareLinkParser.DEFAULT_PUBLIC_BASE_URL` e num `<intent-filter android:autoVerify="false">` no `AndroidManifest.xml` faria links gerados sem variável configurada apontarem para um domínio de terceiro carregando o código de compartilhamento.
3. O `backend/compose.yaml` publicava a porta `5432` do PostgreSQL na máquina host com senha padrão `flowgym`, expondo o banco caso o arquivo fosse usado em servidor sem override.

**Decisão:**
1. **Política de proxy confiável no rate limiter (`ClientIpResolver`):** substituir `flowgym.rate-limit.trust-forwarded-for` por `flowgym.rate-limit.trusted-proxies` (`RATE_LIMIT_TRUSTED_PROXIES`, lista de IPs literais ou CIDRs IPv4/IPv6, vazia por padrão). Quando `trustedProxies` está vazia ou o par imediato (`request.getRemoteAddr()`) não casa com nenhum CIDR confiável, `X-Forwarded-For` é totalmente ignorado; quando o par é confiável, a lista de cabeçalhos `X-Forwarded-For` é percorrida **da direita para a esquerda**, parando no primeiro IP literal válido que não seja proxy confiável (com *fail-closed* para o último salto válido caso haja entrada malformada, e sem consultas DNS).
2. **`SHARING_PUBLIC_BASE_URL` obrigatória e remoção de `flowgym.app`:** remover o fallback de `application.yml` (`public-base-url: ${SHARING_PUBLIC_BASE_URL}`) e torná-la obrigatória no `backend/compose.yaml` (`:?`, igual a `AUTH_JWT_SECRET`). Trocar os placeholders/fallbacks em código e exemplos (`ShareLinkParser.DEFAULT_PUBLIC_BASE_URL`, `FlowGymApiClient.DEFAULT_BASE_URL`, `backend/.env.example`, `sheet_share_publish.xml` e testes) por domínios reservados RFC 2606 / `.local` (`https://flowgym.example`, `https://api.flowgym.local`). Remover o `<intent-filter android:autoVerify="false">` para `https://flowgym.app/s/` do `AndroidManifest.xml` (mantendo apenas `flowgym://share/...`) e registrar Android App Links (`domain` + `APP_LINKS_ANDROID_SHA256_FINGERPRINTS` + `autoVerify="true"`) como pendência explícita no `docs/ROADMAP.md`.
3. **Endurecimento do `backend/compose.yaml`:** remover `ports: - "5432:5432"` do serviço `postgres` (o serviço `api` acessa `postgres:5432` pela rede interna do Compose) e tornar `POSTGRES_PASSWORD` obrigatória via `:?` tanto no `postgres` quanto na `api`, documentando no `backend/README.md` o uso opcional de `compose.override.yaml` local quando o host precisar de acesso direto.

**Por quê:**
- **Caminhar `X-Forwarded-For` da direita para a esquerda a partir de pares confiáveis** é a única forma segura sem dependência extra: cabeçalhos forjados à esquerda nunca são alcançados, e o backend continua sem depender de Redis ou bibliotecas extras (`AGENTS.md` §2).
- **Exigir `SHARING_PUBLIC_BASE_URL` sem fallback** impede em tempo de inicialização que links públicos sejam emitidos apontando para um domínio externo que o projeto não controla.
- **Remover a porta `5432` publicada e exigir senha no Compose** elimina exposição acidental de banco em VPS com senha padrão.

**Consequências:**
- Subir o backend em qualquer ambiente agora requer definir `POSTGRES_PASSWORD`, `AUTH_JWT_SECRET` e `SHARING_PUBLIC_BASE_URL` (via `.env` ou variáveis de ambiente).
- Links compartilhados abertos fora do app ainda dependem do esquema `flowgym://share/{code}` ou colagem manual até que o projeto adquira domínio próprio, configure `SHARING_PUBLIC_BASE_URL` / `APP_LINKS_ANDROID_SHA256_FINGERPRINTS` e reintroduza o filtro HTTPS com `android:autoVerify="true"`.
- Parcialmente substitui as decisões correspondentes das **ADR-0047** (filtro HTTPS `flowgym.app`) e **ADR-0048** (`RATE_LIMIT_TRUST_FORWARDED_FOR` e `compose.yaml` com porta `5432` aberta e fallback em `SHARING_PUBLIC_BASE_URL`).

**Alternativas descartadas:**
- **Configurar `ForwardedHeaderFilter` do Spring com contagem fixa de saltos:** exige aceitar cabeçalhos `Forwarded` e reescreve URI/host globalmente em toda requisição MVC, com maior acoplamento do que isolar a resolução apenas no filtro de rate limit por lista explícita de CIDRs confiáveis.
- **Definir `https://flowgym.example` como fallback silencioso em `application.yml`:** permitiria subir o servidor gerando links quebrados para `flowgym.example` em produção sem erro explícito de configuração.
- **Manter `<intent-filter android:autoVerify="false">` apontando para `flowgym.app`:** registraria no manifesto do app um domínio pertencente a terceiros.

---

### ADR-0050 — Exportação offline-first de dados do usuário em JSON e CSV via Storage Access Framework
**Contexto:** os dados de treino pertencem ao usuário (`PRODUCT_SPEC` §2) e precisam poder sair do aparelho em formato legível sem exigir conta no servidor, sem novas permissões de armazenamento (`WRITE_EXTERNAL_STORAGE`) e sem adicionar bibliotecas de JSON/CSV ao APK (`AGENTS.md` §2).
**Decisão:**
1. **Regras puras no `:domain` (`domain.export`, compatível com API 28+):**
   - `UserDataExport` define um snapshot imutável (versão de esquema `1`) com preferências, exercícios personalizados, treinos salvos, sessões **apenas `COMPLETED`** e não excluídas (excluindo `ACTIVE` e `DISCARDED`), medições corporais/bioimpedância, recordes pessoais, rotinas com ajustes, metas e conquistas desbloqueadas — **nunca** incluindo tokens, senhas ou credenciais de `SecureTokenStore`.
   - `UserDataJsonExporter` gera backup completo legível em JSON RFC 8259 sem dependências externas, mantendo cargas em gramas (`weightGrams`) e explicitando unidades (`grams`, `seconds`, `epoch_ms_utc`).
   - `WorkoutHistoryCsvExporter` gera histórico de séries em CSV RFC 4180 preservando `weight_g` exato ao lado da exibição na unidade escolhida (`kg`/`lb`), numerando etapas de drop-set (`drop_stage`) e neutralizando prefixos de injeção de fórmula (`=`, `+`, `-`, `@`, `\t`, `\r`) com apóstrofo antes do escape.
2. **Persistência e UI no `:app` (Room mantido na v9, sem migração):**
   - `ExportRepository` (`AppContainer.export`) lê todas as tabelas do usuário atual dentro de uma **única** transação (`runInTransaction`) para garantir consistência pontual entre seções e executa serialização/escrita em `executors.diskIO()`.
   - `SettingsFragment` expõe a seção **"Seus dados"** com aviso explícito de privacidade (arquivos exportados não são criptografados) e usa `ActivityResultContracts.CreateDocument` (`application/json` e `text/csv`), evitando permissões amplas de armazenamento.
**Por quê:**
- **Transação única no repositório** impede que uma escrita concorrente deixe a lista de sessões e a lista de recordes em instantes diferentes do banco.
- **Serializadores próprios em Java puro** evitam dependências novas (como Gson/OpenCSV) e rodam testes rápidos em JVM pura sob `DomainApiCompatibilityTest`.
- **Storage Access Framework (`CreateDocument`)** delega ao usuário exatamente onde salvar o arquivo (armazenamento local, Drive, etc.) com zero permissões novas no manifesto.
**Consequências:**
- O usuário pode exportar seus dados a qualquer momento, 100% offline.
- Os arquivos exportados saem em texto claro; por isso a tela exibe o aviso explícito antes dos botões.
- Restauração/importação de backup JSON completo fica como evolução futura separada (exigiria reconciliação de UUIDs/catálogo).
- **Alternativas descartadas:**
  - **Adicionar Gson/Moshi + OpenCSV:** aumentaria o APK e traria regras de reflexão no R8 para um formato fechado cujo código em Java puro tem ~350 linhas testáveis sem Android.
  - **Gravar em `Downloads` com permissão de armazenamento:** exigiria permissões sensíveis e tratamento diferente por API level.

---

### ADR-0051 — Restauração offline-first de backup JSON via Storage Access Framework com mesclagem não-destrutiva
**Contexto:** a ADR-0050 entregou a exportação legível em JSON, mas exportar sem oferecer restauração deixava o ciclo de portabilidade incompleto para trocas de aparelho sem conta no servidor ou recuperações locais após desinstalação. Fazer isso sem migração de banco (Room mantido em **v9**), sem bibliotecas extras de JSON e sem sobrescrever treinos ou configurações já criados no aparelho exigia regras explícitas de parsing e conciliação.
**Decisão:**
1. **Parser estrito em `:domain` (`UserDataJsonParser`, `BackupParseException`, `BackupImportReport`, compatível com API 28+):**
   - Implementa leitura *recursive-descent* RFC 8259 sem dependências externas, com limite explícito de tamanho (`16 MiB` UTF-8), profundidade máxima de aninhamento (`32`), verificação obrigatória de `schemaVersion == 1`, rejeição de tokens extras ou enums inválidos e reconstrução integral do `UserDataExport` (inclusive escapes Unicode e cadeias de drop-set).
2. **Inspeção prévia + mesclagem transacional não-destrutiva em `ExportRepository` (Room v9):**
   - `inspectJsonBackup` valida e sumariza o arquivo em memória antes de qualquer escrita em disco.
   - `SettingsFragment` (`ActivityResultContracts.OpenDocument`) exibe um diálogo de prévia com a data e as contagens de treinos/sessões/medições/rotinas/exercícios, exigindo confirmação explícita do usuário antes de chamar `importJsonBackup`.
   - `importBackupSync` executa em **única transação** (`runInTransaction`) na conta local ativa:
     - **Nunca sobrescreve** registros locais com o mesmo ID (`skippedExisting` contabilizado).
     - Mantém a rotina ativa e a meta ativa atuais se já existirem localmente (`isActive = false` para as importadas), evitando duas rotinas ou metas ativas simultâneas.
     - Reconstitui a hierarquia pai/filho de drop-sets (`set_log.parent_set_id`) usando `setNumber` + `dropStage`.
     - Semente definições corporais (`BodyMetricDefinitionEntity.allBundled()`) sob demanda antes de vincular valores de bioimpedância e contabiliza códigos de catálogo desconhecidos ou referências ausentes em `skippedUnresolved` sem abortar o restante do backup válido.
     - Marca todos os itens importados como `SyncStatus.PENDING` para participarem normalmente de um sync futuro se o usuário vier a entrar em uma conta.
**Por quê:**
- **Mesclagem não-destrutiva por padrão** é segura mesmo se o usuário importar o próprio backup duas vezes ou importar após já ter começado novos treinos no aparelho destino.
- **Prévia obrigatória em duas etapas (`inspect` → diálogo → `import`)** cumpre a regra de transparência do projeto: nada modifica o banco antes de a pessoa confirmar o que será mesclado.
- **Parser puro no `:domain`** evita acoplar a leitura a `org.json` no `:domain` ou adicionar Gson/Jackson ao `:app`, permanecendo coberto por `DomainApiCompatibilityTest`.
**Consequências:**
- O backup JSON passa a fechar o ciclo completo de portabilidade offline sem conta no servidor e sem alterar o esquema do Room (v9).
- Como não há sobrescrita automática, caso o usuário queira substituir uma preferência local existente (ex.: `weight_unit`), ela deve ser ajustada manualmente em Configurações.
**Alternativas descartadas:**
- **Sobrescrever (`REPLACE`) tudo no import:** arriscaria apagar alterações locais recentes ou quebrar chaves estrangeiras entre sessões e templates editados no destino.
- **Usar `org.json` diretamente no `:app` sem camada no `:domain`:** impediria testar o parser e os limites de schema/profundidade na JVM pura do `:domain`.
