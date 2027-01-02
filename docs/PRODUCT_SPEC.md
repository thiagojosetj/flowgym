# Especificação de Produto

> **Nome provisório:** FlowGym. O nome aparece apenas em `strings.xml` (`app_name`), no `applicationId`
> (um único ponto em `android-app/app/build.gradle.kts`) e nesta documentação. O pacote Java é
> neutro (`io.github.thiagojosetj.gym`) para que a marca possa mudar sem refatorar o código.

## 1. Visão

Aplicativo de acompanhamento de musculação **offline-first**, com foco em registrar treinos com
poucos toques, comparar o desempenho com sessões anteriores e visualizar evolução de forma honesta
(sem métricas infladas). Primeira plataforma: Android (Java). Depois: backend Spring Boot com
contas e sincronização; e, mais tarde, iOS (Swift/SwiftUI) consumindo a mesma API.

O HEVY é referência **conceitual** apenas. Não copiamos código, textos, imagens, GIFs, banco de
exercícios, identidade visual ou layout.

## 2. Princípios de produto

1. **Offline-first.** Toda função essencial funciona sem internet. O banco local é a fonte de verdade
   durante o uso. A rede serve exclusivamente às atualizações opcionais da ADR-0056.
2. **Nada se perde.** Séries são persistidas no momento em que são registradas. Treino em andamento
   sobrevive a fechamento do app, morte do processo e reinício do aparelho.
3. **Histórico é imutável por padrão.** Uma sessão realizada guarda snapshots suficientes para
   continuar correta mesmo se o template ou o exercício mudarem depois.
4. **Planejado ≠ realizado ≠ sugerido.** Os três valores coexistem e nunca se sobrescrevem.
5. **Métricas honestas.** Quando um número não pode ser calculado com correção (ex.: volume de
   exercício com peso corporal sem peso corporal conhecido), ele não é inventado — é omitido e a
   omissão é informada.
6. **Poucos toques durante o treino.** Registrar uma série deve exigir, no caso comum, um toque.
7. **Privacidade.** Peso corporal, bioimpedância, histórico e desempenho são privados e nunca vão
   para logs, analytics, crash reports ou links de compartilhamento.
8. **Dados configuráveis, não codificados.** Grupos musculares, equipamentos, técnicas avançadas e
   conquistas são dados, não constantes espalhadas na UI.

## 3. Glossário

| Termo | Significado |
|---|---|
| **Exercício** | Movimento da biblioteca (ex.: "Supino reto com barra"). Do sistema ou criado pelo usuário. |
| **Grupo / subgrupo muscular** | Hierarquia anatômica (ex.: Costas → Latíssimo do dorso). |
| **Treino (template)** | Plano reutilizável: lista ordenada de exercícios com séries planejadas. |
| **Sessão** | Execução real de um treino em uma data. Histórico. |
| **Série planejada** | Meta do template (ex.: 8–10 reps, 40 kg). |
| **Série realizada** | O que o usuário efetivamente fez e confirmou. |
| **Valor sugerido** | Pré-preenchimento (em geral, da sessão anterior). Só vira "realizado" quando confirmado. |
| **Técnica** | Método de treino (drop-set, rest-pause, supersérie...). Dado configurável. |
| **Grupo de exercícios** | Exercícios ligados (supersérie, bi-set, tri-set, giant set). |
| **Rotina** | Cronograma semanal fixo ou ciclo de N dias com treinos e descansos. |
| **Slot** | Uma posição da rotina (um dia: treino X ou descanso). |
| **Volume (de carga)** | Σ carga efetiva × repetições das séries elegíveis (ver §9). |
| **PR** | Recorde pessoal detectado automaticamente (ver §10). |

## 4. Funcionalidades e fases

Os IDs abaixo são usados no ROADMAP, nos commits e nos testes. Estado atualizado em
[ROADMAP.md](ROADMAP.md).

### 4.1 Biblioteca de exercícios (Fase 1)
- **LIB-01** Listar exercícios ativos do sistema e do usuário.
  - O catálogo empacotado vigente (`v3`) traz **81 exercícios do sistema** distribuídos pelos
    13 grupos / 38 subgrupos musculares e 14 tipos de equipamento (sem alterar `load_basis` ou
    `implement_count` para além de `TOTAL` × 1 em exercícios sem carga externa).
- **LIB-02** Busca rápida por nome e apelidos, tolerante a maiúsculas/minúsculas, acentos e trechos
  do nome ("supino", "SUPINO", "súpino" e "pino" encontram "Supino reto com barra").
- **LIB-03** Filtros combináveis: grupo, subgrupo, equipamento e papel do músculo
  (principal / secundário / ambos). O **subgrupo é escolhido por imagem**: ao selecionar um grupo,
  aparece uma linha com uma silhueta por parte, com aquela parte acesa, e o nome embaixo. A
  primeira opção é o **grupo inteiro**, que acende tudo o que suas partes acendem. O motivo é o
  próprio problema: "vasto medial" e "semitendinoso" são nomes que quem está começando não conhece,
  e uma lista só de nomes torna o filtro inútil justamente para quem mais precisaria dele.
- **LIB-04** Detalhe: descrição, instruções, dicas, erros comuns, observações, equipamentos, músculo
  principal em destaque e secundários em seção menor.
- **LIB-05** Mídia: ≥ 2 imagens (posição inicial/final) quando disponível; animação curta opcional
  (ver ARCHITECTURE §9).
- **LIB-06** Exercícios personalizados do usuário (`owner_user_id` preenchido; sem migração).
  - **O que é obrigatório e o que é derivado:** nome não vazio e ao menos um músculo **principal**
    (o primeiro escolhido aparece em destaque na biblioteca); apelidos, músculos secundários,
    equipamentos e detalhes são opcionais. Um músculo nunca aparece nos dois papéis ao mesmo
    tempo (principal vence).
  - **Honestidade do tipo de registro:** opções de base de carga (`TOTAL` vs. `PER_IMPLEMENT`) e
    quantidade de implementos só aparecem e só contam para tipos com carga externa (`WEIGHT_REPS` e
    `WEIGHT_DURATION`). Em peso corporal, repetições ou duração o domínio normaliza para `TOTAL` ×
    1 implemento para nunca afirmar carga por implemento onde não existe carga.
  - **Exercícios do sistema são somente leitura:** "Editar" e "Excluir" no detalhe só existem para
    exercícios do próprio usuário, e a camada de dados também recusa alterações em exercícios do
    sistema ou de outro usuário.
  - **Exclusão lógica sem perda de histórico nem de estatística:** excluir tira o exercício da
    biblioteca (e da seleção ativa do seletor de treino) sem apagar vínculos de músculo/equipamento:
    templates salvos continuam abrindo, sessões passadas mantêm seus snapshots, a tela de progresso
    do exercício (PRG-03) cai para o nome do último snapshot, e as séries por grupo muscular
    (PRG-04) seguem contando os treinos passados.
  - **Proteção contra re-seed do catálogo:** atualizações do catálogo do sistema (`CatalogSeeder`)
    usam `WHERE owner_user_id IS NULL`, preservando exercícios e técnicas do usuário ativos,
    visíveis e com seus vínculos intactos.

