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

- **Hoje:** só o app Android existe, 100% local, com uma identidade local de usuário.
- **Depois:** o backend vira o ponto de encontro entre dispositivos; o banco local continua sendo a
  fonte de verdade durante o uso (offline-first).

## 2. Estrutura do repositório (monorepo)

```
/android-app   Projeto Gradle do Android (módulos :app e :domain)
/backend       Spring Boot (Fase 8) — hoje contém apenas o plano
/api           Contrato OpenAPI compartilhado por Android e iOS (Fase 8)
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
  em `domain.routine`, conquistas, validação de templates) são testadas na JVM em milissegundos e ficam documentadas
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
│   ├── seed/                  Carga do catálogo inicial (JSON em assets)
│   ├── prefs/                 Preferências só do aparelho (UiPreferences → SharedPreferences)
│   ├── repository/            Repositórios: API para os ViewModels, mapeiam entity ⇄ domain
│   └── remote/                (Fase 8+, ainda não existe) Retrofit/OkHttp
├── ui/                        Uma pasta por funcionalidade: home/, library/, templates/ (+ editor/), session/, settings/, common/
├── service/                   Foreground service `health` do treino ativo + notificação e alerta de descanso
└── worker/                    (Fase 6/9, ainda não existe) WorkManager: lembretes de rotina, sync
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

Se a leitura falha, o observador publica `null`. Uma leitura válida sem rotina retorna um
snapshot com a rotina ausente. Na falha, o agendador cancela alarme e aviso desatualizados.
Enquanto o processo existir, tenta reler em 15 minutos sem acordar o aparelho. Uma nova
leitura válida cancela a tentativa pendente. A tela identifica a falha de leitura e exige
um novo toque para salvar um formulário que ficou aberto.

Uma regra de conquista com identificador de exercício inválido não bloqueia as demais.
O aviso de diagnóstico é genérico e omite o identificador, os parâmetros e a exceção.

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
- O rascunho viaja com o ID da sessão da tela. O próprio UPDATE exige série pendente, sessão
  ativa correspondente e dono atual. Os demais gestos verificam o alvo dentro da transação.
  Ao remover uma série, o repositório confere o descanso dos segmentos antes da exclusão em cascata.
- A primeira emissão do treino aguarda o cabeçalho e as séries. Ao tocar em Finalizar,
  `FinishReview` guarda os valores persistidos e os exibidos, inclusive a digitação em foco.
  O diálogo usa a mesma revisão até a confirmação de finalizar ou descartar. O ViewModel
  verifica a tela e o repositório confere as linhas dentro da transação. Uma gravação por
  perda de foco é aceita quando o valor já estava na prévia. Qualquer divergência nos dados
  revisados pede nova conferência. Apenas os IDs lidos no banco entram na conclusão das séries.
- O encerramento aceita uma ação por vez. Uma falha libera nova tentativa. Na exclusão, a
  tela conserva a digitação até a confirmação da ausência da linha pelo Room. Isso protege
  a última série quando duas exclusões chegam juntas. Na confirmação, só a versão enviada
  do rascunho é removida em caso de sucesso.
- O histórico exibe a última avaliação e o último texto solicitados. Os retornos chegam
  na ordem do executor de escrita. Uma falha tardia só desfaz a edição correspondente.
- Salvar um modelo espera os exercícios ainda em carregamento. Voltar cancela o pedido
  pendente antes do diálogo de descarte. A rotação mantém o trabalho do editor.
- Cronômetros redesenham só os `TextView`s de tempo (1×/s), não a lista.
- Observações de banco sem loops: a UI não escreve em resposta direta à própria emissão do LiveData.

## 9. Mídia dos exercícios

O catálogo distribuído usa duas ilustrações vetoriais originais por movimento, desenhadas localmente por `MotionView` (ADR-0057). O código e as legendas fazem parte do APK sob a licença do projeto. Cada par usa a mesma escala para manter os apoios na mesma posição. A seleção exige o código de um exercício de sistema. Exercícios pessoais continuam sem figura inferida.

Os limites a seguir descrevem eventuais arquivos de mídia adicionais. O app não baixa imagens ou vídeos. Qualquer nova finalidade para a rede depende de decisão do titular.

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

### 9.1. Distribuição do APK e limites da rede

O pacote `update` trata apenas a [entrega do app](ATUALIZACOES.md). `UpdateClient` não recebe um
`Context` ou entidades do banco. O trabalho automático usa o `Network` escolhido pelo Android em
cada salto. O cliente manual usa um executor próprio, separado da fila de treino. O instalador copia
o arquivo para o Android somente após verificar pacote, assinatura, versão e permissões.
O repositório de sessão recebe uma consulta local ao estado de instalação e protege o início do
treino dentro da transação. A exceção de rede e o consentimento estão descritos na ADR-0056.

## 10. Backend (planejado — Fase 8)

- Java 21 (LTS) + Spring Boot 4.1 (linha atual), Spring Web, Spring Data JPA, Spring Security,
  PostgreSQL, Flyway, springdoc-openapi, Testcontainers para testes de integração.
- Build: **Maven** (padrão do ecossistema Spring e já instalado; o Android fica com Gradle por
  obrigação). Ver ADR-0021.
- **Monólito modular**, pacotes por módulo de negócio, cada um com `web` → `application` →
  `domain` → `persistence`:
  `identity` (usuários, auth), `catalog`, `training` (templates, sessões, PRs), `routine`,
  `achievement`, `body`, `sync`, `sharing`.
- API REST versionada (`/api/v1`), JSON, UUIDs gerados no cliente, timestamps ISO-8601 UTC.
- Autenticação (planejada): senha com hash adaptativo (Argon2/BCrypt via `DelegatingPasswordEncoder`),
  access token curto (JWT, ~15 min) + refresh token opaco, rotativo, armazenado **com hash** e
  revogável; login Google via Credential Manager no Android com validação do ID token no servidor.
- Segredos só via variáveis de ambiente / arquivos locais ignorados pelo Git.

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

**O mínimo de 48 dp é conferido, não lembrado** (28/12/2026). O `LayoutAccessibilityTest` lê os XMLs
de `res/layout*/` e reprova um controle tocável com largura ou altura fixa abaixo de 48 dp que não
seja levantada por um `minWidth`/`minHeight`. A regra estava escrita aqui, na `PRODUCT_SPEC` §17 e no
próprio `@dimen/touch_target_min`, e mesmo assim dois botões do `item_plan_set` ficaram em 40 dp —
escrever a regra em três lugares não a cumpre.

O que ele **não** cobre, de propósito: `0dp` não é alvo de zero pixel, é "o pai decide" por peso ou
restrição, então é aceito; controle dimensionado em código não é visto, porque o teste lê o XML; e
contraste, ordem de foco e TalkBack continuam **pendentes de aparelho** (`docs/ROADMAP.md`).

## 14. Tema e design system

A preferência local de espaçamento aplica atributos do tema em `MainActivity`
depois de configurar o modo claro ou escuro e antes de inflar o conteúdo.
Os layouts consultam `gym_screen_margin` e `gym_space_*`. A preferência
preserva densidade, tamanho de fonte do sistema e dimensões de toque.

Material 3 (Material Components for Android) com paleta própria (verde-petróleo + âmbar para
recordes/conquistas), temas claro e escuro, e escolha "seguir o sistema".

Hoje: as cores por papel ficam em `values/colors.xml` e `values-night/colors.xml` (mesmos nomes) e são
ligadas aos atributos do Material 3 em um único `themes.xml`; espaçamentos, margem de tela, largura
máxima de conteúdo e alvo mínimo de toque são tokens em `values/dimens.xml`. Tipografia e formas usam
os padrões do Material 3. **Planejado:** tokens de raio/tipografia próprios e a preferência de
densidade (compacto/padrão/ampliado), aplicada via *theme overlays* que trocam essas dimensões.
