# Arquitetura

Este documento descreve **como** o sistema é organizado e **por quê**. Decisões pontuais e
controversas ficam registradas em [DECISIONS.md](DECISIONS.md) (ADRs). O modelo de dados está em
[DATABASE.md](DATABASE.md) e a sincronização em [SYNC.md](SYNC.md).

## 1. Visão do sistema

```mermaid
flowchart LR
    subgraph Android["Android (Java) — Fases 0–7"]
        UI[UI: Activities/Fragments + XML] --> VM[ViewModels]
        VM --> REPO[Repositories]
        REPO --> ROOM[(Room / SQLite)]
        VM -.regras puras.-> DOMAIN[[módulo :domain<br/>Java puro]]
        REPO -.-> DOMAIN
    end
    subgraph Backend["Backend Spring Boot — Fases 8–10"]
        API[REST /api/v1 + OpenAPI] --> SVC[Serviços por módulo]
        SVC --> PG[(PostgreSQL)]
    end
    REPO -- "Sync (Fase 9)" --> API
    IOS["iOS Swift/SwiftUI (futuro)"] -- mesma API --> API
```

- **Android (`android-app/`):** cliente 100% funcional offline-first, sendo o SQLite/Room a fonte da verdade durante o uso.
- **Backend (`backend/`):** API REST Spring Boot 4.1 (PostgreSQL + Flyway V1–V3) implementada para autenticação JWT, sync incremental e compartilhamento público.

## 2. Estrutura do repositório (monorepo)

```
/android-app   Projeto Gradle do Android (módulos :app e :domain)
/backend       Spring Boot 4.1 + Flyway V1–V3 (auth, sync e compartilhamento)
/api           Contrato OpenAPI (openapi.yaml) validado pelo OpenApiContractTest
/docs          Produto, arquitetura, banco, sync, roadmap e decisões
README.md
```

Por que monorepo: o projeto é desenvolvido por uma pessoa, a documentação e o contrato de API
evoluem junto com os clientes, e a revisão por diff (inclusive pelo Codex) fica em um único lugar.
Cada pasta tem seu **build independente** (o Android não depende do backend para compilar). Ver
ADR-0001.

## 3. Plataforma Android: versões

| Item | Valor | Motivo |
|---|---|---|
| `compileSdk` | 37 (Android 17) | Mais recente estável (16/06/2026). Compilar contra a última API não muda comportamento em runtime. |
| `targetSdk` | 37 | A Google Play exige ≥ 36 desde 31/08/2026. Mirar 37 já agora evita migrar de novo em 2027 e nos obriga a tratar desde o início as mudanças do Android 17 (tela grande sempre redimensionável, áudio em segundo plano exige foreground service). |
| `minSdk` | 28 (Android 9) | Veja abaixo. |
| Java (linguagem) | 17 | Nível totalmente suportado pelo D8/R8 no Android (records, switch expressions, text blocks). O Gradle roda no JDK 21. |
| AGP / Gradle | 9.4.1 / 9.7.1 | Versões estáveis mais recentes; AGP 9.4 suporta até a API 37. |

**Por que `minSdk 28`:**
1. Cobertura ≈ 95% dos dispositivos ativos (dados públicos de distribuição de nov/2025); Android 8.x
   representa ≈ 2%.
2. `java.time` nativo (desde a API 26), sem *core library desugaring* — essencial para timestamps,
   datas locais do calendário e rotinas.
3. `ImageDecoder`/`AnimatedImageDrawable` (API 28): decodificam **WebP animado** nativamente, sem
   biblioteca extra — é o formato escolhido para as animações curtas dos exercícios (§9).
4. O Room 2.8 exige no mínimo a API 23; outras AndroidX recentes seguem o mesmo caminho, então ir
   abaixo de 28 traria pouco ganho e mais ramos de compatibilidade.

## 4. Módulos Android

