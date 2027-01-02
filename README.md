# FlowGym

[![CI](https://github.com/thiagojosetj/flowgym/actions/workflows/ci.yml/badge.svg)](https://github.com/thiagojosetj/flowgym/actions/workflows/ci.yml)

> **Nome provisório.** Aplicativo de acompanhamento de musculação **offline-first**, feito em **Java**
> para Android, com backend Spring Boot e app iOS planejados.

Projeto pessoal e de portfólio. O objetivo é registrar treinos com poucos toques, comparar cada
sessão com as anteriores e mostrar a evolução de forma honesta, sem métricas infladas. O HEVY serviu
apenas como referência conceitual: nenhum código, texto, imagem ou identidade visual foi copiado.

---

## Status

**Android 9 ou posterior · banco v8 · treinos offline**

[**Baixar o FlowGym para Android**](https://github.com/thiagojosetj/flowgym/releases/latest/download/FlowGym.apk) · [Ver versões e SHA-256](https://github.com/thiagojosetj/flowgym/releases) · [Acompanhar o projeto](https://github.com/thiagojosetj/flowgym/issues/28)

<a href="https://github.com/thiagojosetj/flowgym/releases/latest/download/FlowGym.apk"><img src="docs/download-flowgym.png" alt="Código QR para baixar o APK oficial do FlowGym" width="170"></a>

Abra o arquivo no Android. Se já usa a versão oficial, escolha **Atualizar** para
manter sua instalação. Se o aparelho recusar a atualização, preserve o aplicativo
instalado. A versão de teste tem dados separados. Consulte o [guia de atualização](docs/ATUALIZACOES.md).

O ciclo completo funciona: montar um treino, iniciá-lo, registrar cada série, descansar com
cronômetro, finalizar, ver o resumo e reabrir qualquer sessão passada pelo histórico. Tudo local,
sem conta e sem internet. Na tela inicial há rotinas semanais ou por ciclo, com meta e lembrete
opcionais. Em Progresso ficam o peso corporal, a bioimpedância, os recordes e as conquistas.

A notificação e o serviço em primeiro plano foram verificados no Galaxy S24+ em 29/11. A migração para a v8, os lembretes de rotina e a abertura do release ainda precisam de validação no telefone.
Veja o [roadmap](docs/ROADMAP.md).

Para uso diário, veja o [guia da versão assinada](docs/LOCAL_RELEASE.md).
Para testes de desenvolvimento, veja o [guia do aparelho](docs/DEVICE_SETUP.md).
O APK usa a internet apenas para atualizações opcionais pelo GitHub.
Em **Configurações → Atualizações do FlowGym**, verifique manualmente ou ative o agendamento
no Android 12 ou posterior. A opção automática vem desligada. Treinos, peso, histórico e
backups ficam no aparelho. As regras excluem o backup automático em
nuvem. Uma transferência direta entre aparelhos compatíveis pode incluir
banco e preferências. Preserve a instalação antiga até verificar os dados.
Em **Configurações → Backup local**, exporte um arquivo com senha ou restaure uma
cópia sua em uma instalação vazia. Guarde a senha separadamente.
Confira o [procedimento de backup](docs/DEVICE_TESTING.md) antes de testar com dados reais.

## Funcionalidades

### Implementadas
- **Biblioteca de exercícios** com 81 exercícios de catálogo próprio, em 13 grupos e 38 subgrupos
  musculares (costas subdividida em latíssimo, trapézio superior, trapézio médio/inferior, romboides…).
- **Posições do movimento** com dois desenhos originais e legendas para cada exercício do catálogo.
  Os quadros acompanham as instruções em português e funcionam offline.
- **Busca** que ignora maiúsculas e acentos, encontra trechos do nome e reconhece apelidos de academia
  ("puxador", "stiff", "serrote").
- **Filtros combináveis**: grupo + subgrupo + equipamento + papel do músculo (principal/secundário).
- **Detalhe do exercício**: músculo principal em destaque, secundários, equipamentos, passo a passo,
  dicas, erros comuns e "como registrar" (halteres por unidade, peso corporal ± carga, unilateral).
- **Treinos (templates)**: criar, editar, duplicar e excluir (exclusão lógica); padrão de
  **3 séries × 12 repetições** ao adicionar; faixas de repetições (8–10), carga, descanso, observações
  permanentes; **reordenação por arrastar e soltar** (e por menu, acessível ao TalkBack).
- **Cargas honestas**: halteres sempre "por halter" (nunca somados na tela); exercícios de peso
  corporal aceitam carga adicional (+) ou assistência (−).
- **Treino em andamento**: uma tela com todos os exercícios, uma linha por série com **planejado /
  anterior / atual**, marcar série feita, adicionar e remover séries, técnica por série com ⓘ.
- **Nada se perde**: cada série confirmada vai para o banco na hora; o treino sobrevive a girar a tela,
  ao app ir para o fundo e ao processo ser morto — ao voltar, a faixa "você tem um treino em andamento"
  continua de onde parou.
- **Tempo por timestamps**: o cronômetro geral e o descanso são sempre calculados de instantes
  gravados, nunca de um contador — então ficam certos depois de uma hora com a tela apagada. Pausa,
  retomada e ajustes de descanso (−15 / +15 / +30 s).
- **Notificação persistente** com cronômetro nativo e ações Pausar/Abrir, em foreground service
  `health`; som e vibração de fim de descanso conforme as configurações.
- **Finalização honesta**: antes de finalizar, o app diz exatamente o que fará com cada série não
  confirmada; nada é descartado em silêncio, e o resumo informa quantas séries **não** entraram no
  volume (peso corporal e exercícios por tempo ficam fora de propósito).
- **Histórico**: sessões concluídas, mais recentes primeiro, com **calendário do mês** marcando os
  dias treinados — tocar num dia deixa só as sessões dele. O dia é o que foi vivido (o fuso viaja
  com a sessão), não o que o relógio diz agora. Cada sessão abre em detalhe montado **só dos
  snapshots** dela: editar o treino depois não muda o passado. Comparação com a sessão anterior do
  mesmo treino — totais (volume, séries, repetições, tempo efetivo) e **exercício por exercício**,
  cada um abrindo a comparação série a série. Exercício que só uma das duas sessões teve é
  **nomeado**, nunca comparado com zero. Avaliação opcional de 1 a 5 e exclusão de uma sessão
  registrada por engano, além de uma **observação em texto** sobre a sessão.
- **Progresso**: uma semana ou um mês por vez, com treinos, séries, repetições, volume e tempo
  efetivo do período, e **séries por grupo muscular** separadas em *principal* e *auxiliar* — nunca
  somadas, porque não existe peso honesto para um músculo auxiliar. Aquecimento fora; drop-set conta
  como uma série. Sem kg por músculo: os 400 kg de um supino não se dividem entre peito e tríceps.
- **Peso corporal** em Progresso. Registro em kg ou lb com hora local, histórico textual,
  gráfico a partir da segunda medição e exclusão confirmada.
- **Bioimpedância** com oito campos opcionais para copiar as leituras da balança.
  O histórico mostra apenas o que você registrou.
- **Rotinas e metas** semanais ou por ciclo, com lembretes locais e ajustes de calendário.
- **Conquistas** com quatro níveis e histórico de desbloqueios.
- **Recordes e gráficos por exercício** com carga, repetições e volume. O histórico
  mostra a primeira marca e as melhorias, inclusive fora da janela do gráfico.
- **Configurações da conta** com descanso padrão, unidade, preenchimento anterior, som e vibração.
- **Tema** claro, escuro ou seguindo o sistema; paleta própria (Material 3).
- **Multiusuário desde o banco**: identidade local agora, pronta para contas e sincronização depois.

### Planejadas
Contas, sincronização entre aparelhos e compartilhamento de treinos. Detalhes em
[docs/PRODUCT_SPEC.md](docs/PRODUCT_SPEC.md).

## Arquitetura

```mermaid
flowchart LR
    UI[Fragments + XML] --> VM[ViewModels / LiveData]
    VM --> REPO[Repositories]
    REPO --> ROOM[(Room / SQLite)]
    VM -.-> DOMAIN[[:domain — Java puro]]
    REPO -.-> DOMAIN
    REPO -. "Fase 9: sync" .-> API[Spring Boot REST] --> PG[(PostgreSQL)]
```

- **Offline-first**: o banco local é a fonte de verdade. O único cliente de rede consulta e baixa atualizações opcionais.
- **Módulo `:domain` em Java puro**: regras de negócio (padrões 3×12, validações, cargas em gramas,
  UUID v7, busca normalizada) testadas na JVM, sem Android, portáveis para o iOS.
- **MVVM + Repository**, single-activity com Navigation Component, **injeção de dependência manual**
  (um `AppContainer` explícito, sem singletons improvisados).
- **Sincronização desenhada antes de implementada**: agregados versionados pelo servidor, cópias de
  conflito para templates e eventos append-only — nada de "última alteração vence" cego.

Documentos: [Arquitetura](docs/ARCHITECTURE.md) · [Banco de dados](docs/DATABASE.md) ·
[Sincronização](docs/SYNC.md) · [Decisões (ADRs)](docs/DECISIONS.md) · [Roadmap](docs/ROADMAP.md) ·
[Instalar no aparelho](docs/DEVICE_SETUP.md) · [Testar no aparelho](docs/DEVICE_TESTING.md).

## Tecnologias

| Camada | Escolha |
|---|---|
| Linguagem | Java 17 (código do app 100% Java; sem Compose) |
| Android | compileSdk/targetSdk 37 (Android 17), minSdk 28 |
| UI | Views + XML, Material Components 1.14 (Material 3), ViewBinding |
| Arquitetura | AndroidX ViewModel + LiveData, Navigation 2.10, Fragment Result API |
| Dados | Room 2.8.5 (SQLite), schema exportado e versionado |
| Build | Gradle 9.7.1 (wrapper com checksum), AGP 9.4.1, version catalog |
| Testes | JUnit 4, Robolectric 4.19, Espresso, Room em memória |
| Backend (planejado) | Java 21, Spring Boot 4, PostgreSQL, Flyway, OpenAPI |

## Como executar

**Pré-requisitos:** JDK 21 e Android SDK com a plataforma 37 (o Android Studio instala ambos).

```bash
git clone https://github.com/thiagojosetj/flowgym.git
cd flowgym/android-app
```

- **Android Studio:** abra a pasta `android-app`. O `local.properties` com o caminho do SDK é criado
  automaticamente (ele nunca é versionado).
- **Linha de comando:** crie `android-app/local.properties` com `sdk.dir=<caminho do seu Android SDK>` e rode:

```bash
./gradlew assembleDebug
```

O APK **FlowGym Teste** fica em `app/build/outputs/apk/debug/` e pode ser instalado ao lado de uma versão de
release (o id de debug termina em `.debug`).

## Testes

```bash
./gradlew :domain:test :app:testDebugUnitTest :app:lintDebug assembleRelease :app:assembleDebugAndroidTest
java ../tools/CheckReleasePrivacy.java
```

Os testes de `:domain` e `:app:testDebugUnitTest` rodam na JVM, sem emulador.

- **`:domain`** — regras puras: padrões de treino, validações, cargas, UUID v7, normalização de busca,
  aritmética de tempo do treino (pausas, relógio andando para trás, descanso), volume (com as exclusões
  que a especificação exige) e a validação da finalização.
- **`:app`** (Robolectric) — seed do catálogo, busca e filtros no SQLite real, ida e volta do agregado
  de treino, migrations v1 → v8, ViewModels, o **fluxo completo pela interface** (biblioteca →
  selecionar exercício → criar treino → editar séries → salvar → reabrir), o **treino em andamento**
  (iniciar → registrar série → descanso → pausar → finalizar) e o **histórico** (calendário, filtro
  por dia, detalhe, avaliação e exclusão), incluindo um teste que fecha o banco em arquivo e reabre
  para provar que um treino sobrevive à morte do processo.
- **Lint** do Android com `checkDependencies`, o que inclui o módulo `:domain` contra a API 28.
  O único achado é o `AndroidGradlePluginVersion` (pergunta a uma lista remota se existe algo mais
  novo, então muda sozinho sem ninguém commitar nada); o CI o trata como aviso e barra qualquer outro.

> **Use somente um emulador novo ou um aparelho de teste descartável.** O comando
> abaixo remove a instalação debug ao terminar e apaga o banco dela. Desconecte os
> aparelhos com dados a preservar. Para conferir o uso diário, consulte o
> [roteiro manual e o backup](docs/DEVICE_TESTING.md).

```bash
./gradlew :app:connectedDebugAndroidTest
```

- **Backup e atualizações** — restauração de uma cópia com senha em banco vazio e, na API 35+, política de instalação e ausência de agendamento na edição de teste.
- **Smoke test** do fluxo principal no SQLite real, com teclado e widgets reais: criar treino →
  adicionar exercício → ajustar o descanso → salvar → excluir (limpa o que criou).
- **Migrations** com o `MigrationTestHelper` do Room (v1 → v8), que valida tabelas, colunas, índices e
  chaves estrangeiras contra o schema exportado.
- **Treino em andamento no aparelho**: o serviço em primeiro plano realmente promovido com o tipo
  `health`, a notificação com cronômetro, e o treino sobrevivendo a sair do app.

## Estrutura

```
android-app/   App Android (módulos :app e :domain)
backend/       Backend Spring Boot (Fase 8 — por enquanto, só o plano)
api/           Contrato OpenAPI compartilhado por Android e iOS (Fase 8)
docs/          Produto, arquitetura, banco, sincronização, roadmap, decisões e teste em aparelho
```

## Roadmap

Fundação → Biblioteca → Templates → **Treino ativo** → Histórico → Progresso → Rotinas → Conquistas →
Backend → Sync → Compartilhamento → Dados corporais. Status detalhado em [docs/ROADMAP.md](docs/ROADMAP.md).

## Vai mexer no código?

Comece por estes dois, nesta ordem:

1. **[AGENTS.md](AGENTS.md)** — as regras deste repositório. Valem para pessoas e para agentes de
   IA: o que é inegociável (Java e Views, nunca Kotlin nem Compose), o portão que tem de estar
   verde antes de cada commit, como se testa aqui, e as armadilhas que já custaram um bug.
2. **[docs/HANDOVER.md](docs/HANDOVER.md)** — onde o projeto parou, como montar o ambiente do
   zero, o mapa do código e por onde começar.

Quem usa Claude Code: o [CLAUDE.md](CLAUDE.md) aponta para o `AGENTS.md` e acrescenta só o que é
específico dele.

## Créditos e licença

- Textos dos exercícios: conteúdo próprio.
- Ícones: [Material Design Icons](https://github.com/google/material-design-icons) (Google, Apache 2.0).
- Licença do projeto: **a definir**. Até lá, todos os direitos reservados.