### 4.2 Treinos / templates (Fase 2)
- **TPL-01** Criar, editar, duplicar, arquivar e excluir treinos (exclusão lógica; histórico preservado). Arquivar: §6.3.1.
- **TPL-02** Adicionar exercícios pela biblioteca (seleção múltipla). Padrão ao adicionar: **3 séries × 12 repetições**, descanso padrão do app (90 s).
- **TPL-03** Por exercício: séries planejadas (reps fixas ou faixa 8–10, carga opcional), descanso,
  observações permanentes ("Banco no terceiro encaixe").
- **TPL-04** Reordenar exercícios (arrastar e soltar).
- **TPL-05** Técnicas por série (aquecimento, drop-set...) e grupos (supersérie...).
- **TPL-06** Observações do treino (permanentes, diferentes das observações de uma sessão).

### 4.3 Treino em andamento (Fase 3)
- **ACT-01** Uma tela com **todos** os exercícios em cards expansíveis; a ordem planejada não é obrigatória.
- **ACT-02** Por série: planejado, anterior (discreto/translúcido) e atual (campos editáveis).
- **ACT-03** Pré-preenchimento com a última sessão (configurável), distinguindo sugerido de confirmado.
- **ACT-04** Adicionar/remover séries, marcar concluída, aquecimento, técnica, observação da série e do exercício na sessão.
  A observação da ficha permanece separada da anotação feita naquele treino.
  Cada exercício e série aceita até 1.000 caracteres. O ícone mostra a presença
  de uma nota, a remoção pede confirmação e o rascunho é preservado ao girar
  a tela. O histórico exibe as anotações da sessão encerrada em modo de leitura.
- **ACT-05** Cronômetro geral baseado em timestamps; pausa/retomada com intervalos registrados.
- **ACT-06** Descanso automático ao concluir série; +15 s / +30 s / −15 s; alerta configurável (som, vibração, notificação).
- **ACT-07** Notificação persistente de treino em andamento com cronômetro e ações Pausar/Abrir.
- **ACT-08** Recuperação: "Você possui um treino em andamento. [CONTINUAR]".
- **ACT-09** Finalizar: validar séries parcialmente preenchidas (nunca descartar silenciosamente) e mostrar resumo.

**Implementado (27/09/2026, registro por lado em 28/09, pré-preenchimento configurável em
29/11/2026):** ACT-01, ACT-02, ACT-03, ACT-04 (exceto segmentos — nota: drop-set já existe),
ACT-05, ACT-06, ACT-07, ACT-08 e ACT-09. O pré-preenchimento (ACT-03) vem ligado de fábrica e é
configurável em Configurações (`prefill_from_previous`): quando ligado, sugere a sessão anterior;
quando desligado, mantém "Anterior:" visível como referência (ACT-02) e sugere apenas o plano fixo.
Em qualquer caso, sugestão nunca vira resultado sem confirmação do usuário e uma faixa planejada
(8–10) **nunca** pré-preenche nem inventa repetições — escolher 8 pelo usuário seria inventar um
resultado. Falta validar em aparelho a notificação, o serviço em primeiro plano e o alerta com a
tela apagada.

### 4.4 Histórico e resumo (Fase 4)
- **HIS-01** Resumo: nome, data, horário, duração total e efetiva, pausas, exercícios, séries, repetições, volume, recordes, comparação, medalhas, avaliação subjetiva opcional (1–5).
- **HIS-02** Calendário com dias treinados; tocar numa data abre as sessões do dia.
- **HIS-03** Sessão antiga em detalhe, a partir dos snapshots (nunca do template atual).
- **HIS-04** Tabela de comparação Exercício | Anterior | Atual | Variação (↑ ↓ =), expansível série a série.