```
android-app/
├── domain/   (java-library)  Regras de negócio puras: modelos, cálculos, validações. Sem Android.
└── app/      (android app)   UI, ViewModels, Room, repositórios, serviços, workers, DI manual.
```

- `:domain` **não pode** importar `android.*` — o compilador garante isso, porque o módulo é uma
  biblioteca Java pura. Assim, as regras críticas (volume, PR, cronômetros, rotina semanal/cíclica
  em `domain.routine`, exportação JSON/CSV em `domain.export`, conquistas, validação de templates) são testadas na JVM em milissegundos e ficam documentadas
  de forma independente da plataforma — o que facilita reimplementá-las no iOS e reaproveitar
  conceitos no backend.
- `:app` depende de `:domain`. Nunca o contrário.

## 5. Camadas e pacotes do `:app`

```
io.github.thiagojosetj.gym
├── GymApplication             Application: cria o AppContainer (raiz de composição)
├── AppContainer               Monta banco, executores e repositórios (DI manual)
├── core/                      Infra transversal pequena: AppExecutors, Event
├── data/
│   ├── local/                 Room: AppDatabase, dao/, entity/, row/ (projeções de consultas), SqlLike
│   │                          (enums gravados pelo nome via conversor embutido do Room; sem Converters próprios)
│   ├── seed/                  Carga do catálogo inicial e atualização read-only via servidor (`CatalogSeeder`)
│   ├── prefs/                 `UiPreferences` (SharedPreferences) e `SecureTokenStore` (AES-256-GCM / AndroidKeyStore em `noBackupFilesDir`)
│   ├── remote/                Cliente HTTPS nativo (`HttpTransport`, `UrlConnectionHttpTransport`, `ApiException`, `FlowGymApiClient`, `ShareJsonCodec`)
│   ├── sync/                  Engine offline-first (`SyncEngine`, `SyncAggregateCodec`, regras puras em `:domain.sync`)
│   └── repository/            Repositórios concretos para os ViewModels (incluindo `AccountRepository`, `ShareRepository` e `ExportRepository`)
├── ui/                        Uma pasta por funcionalidade: home/, library/, templates/ (+ editor/), session/, routines/, sharing/ (`QrCodeView`, `SharePublishSheet`, `ShareImportFragment`, `MySharesFragment`), settings/, common/ (localização padrão `pt-rBR` + `values-en`)
└── service/                   `ActiveWorkoutService` (`health`), `RoutineReminderScheduler`/`Worker` e `SyncScheduler`/`SyncWorker` (`WorkManager`)
```

Organização **por funcionalidade dentro da UI** (tudo de "biblioteca" junto) e **por camada nos
dados**. Motivo: telas mudam juntas com seus ViewModels/adapters; a camada de dados é
compartilhada entre várias telas.

### 5.1 Fluxo de dados

```
Fragment ──observa──▶ LiveData ◀── ViewModel ──chama──▶ Repository ──▶ DAO ──▶ SQLite
   │                                  │                      │
   └── eventos do usuário ──────────▶ │                      └─ usa :domain para mapear/validar
                                      └─ usa :domain (ex.: TemplateDraft aplica defaults 3×12)
```

Regras:
- **Fragments** só desenham estado e repassam eventos. Nada de SQL, nada de regra de negócio.
- **ViewModels** guardam o estado da tela, sobrevivem à rotação e chamam repositórios.
- **Repositories** são a única porta de entrada para os dados. As telas nunca acessam DAOs.
- **DAOs** só existem dentro de `data/local`.

### 5.2 Threads
- Leituras observáveis: DAOs retornam `LiveData`, e o Room executa a consulta fora da main thread
  e reemite quando as tabelas mudam.
- Escritas: `AppExecutors.diskIO()` (executor **single-thread**) — serializa as escritas, evitando
  corridas (ex.: dois toques rápidos em "salvar").
- Resultados de escritas voltam à UI por `LiveData`/callback na main thread.
- `allowMainThreadQueries` **nunca** é usado em produção.
- **Observar é para dado que muda.** Uma tela montada a partir de **duas ou mais** consultas
  observadas renderiza com o que responder primeiro — foi assim que três bugs da Fase 3 passaram
  pelos testes, que usam executores síncronos e por isso nunca têm uma consulta chegando "depois".
  Regra prática, e o que o histórico faz (ADR-0036):
  - dado **imutável** (uma sessão concluída) → leitura **única** em `runOnDisk`, que devolve tudo
    pronto; não há segunda emissão para esperar nem estado intermediário para desenhar;
  - dado **que muda** (a lista de sessões) → `LiveData`, mas **uma** consulta e um `map`, nunca
    fontes combinadas. Se combinar for inevitável, o teste que prova o comportamento não pode ser
    o que usa executor síncrono.
- **Quando a tela precisa de duas coisas do mesmo dado, mapeie as duas da mesma `LiveData`.** O
  calendário do histórico (HIS-02) precisa da lista de sessões *e* do conjunto de dias treinados.
  Uma segunda consulta (`SELECT DISTINCT local_date`) seria mais barata de ler e colocaria as duas
  em corrida. Em vez disso o `HistoryRepository` guarda **uma** `LiveData` em campo e
  `observeTrainedDates()` é um `map` dela: as duas descem na mesma emissão, e a grade não tem como
  afirmar um dia que as linhas abaixo não têm. **Isso é estrutura, não teste** — com executores
  síncronos, duas consultas também pareceriam consistentes.
- Um `MediatorLiveData` com várias fontes **não** é a mesma coisa que combinar consultas, desde que
  só uma das fontes venha do banco. O ViewModel do histórico junta a consulta com o mês mostrado, o
  dia selecionado e o primeiro dia da semana: as outras três são estado de UI, escritas na main
  thread, sem nada para chegar "depois".

### 5.3 Estado de UI e eventos
- Estado contínuo (lista, filtros, formulário): `LiveData<Estado>`.
- Eventos únicos (navegar após salvar, mostrar snackbar): `LiveData<Event<T>>` — o `Event` é
  consumido uma vez, evitando repetir a navegação após rotação.

### 5.4 Navegação
Single-activity (`MainActivity`) + Navigation Component com grafo em XML e `BottomNavigationView`.
Argumentos por `Bundle` com métodos de fábrica estáticos nos fragments (sem o plugin Safe Args — ver
ADR-0018). Resultados entre telas (ex.: exercícios selecionados na biblioteca) usam a Fragment
Result API.

## 6. Guia de aprendizado — por que cada peça existe

**Room é usado porque…** é a camada oficial sobre SQLite: valida o SQL **em tempo de compilação**,
gera o código de mapeamento, observa mudanças (LiveData) e tem suporte de primeira classe a
migrations testáveis. Escrever `SQLiteOpenHelper` manual daria mais código e menos segurança.

**ViewModel existe para…** guardar o estado da tela fora do ciclo de vida do Fragment. Quando o
usuário gira o celular, o Fragment é destruído e recriado; o ViewModel não. Ele também é o lugar
certo para orquestrar chamadas ao repositório sem vazar `Context`.

**LiveData é usado porque…** é *lifecycle-aware*: só entrega dados quando a tela está visível e se
desinscreve sozinho ao destruir a view, evitando vazamentos e crashes. Em Java, é mais simples que
RxJava e não exige coroutines (Kotlin). Ver ADR-0006.

**Repository separa…** "de onde vêm os dados" de "o que a tela precisa". Hoje só há Room; na Fase 9
entra a API remota. As telas não mudam, porque continuam falando só com o repositório.

**O módulo `:domain` existe para…** manter as regras que importam (volume, PR, tempo, rotinas) em
Java puro, testável em milissegundos, sem emulador, e impossível de acoplar à UI por acidente.