- **HIS-06** **Avaliação 1–5** no resumo que aparece ao finalizar: "Como foi o treino?". É
  **opcional**, e tocar no número escolhido de novo tira a avaliação — ausência de nota não é
  nota zero. Grava **a cada toque**, não ao fechar: o diálogo também fecha no botão voltar, e
  uma nota esperando na memória sumiria sem avisar (ADR-0031). Nota fora de 1–5 é recusada em
  vez de gravada.
  - **Avaliar depois** pela tela da sessão: o mesmo controle de 1 a 5 aparece no detalhe de
    qualquer sessão concluída, já marcado com a nota guardada, e aceita mudar ou tirar. Ninguém
    avalia todo treino na hora em que ele acaba — o diálogo do fim é dispensado na saída da
    academia com a mesma frequência com que é respondido.
  - Se a gravação **falhar**, a tela volta para a nota que está no banco e avisa. Uma estrela
    acesa que não existe no banco é o app afirmando algo que não é verdade.
  - **Observação em texto** da sessão, no mesmo card: campo livre ("Como foi, o que doeu, o que
    mudar da próxima vez…"). Grava quando o campo **perde o foco** e quando a **tela pausa** —
    nunca a cada tecla, que seria uma transação por caractere num texto que não é resultado de
    nada. O que ainda está sendo digitado quando o processo morre se perde, que é exatamente a
    regra que a ADR-0031 já dá para texto em digitação (e a §6.5 para valores não confirmados de
    uma série). Texto em branco é **nenhuma** observação, gravado como `NULL`: "apaguei a minha"
    e "nunca escrevi" têm de continuar sendo a mesma coisa. Abrir e sair da tela sem mudar nada
    **não grava** — visitar não é editar, e gravar marcaria a linha para sincronizar à toa.
- **HIS-05** **Excluir uma sessão do histórico**, pelo menu da linha, com confirmação que nomeia
  a sessão. Ela sai da lista e deixa de contar nos números; o treino que a gerou continua em
  Treinos. Exclusão é **soft** (`deleted_at`), para poder ser sincronizada. Não fere a
  imutabilidade: a sessão sai inteira, nada que ela registrou é reescrito (ADR-0041).
  Uma sessão excluída **deixa de ser o "anterior"** de qualquer outra: o ponteiro é congelado no
  início (ADR-0033), mas se ele ainda **conta** é perguntado em cada leitura. Quem disse que aquele
  treino não aconteceu não deve ver o app sugerindo uma carga tirada dele.
- **HIS-02** **Calendário do mês** acima da lista: cada dia com pelo menos uma sessão concluída
  aparece marcado, e tocar nele deixa na lista só as sessões daquele dia. Tocar no mesmo dia de
  novo, ou em "Ver todas", mostra o histórico inteiro — o gesto que filtra é o que desfiltra, e o
  filtro não tem como ficar preso. Tocar num dia **sem** treino responde "Nenhuma sessão neste
  dia" em vez de deixar a tela vazia, que se lê como defeito.
  - O dia é o `local_date` gravado pela sessão, **nunca** derivado de `started_at`: um treino às
    23:30 em São Paulo é daquele dia mesmo depois que o telefone muda de fuso (§11).
  - As setas param onde o treino para — do mês da sessão mais antiga ao da mais recente, incluindo
    sempre o mês atual. O limite é a **última sessão**, não hoje: um aparelho com o relógio
    adiantado grava um dia no futuro, e parar em hoje esconderia essa sessão em vez de mostrá-la.
  - Mudar de mês limpa o filtro de dia: as linhas não podem continuar mostrando um dia que a grade
    acima não tem mais.
  - A grade e a lista saem da **mesma** emissão (a mesma LiveData, mapeada), não de duas consultas.
    É estrutural, não testável aqui: os testes rodam com executores síncronos, onde duas consultas
    também pareceriam consistentes.

- **HIS-04 (parte por exercício)** Abaixo dos totais, **exercício por exercício**: volume, séries e
  repetições de cada um ao lado do mesmo exercício da sessão anterior, e um botão que abre a
  comparação **série a série**.
  - Os exercícios se emparelham pelo **exercício em si**, e pela *n*-ésima vez que ele aparece
    quando o treino o repete — nunca pela posição, porque reordenar um treino não muda o que cada
    exercício é.
  - Três listas, não uma: o que estava nas duas sessões é comparado; o que **só** está nesta é
    nomeado ("Só nesta sessão: …") em vez de comparado com zero, que anunciaria como ganho o
    simples fato de ser novo; o que estava **só na anterior** também é nomeado — trabalho que a
    pessoa deixou de fazer é exatamente o que ela iria querer saber.
  - As séries se emparelham por ordem **entre as séries válidas** (§11): um aquecimento a mais hoje
    não desloca todas as linhas. Aquecimento não é comparado — não é resultado.
  - Cada lado é lido com o **snapshot da própria sessão**. O mesmo exercício pode ter sido
    registrado com halteres antes e com barra agora: 20 kg por halter e 20 kg na barra não são a
    mesma medida, e a linha de antes continua dizendo "/halter".
  - Série **não feita** conta como zero: o trabalho não foi feito, e isso é uma medição. Série que
    **não existe** do outro lado não gera variação nenhuma — o traço já diz o que houve.
  - Exercício **sem carga** (peso corporal, por tempo) não mostra linha de volume: "= igual" ali
    leria como "a mesma quantidade de carga", quando carga não é o que se mediu.

**Implementado (28/09/2026):** HIS-01 (menos recordes e medalhas, que dependem das Fases 5 e 7),
HIS-03 e a comparação de sessão do HIS-04. **HIS-02 (calendário) foi feito em 05/10/2026, e a
comparação por exercício do HIS-04 em 05/10/2026.**

A comparação do resumo é com a **sessão anterior do mesmo template**; a comparação série a série
continua sendo a do ponteiro congelado no início da sessão (a última sessão concluída que tem aquele
exercício, de qualquer treino — ADR-0033). São perguntas diferentes e ficam separadas de propósito.

O percentual só aparece quando o valor anterior é **maior que zero**: `MetricChange.hasPercent()`
responde isso e `MetricChange.percent()` **lança exceção** se ninguém perguntou. Uma tela que
esquecer quebra um teste, em vez de imprimir um número que o usuário acreditaria.

A lista **não mostra volume de carga**, e isso é decisão de produto, não esquecimento: calcular
volume com honestidade exige aplicar as regras do §9 série a série, ou seja, ler o histórico inteiro
para desenhar uma tela. O volume fica na tela da sessão, calculado pelo mesmo código que o calculou
quando o treino foi finalizado.

**Método e edição do grupo implementados (27/11/2026).** Um grupo pode declarar o que ele é —
**supersérie, bi-set, tri-set ou giant set** —, escolhido na folha que o cria e trocável depois por
"Editar grupo…" no menu do card.

- **O método é do grupo, então aparece em todos os cards dele.** Repetido de propósito: cada card
  precisa dizer do que faz parte sem obrigar a rolar até o outro. O leitor de tela ouve o nome e a
  letra ("Supersérie, método do grupo A"), nunca só a sigla.
- **Editar não mexe em quem está dentro nem na letra.** Tirar ou pôr alguém é desagrupar e agrupar
  de novo — e isso muda a letra, porque ela é derivada. Oferecer caixas de seleção na mesma folha
  faria o app religar o treino em silêncio, então a folha explica em vez de oferecer.
- **Só métodos de escopo GROUP são oferecidos.** Drop-set e aquecimento são de série; mostrá-los
  ali seria o app afirmar que um grupo pode ser um drop-set.
- **Sem método continua sendo um grupo**: tirar o método deixa um agrupamento simples, com a letra
  e o descanso de rodada intactos.
- Como criar, **editar grava na hora** e não espera o "Salvar" do treino (ADR-0038), e a folha
  avisa isso antes de confirmar.

### 4.5 Progresso (Fase 5)
- **PRG-01** Gráficos de carga, volume e repetições por exercício e do treino.
- **PRG-02** Filtros: últimas 5, 10, 30 sessões, período personalizado, todo o histórico.
- **PRG-03** Tela de progresso por exercício (histórico, maior carga, volume, PRs, gráfico).
- **PRG-04** Estatísticas semanais/mensais e por grupamento muscular.
- **PRG-05** Registro de peso corporal e gráfico em **Progresso → Peso corporal**.
  A pessoa informa o peso na unidade escolhida em Ajustes. O app registra a hora local
  nesse instante, aceita ponto ou vírgula decimal e guarda o peso com precisão de grama.
  O histórico mostra a unidade e mantém a hora original mesmo após mudança de fuso.
  O gráfico ordena medições no tempo e surge a partir da segunda. Excluir exige
  confirmação. O peso registrado não entra nas contas de volume de treino.

**PRG-04 implementado (07/10/2026)** na aba **Progresso**: uma semana ou um mês por vez, com setas
que param onde o treino para.

- **Totais do período:** treinos, séries feitas, repetições, volume de carga e tempo efetivo. Tudo
  calculado pelo mesmo `SessionVolume` que a tela de finalização usa — e, como lá, o período diz
  quantas séries **não** entraram no volume (§9).
- **Séries por grupo muscular**, e **dois números, nunca um**: quantas o grupo recebeu como
  **principal** e quantas como **auxiliar**. Não há peso honesto para um músculo auxiliar — somar
  com peso 1 afirmaria que o tríceps trabalhou tanto quanto o peito no supino, e com peso ½ seria
  um número que o app inventou. Os dois aparecem lado a lado e quem lê decide.
  - Papel que **não aconteceu não é dito**: um músculo sem trabalho auxiliar não fala de trabalho
    auxiliar (além de que a regra do CLDR para pt põe zero no singular, e "0 série" estaria errado
    duas vezes).
  - **Sem volume em kg por músculo.** Os 400 kg de um supino não são "400 kg de peito + 400 kg de
    tríceps", e não existe divisão honesta. Séries por músculo por semana é o número que o treino
    usa de verdade, e é um que este app consegue afirmar sem adivinhar.
  - **Aquecimento fora** (§6.2), e o total de séries diz quantas eram de aquecimento, para os dois
    números fecharem. Os números por músculo **não somam** as séries feitas e não podem: uma série
    de supino conta para o peito *e* para o tríceps. É "quanto cada músculo recebeu", não uma
    divisão das séries em pilhas.
  - **Drop-set conta como UMA série** (ADR-0037), senão a figura de séries por semana — que é
    exatamente a que as pessoas usam para ajustar o treino — inflaria.
  - O grupo é o **grupo**, não o subgrupo: um exercício que cita latíssimo e romboides fez **uma**
    série de costas. Quando o mesmo grupo aparece com papéis diferentes no mesmo exercício, o papel
    **principal** vence — senão a mesma série cairia nas duas colunas da mesma linha.
  - O mapa muscular é lido da **biblioteca de hoje**, não do snapshot da sessão: classificação não é
    medição, e corrigir o catálogo deve poder corrigir as semanas passadas também.
- **Período vazio** entre dois com treino diz "Nenhum treino neste período" em vez de uma coluna de
  zeros; **sem histórico nenhum** é outra coisa e tem o seu próprio estado.
- O dia é sempre o `local_date` **vivido**, e "hoje" é o dia **onde a pessoa está** — não o dia do
  relógio, que é UTC (ver `ui/common/Today`).

**PRG-03 implementado (26/11/2026)**, alcançado pelo botão **"Ver meu progresso"** no detalhe do
exercício. Um exercício por vez, do primeiro dia ao último.

- **Histórico de recordes.** A tela deriva os recordes atuais e sua evolução das mesmas
  sessões. O botão “Mostrar histórico de recordes” abre dez entradas por página, mais novas
  primeiro. A janela do gráfico não restringe essa lista. Um exercício repetido no mesmo
  treino contribui com todos os blocos para um único ponto e um único volume de sessão.
  A primeira medição elegível de cada métrica é uma base. Só uma melhora estrita gera
  outro registro. Os empates preservam a data anterior (ADR-0045).
- **A carga é dita na base em que foi registrada** (§6.4): "20 kg/halter" e "20 kg" são o mesmo
  número e trabalhos diferentes. Por isso a base viaja com o recorde e com cada sessão — ela é do
  snapshot daquela sessão, e o mesmo movimento pode ser halteres num mês e barra no outro. Os
  recordes de **volume** carregam "sem base" e é verdade: volume é soma de carga **efetiva**, já
  dobrada onde a §9 manda dobrar.
- **"Mais reps com a carga X" é chaveado por (gramas, base)**, não por gramas. Juntar os dois faria
  a tela publicar as repetições de uma sessão sob o peso de outra.
- **Empate não é recorde** e a **primeira vez diz que é a primeira vez** ("primeira vez" ao lado do
  número), para a tela não parabenizar ninguém por ter aparecido.
- **Nada sai em silêncio.** A lista de cargas mostra cinco e **conta em voz alta** quantas ficaram
  fora. Um exercício **sem carga** diz que não tem recorde de carga nem de volume, em vez de
  imprimir "0 kg" três vezes — zero seria uma medição.
- **O selo "Recorde"** marca só as sessões que detêm um dos três recordes de destaque. Os
  detentores de "mais reps naquela carga" ficam fora de propósito: existe um por carga distinta,
  então quase toda sessão teria selo e o selo deixaria de significar algo. A palavra carrega o
  sentido e a cor só reforça.
- **Uma leitura só.** O histórico é imutável (ADR-0036): nada muda embaixo da tela, então não há
  segunda emissão para esperar nem estado meio pronto para desenhar. "Nunca fiz este exercício" e
  "não consegui ler o banco" são estados **diferentes** — mostrar o primeiro quando foi o segundo
  seria o app inventando uma resposta.
- **Um exercício que sai da biblioteca mantém o nome na tela**: o histórico é imutável e nada sai
  dele, então o título cai para o nome do último snapshot. Só o título — todo número continua
  vindo do snapshot da sua própria sessão.

**PRG-02 implementado (26/11/2026)**, em duas partes: **últimas 5 / 10 / 30 / Tudo** na tela por
exercício, e o **período personalizado** na aba Progresso, ao lado de Semana e Mês.

- **A janela fica embaixo dos recordes, e isso é a regra desenhada.** Ela delimita a lista (e o
  gráfico da PRG-01) e **nunca** os recordes: "seu melhor nas últimas cinco sessões" não é um
  recorde, e recalcular os três por janela seria publicar uma afirmação diferente sob a mesma
  palavra. A legenda dos recordes diz "independente do filtro abaixo".
- **A tela abre em "Tudo".** Abrir já filtrando seria responder uma pergunta que ninguém fez, e a
  contagem do que ficou de fora só é honesta depois que alguém escolheu deixar de fora.
- **Janela que não esconde nada é oferecida morta** (desabilitada e esmaecida): com sete sessões,
  "últimas 10" mostra exatamente o que "Tudo" mostra. Mesma regra das setas do calendário — um
  controle que parece vivo e não faz nada é lido como defeito.
- **"Últimas" significa últimas**, e a lista diz "Mostrando as últimas 5 de 7 sessões." quando
  esconde algo. Trocar a janela não lê o banco: ela recorta uma lista que já está na memória.
- **O período personalizado** (botão "Período") abre o seletor de intervalo do Material, já
  preenchido com o que está na tela. Ele é o único tipo de período que **não dá para deduzir** do
  dia mostrado — precisa de duas datas —, então o botão não troca nada sozinho: pergunta, e só
  muda se vierem datas. Cancelar devolve o botão ao período que está de fato na tela.
  - **Duas datas ao contrário são o mesmo intervalo** (quem escolhe o dia 20 e depois o 10 quis os
    dias entre eles).
  - **As setas andam o tamanho do próprio intervalo**: seis dias para trás de um intervalo de seis
    dias. Andar uma semana responderia sobre um período que ninguém pediu.
  - **O seletor do Material fala em milissegundos UTC**, sempre, qualquer que seja o fuso do
    aparelho. Ler isso com o fuso do telefone transforma 20 de outubro em 19 para quem está a
    oeste de Greenwich — quase todo o Brasil. A conversão mora num lugar só (`ui/common/PickedDays`)
    e tem teste, porque este app já entregou um bug exatamente dessa forma.

**PRG-01 implementado (26/11/2026)**, desenhado em `Canvas` sem biblioteca nenhuma — **ADR-0042**.
Dois gráficos, a mesma `View`: um **por exercício** (nesta tela) e um **do treino** (na aba
Progresso, sessão a sessão dentro do período escolhido).

- **Uma medida por vez** — carga, volume ou repetições — escolhida por botão. Nunca dois eixos Y:
  o alinhamento entre duas escalas é arbitrário, e o gráfico inventaria uma correlação que não
  está no dado. Com uma série só não há legenda, então o **título do gráfico diz o que está
  desenhado**, inclusive a base ("Maior carga por sessão, por halter").
- **Uma cor só, e o recorde marcado por halo** — forma, não cor. Saiu de medição: a `colorPrimary`
  e a `colorTertiary` deste app, como duas fatias de gráfico, **reprovam** no piso de visão normal
  (ADR-0042).
- **Quando não há linha honesta, há uma frase.** Uma sessão não é tendência. Um exercício de peso
  corporal não tem volume de carga (§9). E um exercício registrado em **bases diferentes** — por
  halter numa época, total noutra, o que acontece se o catálogo for corrigido — não tem linha de
  carga: 20 kg por halter e uma barra de 20 kg são o mesmo número e o dobro do trabalho. Volume e
  repetições seguem comparáveis e seguem desenhados.
- **Repetições não têm halo**: a §10 não define recorde de repetições *por sessão* (o dela é por
  carga), e desenhar um seria inventar um recorde.
- **Toque no lugar de hover**, com a coluna inteira como alvo, e a linha de texto embaixo do
  gráfico começa já lendo a sessão mais nova — nunca em branco. O gráfico também **fala**: um
  `Canvas` é invisível para o leitor de tela, então ele descreve o que desenha.
- **A janela da PRG-02 vale para o gráfico**, como vale para a lista.
- **No gráfico do treino as medidas são outras: volume, séries e repetições — não carga.** Um
  treino é vários exercícios, e o peso mais alto de um treino de agachamento e rosca é um fato
  sobre o agachamento, não sobre o treino. Não existe "carga de uma sessão" honesta para plotar.
  Os pontos saem da **mesma leitura** que os totais logo acima deles, então um ponto e um total
  nunca são duas opiniões sobre as mesmas séries. E o período inteiro sem volume (uma semana só
  de peso corporal) diz isso, em vez de desenhar uma reta no zero.

### 4.6 Rotinas, metas e notificações (Fase 6)
- **ROU-01** Rotina semanal fixa (segunda → Push...).
- **ROU-02** Ciclo de N dias independente do dia da semana (ex.: A, B, C, descanso, D, E, descanso).
- **ROU-03** Próximo treino na tela inicial, com ações: iniciar, adiantar, pular, remarcar, treino diferente — sempre com confirmação quando o cronograma muda.
- **ROU-04** Notificação "Treino de hoje: Pull" (liga/desliga, horário, antecedência).
- **ROU-05** Metas (ex.: 4 treinos por semana) e sequências (aderência ≠ consistência — §12).
  - **Implementado em 21/12/2026.** A tela inicial mostra o próximo treino e abre
    a rotina. Há prévia de sete dias, criação e arquivamento, ajuste do ciclo,
    substituição e treino extra. A meta é opcional. Os lembretes são locais e
    aproximados (ADR-0046). A revalidação da entrega no telefone está pendente.

### 4.7 Conquistas (Fase 7), Backend (Fase 8), Sync (Fase 9), Compartilhamento (Fase 10), Dados corporais (Fase 11)
Descritos em §13–§16 e nos documentos [SYNC.md](SYNC.md) e [ARCHITECTURE.md](ARCHITECTURE.md).

## 5. Biblioteca: modelo de músculos

- Hierarquia flexível: um nó muscular pode ter pai (`parent_id`). Hoje usamos **dois níveis**
  (grupo → subgrupo); o esquema permite mais níveis no futuro.
- Grupos iniciais: peito, costas, ombros, bíceps, tríceps, antebraço, quadríceps, posteriores de
  coxa, glúteos, adutores, panturrilhas, abdômen, lombar.
- "Costas" é subdividida (latíssimo do dorso, trapézio superior, trapézio médio/inferior, romboides,
  redondo maior). Eretores da espinha ficam no grupo **Lombar** para não duplicar o conceito.
- Um exercício tem 1+ músculos **principais** (o primeiro é o destaque) e 0+ **secundários**. Cada
  vínculo aponta para um grupo ou subgrupo.
- Filtro por grupo inclui seus subgrupos. O filtro de papel decide se considera principal,
  secundário ou ambos.

## 6. Treinos, séries e técnicas

### 6.1 Séries
Cada série (planejada ou realizada) pode ter: número/posição, tipo (normal, aquecimento, técnica),
carga, repetições (ou faixa), duração, descanso, status, horário de conclusão e observação.

### 6.2 Técnicas avançadas (dados, não enum)
Cada técnica tem: **código curto** (badge), nome, descrição, instrução, **escopo** e parâmetros
opcionais.

| Escopo | Técnicas iniciais (código) |
|---|---|
| Série | Aquecimento (`AQ`), Drop-set (`D`), Rest-pause (`RP`), Myo-reps (`MR`), Cluster (`CL`), Até a falha (`F`) |
| Exercício (sequência de séries) | Pirâmide crescente (`PIR`), Pirâmide invertida (`PIV`) |
| Grupo de exercícios | Supersérie (`SS`), Bi-set (`BI`), Tri-set (`TRI`), Giant set (`GS`) |

Regras dos códigos: únicos, maiúsculos, 1–3 caracteres, **sem colisão com o badge de recorde
(`PR`)** e sem ambiguidade com rótulos de grupo (A1, A2 — letra + número). Ao lado do badge, um
ícone ⓘ abre a explicação da técnica (o que é + como registrar). Aquecimento não conta para volume
nem PRs (`counts_as_working_set = 0`).

As 12 técnicas são dados em `training_technique`. O editor permite escolher o
método da série, do exercício e do grupo. O seletor de pirâmide crescente ou
invertida explica a técnica e mantém as repetições e cargas digitadas. A escolha
vale para o bloco específico. O treino em andamento e o histórico mostram a
técnica registrada quando a sessão começou (ADR-0049).

Técnicas com várias etapas (drop-set, rest-pause, myo-reps, cluster) registram cada etapa como um
**segmento** da mesma série (ex.: 40 kg × 10 → 30 kg × 8 → 20 kg × 6).

### 6.3 Grupos (supersérie etc.)
Exercícios de um template podem pertencer a um grupo com rótulo (A, B...) e técnica de grupo.
Exibição: A1 Supino, A2 Crucifixo. O descanso automático ocorre após o **último** exercício da
rodada do grupo.

**Implementado no banco e no editor de grupos.** O esquema entrou na **versão 4**
(`template_exercise_group`, `session_exercise_group`, colunas `group_id`).

Regras decididas ao implementar:

- **O descanso é da RODADA.** Começa quando **nenhum exercício do grupo ainda deve** a série daquela
  rodada — não quando o "último por posição" termina. A leitura literal quebraria a ACT-01, que diz
  que a ordem planejada não é obrigatória: quem faz A2 antes de A1 nunca descansaria. Série **pulada**
  também encerra (não se deve mais nada); só `PENDING` segura a rodada.
- **Grupo desigual não trava.** Um exercício com menos séries que o índice da rodada não deve nada,
  então 3×A1 com 2×A2 descansa em todas as rodadas.
- **Etapa não é rodada.** Os segmentos de um drop-set ficam dentro da série (ADR-0037), então um
  drop-set dentro de uma supersérie é **uma** rodada e as etapas não deslocam o índice.
- **Rótulos são derivados, não digitados.** A, B, C seguem a ordem do primeiro exercício de cada
  grupo no treino. Criar um grupo antes de outro renumera; apagar o A faz o B virar A. Dois grupos
  nunca compartilham rótulo. A **sessão guarda o rótulo que valia no dia**.
- **Grupo tem no mínimo 2 exercícios.** Um grupo que cai para 1 (por exemplo, o editor removeu o
  outro exercício) é **desfeito**, e o exercício que sobra fica sem grupo. Técnica × tamanho
  (SS/BI = 2, TRI = 3) **não** é cobrado.
- **Salvar e duplicar um treino preservam os grupos.** Os dois caminhos reescrevem os exercícios a
  partir de um rascunho que não conhece grupos; sem tratar isso, qualquer edição desagrupava tudo e
  duplicar perdia as superséries em silêncio.
- **Uma confirmação que não inicia descanso encerra o que estiver correndo.** O descanso é da sessão,
  não do exercício: sem isso o alerta da rodada N tocaria no meio da rodada N+1.

**Rodada é rodada de séries válidas.** Aquecimento fica fora: contá-lo parearia o aquecimento de
um exercício com a primeira série de verdade do outro, encerraria a rodada ali e dispararia o
descanso do grupo depois de um aquecimento — e todas as rodadas seguintes ficariam deslocadas
pelo número de aquecimentos daquele exercício. Confirmar um aquecimento num grupo não inicia
descanso de rodada (corrigido em 03/10/2026).

### 6.3.1 Arquivar um treino (implementado em 28/11/2026)

Um treino que saiu da rotina mas não deve ser perdido é **arquivado**, não excluído. Arquivar não é
editar: o treino guarda **todos** os exercícios, séries, grupos e observações, e as sessões já
treinadas a partir dele continuam intactas no histórico — elas têm os próprios snapshots
(ADR-0036). Desarquivar devolve o treino exatamente como ele estava.

Regras que a tela cumpre, pela razão de sempre (**nada desaparece em silêncio**):

- **Arquivar tira o card da lista, então a lista tem de dizer para onde ele foi.** O Snackbar diz
  "Treino arquivado" e oferece **Desfazer**; a toolbar passa a mostrar quantos estão arquivados
  ("1 arquivado", "2 arquivados"), e é por ali que se chega à outra lista.
- **A entrada da toolbar só existe quando há algo atrás dela.** Com zero arquivados ela não
  aparece — um botão que abre uma lista vazia só ensina a não tocar nele. Na lista de arquivados
  ela vira "Ativos", sempre, inclusive quando o último treino é desarquivado: senão a lista vazia
  seria um beco sem saída.
- **A lista de arquivados se identifica.** O título da toolbar é "Treinos" nas duas, então a lista
  arquivada abre com uma barra dizendo o que é e que esses treinos ficam fora de Meus treinos.
- **"Novo treino" sai de cena na lista de arquivados**, porque criaria na lista que não está à
  vista.
- **Um treino arquivado não oferece treinar, editar nem duplicar.** Para usar, desarquive primeiro.
  Duplicar ali criaria uma cópia **ativa** enquanto o usuário olha os arquivados, e a cópia
  apareceria em lugar nenhum — exatamente o desaparecimento silencioso que arquivar existe para
  evitar.
- **Arquivado ≠ excluído.** Um treino excluído não está em nenhuma das duas listas, e arquivar um
  treino já excluído não faz nada.
- **Os mais recém-arquivados vêm primeiro.** O que acabou de ser guardado é o que alguém mais
  provavelmente está procurando.

Sem migração: a coluna `workout_template.archived_at` existe desde a v1 e **todas** as leituras já
a filtravam; faltavam a escrita e um jeito de **ver** o que foi arquivado.

### 6.4 Carga: halteres, unilateral e peso corporal
- **Halteres (dois implementos):** registra-se o peso **de cada halter** ("12 kg por halter"). A UI
  nunca exibe 24 kg como se fosse a carga da série.
- **Unilateral:** registro conjunto ("10 reps por lado") ou por lado (E 10 / D 9). A opção só
  aparece em exercícios unilaterais. Repetições são sempre contadas **por lado**.

  **Implementado (28/09/2026).** Quando o treino marca o exercício como "por lado", a série mostra
  dois campos (E e D) no lugar do campo único. A regra de confirmação é sobre **o que foi digitado**,
  antes de qualquer sugestão entrar:

  | O que o usuário digitou | O que acontece ao tocar ✓ |
  |---|---|
  | Os dois lados | Grava os dois. |
  | **Só um lado** | **Recusa**, com aviso. Por lado existe justamente para lados **diferentes**: preencher D com o plano quando o usuário digitou E grava um número que ele não fez, e o `FinishReview` chamaria essa mesma série de "parcial" (§8). |
  | Nenhum lado | A sugestão preenche os dois — é o mesmo "fiz o que estava planejado" que o campo único já significa quando é confirmado vazio. |

  O campo combinado e os campos por lado nunca aparecem juntos, e uma série gravada por lado não
  guarda `reps` combinado: o total viria do ramo por lado e o número combinado deixaria de ser
  contado, em silêncio.

  > **Correção de 28/09/2026.** A primeira versão checava "os dois lados" **depois** de adotar a
  > sugestão, então a checagem nunca disparava quando havia o que adotar — a mesma tela (E digitado,
  > D vazio) concluía ou recusava dependendo de o rascunho já ter ido para o banco. O commit que
  > entregou o recurso descrevia o comportamento correto, não o que o código fazia. Um teste escrito
  > contra esta especificação pegou a diferença.

  **Corrige um erro que já estava no app:** dava para marcar "por lado" no treino e registrar no
  campo combinado. O valor ia para `reps`, e como `sideMode` era `PER_SIDE` o domínio **não**
  dobrava — um exercício unilateral contava metade das repetições e metade do volume.
- **Peso corporal:** exercício com rastreamento "peso corporal" aceita carga **adicional** (+10 kg)
  ou **assistência** (−25 kg) como valor com sinal. Sem valor = peso corporal puro. Nenhum número é
  inventado para o peso corporal.
  No treino, a série e cada etapa aceitam assistência independente. A indicação de assistência
  acompanha o planejado, o anterior e o valor registrado. Para teclados sem a tecla de menos,
  **Trocar sinal** alterna entre carga extra e assistência no valor digitado. O botão fica
  desativado para zero, campo vazio ou valor incompleto. Confirmar uma sugestão de assistência
  preserva o sinal. Finalizar com o campo vazio não preenche a carga com a da ficha.

### 6.5 Planejado × realizado × sugerido
- O planejado da sessão é um **snapshot** do template no início da sessão. Alterar o template
  depois não altera sessões passadas.
- A sugestão (em geral, a série equivalente da última sessão daquele exercício) aparece como valor
  pré-preenchido em estilo diferente. Só vira realizado quando o usuário confirma a série.

## 7. Treino em andamento: tempo

- **Cronômetro geral:** `decorrido = agora − início − Σ pausas`. Nunca é um contador incrementado;
  é sempre calculado a partir de timestamps persistidos.
- **Pausa:** cada pausa é um intervalo `[início, fim]` persistido. Durante a pausa, o tempo efetivo
  e o descanso param.
- **Descanso:** ao concluir uma série, grava-se `descanso_termina_em`. Restante = `termina_em − agora`.
  +15 s / +30 s / −15 s ajustam o timestamp. Ao chegar a zero: notificação, som e vibração
  opcionais (configuráveis).
- **Durações no resumo:** total = fim − início; efetiva = total − pausas.

## 8. Finalização

Ao finalizar, séries com dados parciais (ex.: peso preenchido e repetições vazias; série não marcada
como concluída mas com valores) são listadas. O usuário escolhe: concluir as que têm dados, descartar
as vazias ou voltar. Nada é descartado sem confirmação.

A prévia inclui o valor no campo em edição, inclusive quando foi apagado. Sugestões do plano
ou da sessão anterior continuam sendo sugestões. Uma entrada inválida impede o encerramento.
Se uma série ou etapa mudar após o aviso, é preciso rever o treino antes de confirmar a
conclusão ou o descarte. Se houver uma etapa feita ou pronta sob uma série que seria pulada,
o app indica qual série precisa de correção e preserva a digitação (§9.1).

## 9. Volume — definição

Volume de carga de uma série elegível = **carga efetiva × repetições totais**.

- **Série elegível:** concluída, não é aquecimento, carga conhecida e reps > 0.
- **Carga efetiva:**
  - Barra, máquina, polia, smith (base *total*): a carga registrada.
  - Halteres/kettlebells (base *por implemento*): carga registrada × nº de implementos usados
    simultaneamente (2 halteres × 12 kg = 24 kg no **cálculo**; a exibição continua "12 kg por halter").
  - Máquinas: o número mostrado na máquina é usado como está. O volume só é comparável dentro do
    mesmo exercício/máquina — por isso gráficos de progresso são **por exercício**.
- **Repetições totais:** bilateral = reps; unilateral = reps × 2 (conjunto) ou E + D (por lado).
- **Peso corporal:** **excluído do volume de carga**, porque a fração do peso corporal deslocada
  varia por exercício (flexão ≠ barra fixa) e não queremos números falsos. Esses exercícios
  contribuem para séries e repetições. Futuro: fator por exercício configurável, sempre rotulado
  como "estimado".
- **Duração (prancha):** sem volume de carga; contribui com tempo sob tensão.
- **Carga desconhecida:** não entra no volume.
- **Transparência:** totais exibem "N séries não incluídas no volume" quando houver exclusões.
- Cálculo interno em gramas; exibição em kg ou lb.

### 9.1 Segmentos (drop-set, rest-pause) — decidido em 28/09/2026, antes do código

Um drop-set é `40 kg × 10 → 30 kg × 8 → 20 kg × 6`. A pergunta é o que cada etapa faz com os
números. Decisão:

| Métrica | Regra | Por quê |
|---|---|---|
| **Volume** | **Soma de todos os segmentos** (40×10 + 30×8 + 20×6 = 760 kg) | As repetições a 30 kg e a 20 kg **aconteceram**. Contar só a carga do topo descartaria trabalho real, e §9 já proíbe descartar em silêncio. Não é decisão nova: é a regra do §9 aplicada a cada etapa. |
| **Séries** | **Uma.** O drop-set inteiro conta como **1 série** | Um drop-set é uma série levada além da falha em quedas, não três séries. Contar três infla "séries feitas" e estragaria as séries por grupo muscular por semana (Fase 5), que é métrica de treino de verdade. O banco já diz isso: `parent_set_id` faz do segmento um **filho** da série, não um irmão. |
| **Repetições** | **Soma de todos os segmentos** (24) | Foram executadas. |
| **"N séries não incluídas no volume"** | Conta **séries-pai**. Uma série só entra na linha quando o conjunto inteiro (pai + segmentos) deu volume zero | Senão um drop-set com um segmento sem carga apareceria **dentro e fora** do volume ao mesmo tempo. |
| **Recordes** | Cada segmento concluído concorre com sua própria carga e suas próprias reps | O segmento de maior carga vale para "maior carga". Cada etapa usa as repetições da sua própria carga. O gráfico de carga também considera todos os segmentos concluídos. |

A primeira etapa **é** a própria série (a linha com `parent_set_id IS NULL`); as etapas seguintes são
filhas dela. Por isso toda consulta que conta séries continua filtrando `parent_set_id IS NULL` e
continua certa sem mudança — e por isso isto **não precisa de migration**: a coluna existe desde a v3.

**Desfazer uma série desfaz as etapas dela.** Etapa é parte da série: deixá-la marcada como feita
sob uma série desfeita faria o banco dizer que as repetições aconteceram enquanto nenhum total as
conta — e o descanso, que pertence à última etapa, continuaria correndo por um trabalho que foi
desfeito. Os valores digitados permanecem, porque desfazer não é apagar (ADR-0031).

**O descanso vem depois da última etapa, e é o da série.** Um drop-set é uma série, então o
descanso automático é o que a série planejou (ou o da rodada, se ela estiver num grupo) e começa
quando a última etapa é confirmada. Ler o descanso da própria etapa daria zero — a etapa nasce
sem plano — e a série mais cansativa do treino terminaria **sem descanso nenhum**, ainda por cima
cancelando o que a série tinha acabado de iniciar (corrigido em 03/10/2026).

**Ao finalizar, a etapa é resolvida junto com a série** (§8 vale para ela também): etapa com
tudo o que precisa vira **feita**, etapa vazia ou pela metade vira **pulada**, e o diálogo diz
quantas etapas serão resolvidas — em linha separada, porque o drop-set continua contando como
**uma** série. Deixar a etapa pendente dentro de uma sessão encerrada era descarte silencioso:
as repetições aconteceram, não entravam em nada e ninguém era avisado (corrigido em 03/10/2026).

## 10. Recordes pessoais (PRs)

Por exercício, considerando apenas séries elegíveis (§9, exceto que peso corporal conta para PRs de
repetições e carga adicional):

| Tipo | Regra |
|---|---|
| Maior carga | Maior carga registrada (por implemento em halteres; carga adicional em peso corporal) com ≥ 1 rep. |
| Mais reps com a carga X | Maior nº de reps para a mesma carga exata (comparada em gramas). |
| Maior volume de série | Maior carga efetiva × reps em uma série. |
| Maior volume de sessão | Maior soma do exercício em uma sessão. |
| 1RM estimado (futuro) | Fórmula documentada (ex.: Epley), só para ≤ 10 reps, sempre rotulada "estimado". |

- **Empate não é PR.** A primeira ocorrência de um exercício cria uma **linha de base** (sem
  celebração).
- PRs são **derivados** do histórico e podem ser recalculados; o histórico de PRs é preservado
  (cada novo PR é um novo registro calculado sobre as sessões disponíveis).
- A maior carga compara o número registrado em gramas e sempre informa a base. Uma carga
  maior nesse critério, sozinha, não demonstra ganho de força ou volume entre equipamentos.

## 11. Comparação com o anterior

- **Durante o treino:** "Anterior" = a última sessão concluída que contém o mesmo exercício
  (qualquer treino), pareando séries de trabalho pela posição.
- **No resumo:** comparação com a sessão anterior do mesmo template (se houver) e por exercício.
- Indicadores ↑ ↓ = por métrica; percentual só quando o valor anterior é > 0 e as unidades são
  comparáveis. O app **apresenta dados** — não declara que a sessão "foi melhor" por causa de um
  único número.

## 12. Rotinas, aderência e consistência

### 12.1 Tipos
- **Semanal fixa:** slot por dia da semana. Não "desliza".
- **Ciclo de N dias:** sequência de slots (treino ou descanso) a partir de uma **data âncora**,
  repetida indefinidamente, independente do dia da semana. Ex.: `A, B, C, desc, D, E, desc`.

### 12.2 Ajustes (sempre com confirmação e prévia do novo calendário)
Todos são **eventos** registrados (append-only), nunca edição destrutiva do cronograma:

| Ação | Efeito |
|---|---|
| Iniciar o planejado | Cumpre o slot do dia. |
| Adiantar | Traz o próximo treino para o primeiro dia disponível do ciclo, com deslocamento de −k dias. |
| Remarcar / adiar | Desloca o ciclo +k dias a partir do primeiro dia disponível. |
| Pular | Marca o slot de hoje como pulado; o cronograma não se move. |
| Treino diferente | Executa outro treino; o usuário escolhe se **substitui** o planejado (slot cumprido) ou é **extra** (slot continua pendente). |

Nos ciclos, o primeiro dia disponível é hoje ou, se o treino de hoje já foi
concluído ou pulado, amanhã. A prévia e a confirmação rejeitam alterações que
reescreveriam um dia já concluído ou pulado. A gravação também verifica se
algum treino em andamento seria afetado.

### 12.3 Métricas
- **Consistência:** fatos brutos (dias treinados seguidos, treinos por semana, meta semanal).
- **Aderência:** dias em que o **plano (já ajustado)** foi cumprido. Descanso planejado respeitado
  **conta como cumprido**. Na proposta padrão: pular quebra a sequência de aderência; remarcar não
  quebra (é um ajuste consciente), mas fica registrado nas estatísticas.

## 13. Conquistas (Fase 7)

Definições são **dados**: nome, descrição, ícone, categoria (força, consistência, aderência, volume,
experiência, PRs), regra (tipo + parâmetros), níveis (Bronze, Prata, Ouro, Platina) com limiares
configuráveis — inclusive por exercício ("Supino — 80 kg", progresso 76/80 kg). Desbloqueio grava
data e sessão de origem. A animação de desbloqueio é agradável e não intrusiva (não bloqueia o
registro de séries).

**Implementado em 21/12/2026.** Progresso → Conquistas mostra quatro níveis por
definição. O resumo de treino agrupa os níveis da sessão com uma animação breve.
Sessões sem série de trabalho concluída ficam de fora. Contam sessões, dias
distintos, treinos vinculados ao plano, séries, volume conhecido, recordes por
métrica e maior carga total no supino reto com barra. Os valores são marcos
ilustrativos do catálogo. As regras de recorde seguem a §10. O dia da conquista
é o dia original do treino. Remover a sessão muda o progresso e mantém o
desbloqueio, conforme Q5.

## 14. Compartilhamento (Fase 10)

- Compartilha **somente o template**: estrutura, exercícios, séries, reps, descansos, técnicas.
- **Nunca** inclui histórico, peso corporal, bioimpedância ou dados de desempenho.
- Cargas planejadas e observações do template: **não incluídas por padrão** (opção explícita).
- Importar cria **cópia independente** (origem = importado). Alterações do criador não afetam cópias.
- Link/código/QR/deep link com token aleatório, revogável e com expiração opcional.

## 15. Dados corporais (peso: Fase 5; bioimpedância: Fase 11)

Medição com data/hora e métricas opcionais (peso, % gordura, massa gorda, massa muscular, massa
magra, água, gordura visceral e outras). Valores ausentes são aceitos. Métricas são definidas como
dados, pois cada equipamento de bioimpedância fornece um conjunto diferente.

**Progresso → Bioimpedância** aceita uma ou mais leituras preenchidas manualmente.
Registra o horário e fuso local, sem estimar os campos em branco. Peso, massa de
gordura, massa muscular, massa magra e água usam kg ou lb. Os percentuais de
gordura e água aceitam até duas casas, de 0 a 100. O índice visceral é um
inteiro sem unidade. O peso da medição aparece também no histórico de peso.
Só a tela de bioimpedância permite remover o conjunto, após confirmação.
A tela reproduz medições, sem avaliar saúde ou prescrever metas.

A evolução mostra uma medida por vez, em ordem cronológica, com um ponto por
leitura válida. Com uma leitura, mostra o valor e a data. A partir da segunda,
o gráfico permite selecionar a leitura e começa pela mais recente. O histórico
mantém todas as datas, horários, unidades e valores em texto. A tela conta
separadamente as medições sem o campo escolhido e os registros inválidos.

## 16. Configurações

**Backup local.** Exportação e restauração iniciadas pelo usuário. O arquivo
protegido com senha contém o histórico e as medições privadas. Sem envio a
um servidor, recuperação de senha ou mesclagem de dados. A restauração exige
instalação sem dados de uso e mantém as preferências locais do aparelho.
O limite do conteúdo é 8 MiB. A exportação e a restauração recusam notas fora de 1–5,
antecedência de lembrete fora de 0–720 minutos, técnica de exercício sem cadastro
e faixas de repetições planejadas invertidas ou fora de 1–999. Também verificam
os índices dos dias, a sequência da rotina ativa com pelo menos um treino
e sete dias se semanal, a meta de 1 a 14 sessões por semana e a ordem das datas
da meta. Campos opcionais ausentes continuam ausentes. Ver ADR-0052.

Tema (claro/escuro/sistema), unidade (kg padrão; lb suportado), som, vibração, descanso padrão,
tamanho da interface (compacto/padrão/ampliado), notificações, pré-preenchimento pela sessão
anterior, comportamento ao concluir série, conta (futuro).

**Implementado:** tema (aparelho) e, na conta, **descanso padrão (90 s de fábrica, editável)**,
**som** e **vibração** do fim do descanso (ligados de fábrica, conforme decidido em 23/09/2026),
**unidade de carga (`kg` padrão / `lb`, 29/11/2026)** e **pré-preenchimento pela sessão anterior
(ligado de fábrica, editável, 29/11/2026)**. Todas as cargas continuam armazenadas e comparadas em
gramas (ADR-0008); a conversão `kg ↔ lb` acontece apenas na borda de entrada e exibição em todo o
app (editor de treino, folha de séries, treino em andamento, resumo, detalhe da sessão, progresso
por exercício e aba Progresso). As preferências da conta ficam em `user_setting` e vão sincronizar;
o tema, o espaçamento e a opção de notificação de fim de descanso ficam só no
aparelho. Em Ajustes, Compacto, Padrão e Ampliado mudam os espaços entre
elementos. A escala de fontes segue o Android e o alvo mínimo permanece em 48 dp.
O aviso é silencioso e vem desligado. A notificação em andamento usa uma
versão pública sem nome de treino e as ações valem somente para a sessão
que as criou. Som e vibração continuam com seus próprios controles.

## 17. Acessibilidade (desde o início)

Contraste AA, `contentDescription` em ícones, alvos de toque ≥ 48 dp, fontes escaláveis (sp),
navegação por teclado/TalkBack, e estados nunca indicados apenas por cor (ex.: série concluída tem
ícone ✓ e texto, não só cor verde).

## 18. Decisões em aberto (para o dono do produto)

| # | Pergunta | Proposta atual |
|---|---|---|
| Q1 | Nome definitivo e `applicationId` de publicação. | "FlowGym" provisório; definir antes da 1ª publicação. |
| Q2 | Pular um slot deve quebrar a sequência de aderência? | **DECIDIDO 29/11/2026: sim.** Remarcar (`SHIFT`) não quebra. Se pular não quebrasse, a aderência deixaria de medir aderência — e remarcar já é a saída honesta para quem precisa mudar o dia. |
| Q3 | Treinar num dia de descanso planejado afeta a aderência? | **DECIDIDO 29/11/2026: não afeta.** Entra em `extraSessions`. Treinar além do planejado é esforço a mais, não falha de aderência; penalizar isso seria desonesto com o usuário. |
| Q4 | Cargas planejadas no compartilhamento por padrão? | Não incluídas por padrão. |
| Q5 | Conquistas desbloqueadas são revogadas se o usuário apagar sessões? | Não são revogadas. |
| Q6 | Fórmula do 1RM estimado. | Epley, reps ≤ 10, rotulada "estimado". |