**DI manual (AppContainer) em vez de Hilt porque…** com poucas dependências, um container explícito
ensina o que injeção de dependência realmente é (quem cria o quê, e quando) sem anotações
"mágicas". Se o grafo crescer muito, migrar para Hilt é mecânico. Ver ADR-0005.

**O executor single-thread para escritas existe porque…** o Room proíbe escrita na main thread (a UI
travaria). Um único thread de escrita garante ordem e evita condições de corrida.

**Foreground service (Fase 3) será necessário porque…** durante um treino, o app precisa (a) manter
uma notificação contínua com cronômetro e ações, (b) tocar o alerta de fim de descanso mesmo com a
tela apagada — e, no Android 17, áudio em segundo plano **exige** foreground service — e (c)
sinalizar ao sistema que há uma tarefa **perceptível pelo usuário** em andamento. O tipo adequado é
`health` ("apps da categoria fitness, como rastreadores de exercício", segundo a documentação oficial),
com o pré-requisito `HIGH_SAMPLING_RATE_SENSORS` declarado no manifesto (permissão normal, sem diálogo).
Não usaremos `SYSTEM_ALERT_WINDOW`.

**O cronômetro não depende do serviço porque…** o tempo é sempre calculado a partir de timestamps
persistidos (`início`, `pausas`, `descanso_termina_em`). Se o processo morrer, ao voltar o valor está
correto. A notificação usa o cronômetro nativo do sistema (`setUsesChronometer`), que continua
contando mesmo sem nosso código rodando.

**WorkManager não é apropriado para o cronômetro de descanso porque…** ele agenda trabalho
*adiável* e garantido, mas **sem precisão de horário** (pode atrasar minutos por Doze/otimizações de
bateria). Ele é ideal para sync (Fase 9) e para recalcular lembretes de rotina (Fase 6). O alerta de
descanso vive no foreground service.

**Lembretes de rotina (Fase 6)** não precisam de precisão de segundos: agendamento inexato
(`AlarmManager` sem permissão de alarme exato ou WorkManager), recalculado a partir da engine de
rotinas sempre que o cronograma muda.

## 7. Catálogo, busca e filtros

- O catálogo inicial (músculos, equipamentos, exercícios) é um **JSON versionado em `assets/`**,
  com UUIDs fixos, e é carregado na primeira execução (ou quando a versão do catálogo aumenta).
  Revisável por diff e reutilizável como *seed* do backend. Ver ADR-0016.
- Busca: coluna `search_text` = nome + apelidos, normalizada (minúsculas, sem acentos) pelo
  `TextNormalizer` do `:domain`. A consulta aplica a mesma normalização e faz `LIKE '%termo%'` com
  escape de `%` e `_`. Com centenas ou poucos milhares de exercícios, isso é instantâneo. FTS só
  será considerado se medições mostrarem necessidade (FTS não encontra trechos no meio de
  palavras, que é um requisito).
- Filtros são combinados em uma única consulta SQL com parâmetros opcionais.

## 8. Tela de treino ativo (Fase 3) — diretrizes de performance

- Uma `RecyclerView` com `ListAdapter` + `DiffUtil`, sem `NestedScrollView` com listas dentro.
- Itens estáveis (IDs = UUID) → animações e atualizações parciais; editar o peso de uma série
  atualiza **um item**, não a lista inteira.
- Escritas por série no executor de disco; a UI nunca espera o disco. **Não há debounce**: cada
  gesto é gravado na hora, e o que está sendo digitado é gravado ao sair do campo e ao fechar a
  tela (ADR-0031). A linha anterior aqui falava de um debounce de ~300 ms que o código não tem.
- Cronômetros redesenham só os `TextView`s de tempo (1×/s), não a lista.
- Observações de banco sem loops: a UI não escreve em resposta direta à própria emissão do LiveData.

## 9. Mídia dos exercícios

| Tipo | Formato | Limite | Offline |
|---|---|---|---|
| Imagens início/fim | WebP (com perda, q≈80), lado maior ≤ 720 px | ≤ 120 KB cada | Sim — armazenadas em `filesDir` (não em cache, que pode ser limpo) |
| Miniatura | WebP ≤ 240 px | ≤ 20 KB | Sim |
| Animação curta | WebP animado ≤ 480 px, ≤ 4 s, em loop | ≤ 600 KB | Cache LRU (limite total ≈ 100 MB) |
| Vídeo (opcional) | MP4 H.264 sem áudio, ≤ 480p, ≤ 8 s | ≤ 1,5 MB | Cache/streaming |

GIF só quando não houver alternativa (é tipicamente 5–10× maior que WebP animado/MP4).
Somente conteúdo próprio, licenciado ou placeholders; cada mídia guarda **licença/atribuição** no
banco. Carregamento com downsampling para o tamanho da view; a biblioteca de imagens (provável:
Glide, por ser Java-friendly e mantida) será avaliada quando a mídia real entrar.

## 10. Backend (Fase 8 — base + `identity` implementados)

- **Stack em uso:** Java 21 (LTS) + Spring Boot 4.1.3 (`spring-boot-starter-webmvc`,
  `spring-boot-starter-data-jpa` com `hibernate.ddl-auto: validate`, `spring-boot-starter-security`,
  `spring-boot-starter-oauth2-resource-server`, `spring-boot-starter-validation`,
  `spring-boot-starter-flyway`, `spring-boot-starter-actuator`, PostgreSQL 17, `springdoc-openapi`
  3.1.1 e Testcontainers 2.0.5). Ver **ADR-0045**.
- **Build:** Maven com Maven Wrapper (`backend/mvnw`, `backend/mvnw.cmd`) — **ADR-0021**.
- **Monólito modular:**
  - Implementado na Fase 8: `shared` (`Ids` UUID v7, `DomainException`, `ClockConfig`,
    `OpenApiConfig`, `SecurityConfig`, `ApiExceptionHandler` em RFC 7807 `ProblemDetail`) e
    `identity` (`web` → `application` → `domain` → `persistence`).
  - Implementado na Fase 9 (Flyway `V2`): `catalog` (`GET /api/v1/catalog` somente leitura semeado
    por `CatalogSeedRunner` a partir de `catalog-v3.json`) e `sync` (`POST /api/v1/sync/push`,
    `GET /api/v1/sync/pull`, `TombstonePurgeService` com retenção de 90 dias e `min_valid_cursor`).
  - Implementado na Fase 10 (Flyway `V3`): `sharing` (`share_link`, `POST /api/v1/shares`,
    `GET /api/v1/shares`, `GET /api/v1/shares/{codeOrToken}` público retornando `404`/`410`, e
    `DELETE /api/v1/shares/{id}` restrito ao autor).
  - Prontidão operacional (**ADR-0048**): `Dockerfile` multi-stage (usuário não-root + healthcheck),
    `backend/compose.yaml` (`postgres:17-alpine` + `api`), `PublicSharePageController` (`GET /s/{code}`
    HTML escapado contra XSS com CSP restritiva e fallback `flowgym://share/{code}`),
    `WellKnownController` (`GET /.well-known/assetlinks.json` via variáveis de ambiente) e
    `shared.ratelimit` (`PublicRateLimiter` + `PublicEndpointRateLimitFilter` em janela deslizante
    por IP para `/api/v1/auth/*`, `GET /api/v1/shares/{codeOrToken}` e `GET /s/{code}`, sem
    confiar em `X-Forwarded-For` por padrão).
- **API REST versionada (`/api/v1`)** em JSON (`application/json`), timestamps ISO-8601 UTC e contrato
  versionado em [`/api/openapi.yaml`](../api/openapi.yaml) verificado por `OpenApiContractTest`.
- **Autenticação implementada:** senha validada por `PasswordPolicy` (`8` chars a `72` bytes UTF-8)
  com hash adaptativo via `DelegatingPasswordEncoder` (`{bcrypt}`), access token curto (JWT HS256,
  padrão `15 min`), refresh token opaco de 256 bits armazenado apenas como hash SHA-256 com rotação
  e revogação transacional independente (`Propagation.REQUIRES_NEW`) da família inteira ao detectar
  reuso, verificação de e-mail, recuperação de senha com anti-enumeração e revogação global de
  sessões, além de validação de ID tokens do Google contra o JWK Set do Google via Nimbus.
- **Segredos:** lidos estritamente de variáveis de ambiente (`DB_*`, `AUTH_JWT_SECRET` >= 32 bytes
  UTF-8 sem fallback hardcoded, `AUTH_GOOGLE_CLIENT_IDS`); apenas `backend/.env.example` é
  versionado. Swagger UI vem desligado por padrão (`SWAGGER_UI_ENABLED: false`).

## 11. iOS (futuro)

Swift + SwiftUI consumindo a mesma API. O que torna isso viável:
- regras de negócio documentadas (PRODUCT_SPEC) e isoladas no `:domain` (fáceis de portar);
- UUIDs gerados pelo cliente, independentes de plataforma;
- contrato OpenAPI em `/api`;
- catálogo inicial em JSON neutro.

## 12. Testes

| Nível | Onde | Ferramenta |
|---|---|---|
| Regras puras | `domain/src/test` | JUnit 4 na JVM |
| Room (DAO, consultas, seed, schema) | `app/src/test` | Robolectric + Room in-memory; `SchemaTest` compara o schema exportado com as entidades |
| Treino em andamento (fluxo, rotação, faixa de recuperação) | `app/src/test` | Espresso sobre Robolectric; o relógio do container é fixo, então os cronômetros são determinísticos |
| Recuperação após morte do processo | `app/src/test` | `SessionRecoveryTest`: banco em **arquivo**, fechado e reaberto com um container novo |
| Fluxo principal em aparelho | `app/src/androidTest` | Espresso com SQLite, teclado e widgets reais (`connectedDebugAndroidTest`) |
| Migrations | `app/src/test` | `MigrationTest` monta a versão anterior a partir do schema exportado e abre com o Room, que roda a migration e valida o esquema (sem `MigrationTestHelper`, que não funciona sob Robolectric no Windows — ADR-0012) |
| ViewModels / repositórios | `app/src/test` | Robolectric + `InstantTaskExecutorRule` |
| Fluxos de UI | `app/src/test` (hoje) e `app/src/androidTest` (quando houver aparelho) | Robolectric + Espresso, com `TestGymApplication` (ADR-0027) |
| Backend | `backend/src/test` | JUnit 5, Spring Boot Test, Testcontainers |

Robolectric permite rodar testes de Room e de UI **sem emulador** (o ambiente atual não tem um).
Nos testes de UI, a `TestGymApplication` troca o container por um banco em memória com executores
síncronos: o teste fica determinístico e dispensa *idling resources*. Testes instrumentados em
dispositivo real complementam quando houver aparelho/emulador.

## 13. Acessibilidade

Cores com contraste AA nos dois temas; ícones com `contentDescription`; alvos ≥ 48 dp mesmo no modo
compacto; textos em `sp`; estados com ícone + texto, nunca só cor; ordem de foco lógica para TalkBack.

## 14. Tema e design system

Material 3 (Material Components for Android) com paleta própria (verde-petróleo + âmbar para
recordes/conquistas), temas claro e escuro, e escolha "seguir o sistema".

Hoje: as cores por papel ficam em `values/colors.xml` e `values-night/colors.xml` (mesmos nomes) e são
ligadas aos atributos do Material 3 em um único `themes.xml`; espaçamentos, margem de tela, largura
máxima de conteúdo e alvo mínimo de toque são tokens em `values/dimens.xml`. Tipografia e formas usam
os padrões do Material 3. **Planejado:** tokens de raio/tipografia próprios e a preferência de
densidade (compacto/padrão/ampliado), aplicada via *theme overlays* que trocam essas dimensões.
