# ESTADO — o bastão entre chats

> **Este arquivo é a memória que sobrevive à troca de chat.** Quem assume lê
> [`AGENTS.md`](../AGENTS.md), [`COORDENACAO.md`](COORDENACAO.md) e este arquivo, e continua.
>
> **Atualize-o em todo ponto de parada**, e commite junto com o código. Um `ESTADO.md` velho é pior
> que nenhum: ele faz o chat novo trabalhar com confiança sobre uma informação falsa.
>
> Escreva no passado e em fatos. "Deve funcionar" não vai aqui — vai em "pendente de aparelho".

---

## A bifurcação, e por que a `main` é o tronco (ADR-0054, 28/12/2026)

**Leia isto antes de qualquer coisa, porque ele contradiz o que você pode supor olhando as
branches.** O repositório tem uma segunda linha de desenvolvimento, `claude/determined-mccarthy-u3ttk4`,
com **67 commits, 518 arquivos e ~76 mil linhas** que **nunca entraram na `main`** — entre elas um
backend Spring Boot inteiro (147 arquivos), sincronização e compartilhamento por link. O último
commit dela é de 17/12/2026.

**Ela não vai ser mesclada.** O dono decidiu em 28/12/2026 que a `main` é o tronco. O motivo técnico
está na [ADR-0054](DECISIONS.md): as versões **v5 a v8 existem nos dois lados com esquemas
diferentes**, cada uma com `identityHash` próprio, e as mesmas funcionalidades foram modeladas de
formas incompatíveis (`session_exercise` com três colunas de snapshot aqui contra uma referência lá;
`achievement_definition` com `rule_params` aqui contra `exercise_id` lá). Um merge de teste acusa
**75 arquivos em conflito**.

O que isso significa na prática, para você:

- **O banco continua da v8 do tronco.** Esquema novo começa na **v9 da `main`**, com migração
  explícita e teste. As migrações v5..v9 daquela branch estão descartadas.
- **As Fases 8, 9 e 10 voltam a ser NÃO COMEÇADAS no tronco.** O `api/` e o `backend/` aqui têm só
  README. Se for para ter backend, ele recomeça sobre a v8, com ADR nova.
- **Nunca instale um APK daquela branch** num aparelho que rodou o tronco, nem o contrário: o mesmo
  número de versão pode corresponder a esquemas diferentes. Se o Room recusar a abertura,
  preserve a instalação e as cópias. Investigue a origem e a compatibilidade do banco antes
  de atualizar. Não desinstale a única cópia dos dados.
- **A revisão do que cabia no Android offline terminou.** Os registros de 28/12 abaixo
  explicam a conferência do isolamento de usuários, das rotinas, do encerramento, do descanso
  e do CSV. O trabalho histórico de servidor e sincronização continua separado.
  Veja o [índice das tarefas atuais](https://github.com/thiagojosetj/flowgym/issues/28).

---

## Atualizado em

02/01/2027 · Leitura dos campos com cronômetro ativo (#100, PR #108, ADR-0058). O segundo ensaio chegou a zero de três séries, mas não obteve elementos de tela até o fim do prazo para o campo de carga. O teste usa agora instrumentação própria do emulador para reconhecer só os controles esperados durante a sessão. O APK de teste foi compilado com o SDK 37 e chave temporária. O manifesto compilado confirmou a ausência de permissões, o pacote independente e a marca de teste. A revisão independente executou dois testes adicionais do filtro na JVM. Os 30 testes Python do atualizador e os nove de publicação passaram e 26 mutações foram detectadas. Continuam obrigatórios o ensaio público na imagem AOSP 35 e o aceite separado no aparelho.

02/01/2027 · Menu da ficha no teste da #100. O primeiro ensaio do PR #108 parou antes de iniciar a atualização. A causa exata não apareceu no registro. Uma simulação de menu sem ancestral clicável reproduziu a falha. O teste passou a exigir os cinco títulos em ordem, na mesma lista habilitada, com limites coerentes, antes de tocar em Iniciar treino. Exige ainda o progresso inicial de zero séries e registra somente etapas fixas para diagnóstico. A revisão independente aprovou a mudança. Os 24 testes do atualizador passaram e detectaram as 18 mutações. O teste nos dois APKs públicos é o critério para integrar.

02/01/2027 · Preservação do histórico (#100 e #106). O ensaio da atualização no CI cria uma ficha na versão pública 0.10.8 e registra uma série fictícia de 10 repetições com 40 lb. Ele confere o histórico em dois processos novos, antes e depois da atualização. O roteiro separa a instalação de uso diário da suíte instrumentada, avisa antes de qualquer comando que remova o banco de teste e relaciona os 11 casos da API 35. A revisão conferiu o toque no rótulo do menu e o isolamento dos testes. Passaram 863 testes JVM, 31 testes Python, lint, R8, compilação instrumentada e privacidade. Nove mutações do ensaio e três regressões da documentação foram detectadas. Os 44 links locais dos documentos revisados foram verificados. A integração dos PRs #92, #94, #96, #98, #101, #102, #104 e #105 está na main. Confira o último ensaio do APK público no GitHub Actions e a lista de pendências em #28. Nenhum teste com telefone físico foi feito nesta rodada. Continuam abertas as verificações #29, #30, #31 e #71.

02/01/2027 · Primeiro toque na navegação (#107). No [ensaio do PR #105](https://github.com/thiagojosetj/flowgym/actions/runs/53307033967/job/165085526866), Treinos permaneceu sem seleção e a criação de ficha não apareceu. A causa do toque perdido permaneceu incerta. A instrumentação agora verifica foco e posição antes de tocar uma vez e confere a seleção. Quatro cenários auxiliares na JVM passaram com o mesmo código, incluindo um toque interceptado. Remover a espera, omitir a seleção ou tocar duas vezes falhou nesses cenários. Passaram 863 testes JVM da suíte, lint, R8, compilação instrumentada e privacidade. Verificar a execução da revisão no emulador. A conferência no Galaxy segue em #30.

02/01/2027 · Compatibilidade (#103). Os 13 cenários de navegação, ficha, biblioteca, assistência, encerramento e Progresso passaram tanto com a API 28 simulada quanto com o SDK alvo. O teste do Android antigo só concede a permissão de assinatura interna declarada e solicitada no manifesto. As quatro mutações de teclado e permissão foram detectadas. A suíte teve 863 testes JVM, sem falhas nem testes ignorados. Lint, R8, compilação instrumentada e privacidade passaram. Nenhuma alteração em código de produção ou no manifesto. Os PRs #102 e #104 entraram na main. O [teste do PR #104](https://github.com/thiagojosetj/flowgym/actions/runs/53305616180/job/165084221663) confirmou a atualização da 0.10.8 para a 0.10.17, a recusa, o consentimento e a remoção da tarefa no Android. Falta a conferência do histórico no canal público (#100). O emulador do CI usa API 35. Os testes físicos continuam em #29, #30, #31 e #71.

02/01/2027 · Consentimento no APK público (#99). O teste do emulador verifica a opção e a tarefa de atualização antes, durante e depois dos diálogos. O desligamento exige que a tarefa seja removida. A ausência só é aceita com a resposta específica do agendador para o pacote e a tarefa. As 15 verificações simuladas de atualização e as 9 de distribuição passaram. Seis mutações detectadas. Passaram 850 testes JVM, lint, R8, compilação instrumentada e privacidade. Este registro local não substitui a execução no emulador pelo CI. O PR #101 já entrou na main. Próximo passo, conferir o histórico real de uma sessão sintética na atualização (#100).

02/01/2027 · Navegação principal (#97). O menu define as cinco abas para a seta de voltar e para a barra inferior. A barra desaparecia em Progresso. O teste de navegação cobriu os limites de janela com e sem teclado, Peso corporal e o retorno. Com a barra visível, a primeira linha de músculos exigiu rolagem. O teste agora rola até Peito e confere o total de séries nessa linha. Duas mutações detectadas. Passaram 850 testes JVM, lint, R8, compilação instrumentada e privacidade. Os PRs #92, #94, #96 e #98 já chegaram à main. A 0.10.14 do PR #96 passou no emulador com atualização da 0.10.8. Os próximos ensaios do canal público conferem o consentimento (#99) e a preservação de um treino fictício (#100). A validação no aparelho continua separada em #29, #30, #31 e #71.

02/01/2027 · Assistência em exercícios de peso corporal (#95). A indicação e o sinal acompanham o plano, a série anterior e a carga registrada. Séries e etapas aceitam o teclado ou o botão de trocar sinal. Os testes distinguem campo vazio, sinal sem número e zero e conferem a gravação em gramas com kg e lb. As cinco mutações foram detectadas. Passaram 849 testes JVM, lint, R8, compilação instrumentada e privacidade. A conferência de teclado e TalkBack em aparelho segue em #29 e #71. Navegação de Progresso (#97) e consentimento no emulador (#99) em andamento.

02/01/2027 · Biblioteca com pouca altura (#91). Os filtros rolam acima da lista. Criar e adicionar ficam abaixo dos resultados. A mensagem de busca vazia também rola quando necessário. A medição com texto nativo a 200% cobre as janelas de 640 × 264, 640 × 180 e 360 × 245 dp. Outro teste navega da ficha até a biblioteca, filtra, seleciona e confirma o retorno do exercício após redimensionar. Os 842 testes JVM, lint, R8, compilação instrumentada e privacidade passaram. As mutações de altura, sobreposição e acesso aos filtros foram detectadas. O teclado e o TalkBack no aparelho continuam em #29 e #71. Assistência (#95) e navegação de Progresso (#97) em andamento.

02/01/2027 · Revisão de encerramento do treino (#90). A tela aguarda as séries e inclui o campo em edição, inclusive apagamentos e etapas. A revisão identifica série principal incompleta com etapa preenchida. Conferências na tela e na transação exigem nova revisão se os dados mudarem, mesmo no descarte. A perda de foco com os mesmos valores continua válida. Os 837 testes JVM, lint, R8, compilação instrumentada e privacidade passaram. Cinco mutações foram detectadas. O ensaio no aparelho permanece em #71. Biblioteca em janela baixa (#91) e sinal da assistência no treino (#95) em andamento.

02/01/2027 · O PR #92 entrou na `main` em `f0fbd86`. O lint do push detectou o Robolectric 4.19 e impediu a publicação do código 23. A correção #93 atualizou apenas a dependência de testes. Passaram 819 testes JVM, lint, R8, compilação instrumentada e privacidade. A reversão para 4.18.1 falhou na conferência da versão resolvida. O Gradle confirmou a ausência do Robolectric na configuração de distribuição. A versão pública conferida antes da correção foi a 0.10.11 (22), do PR #88. Acompanhar a próxima publicação e o teste de atualização em emulador. As correções #90 e #91 seguem em andamento.

01/01/2027 · Retorno do backup (#89). O Android restaura os controles antes da instalação dos ouvintes de edição. Os testes com navegação real e dados fictícios cobrem voltar sem gravar, manter as cinco preferências e suas datas de gravação após restaurar, corrigir um erro de validação antigo e preservar a digitação em rotação e emissão concorrente. A suíte passou com 819 testes JVM, lint, R8 e privacidade. As mutações de gravação durante a restauração, erro antigo, foco e recriação foram detectadas. Transferência e teclado físicos continuam no roteiro. Em andamento a revisão final de treino (#90) e a biblioteca com pouca altura (#91).

01/01/2027 · Biblioteca ilustrada (#83, ADR-0057). Os 81 exercícios oficiais têm duas posições vetoriais locais, legendas e instruções. As figuras são esquemáticas. Pegadas e inclinação do banco também são descritas em texto. O código oficial não é inferido pelo nome. A revisão visual das 162 poses gerou ajustes de perspectiva e apoio. Passaram 815 testes JVM, lint, release com R8 e verificação de privacidade. Quatro mutações foram detectadas. O teste em aparelho segue em #29. O PR #87 comprovou a atualização manual do APK 19 para o 20 via emulador AOSP e foi integrado em 90587b3.

01/01/2027 · Prova pública de atualização (#80, #84). O novo job do CI usa AOSP 35 descartável, isolado da assinatura. Verifica os dois APKs, recusa inicial, confirmação do Android e preservação do tema e da unidade de peso. No push, exige o mesmo commit e o mesmo SHA-256 do publicador. Localmente passaram os 808 testes JVM, 21 testes de distribuição com dados sintéticos, lint, R8, privacidade e verificação do workflow. Sete regressões provocadas foram detectadas, inclusive a omissão da confirmação. A prova com APKs oficiais depende do job de atualização no GitHub. O aceite em aparelho continua aberto em #29, #30, #31 e #71.

01/01/2027 · Treino ativo em janela estreita ou baixa (#82). O cronômetro e as ações se adaptam ao conteúdo medido e à área disponível. Em 320/360 dp, paisagem e até 200% de fonte a lista mantém espaço para registrar séries. A suíte local passou com 808 testes, lint, release minificada e verificação de privacidade. As mutações de distribuição, ação e altura fixa falharam como esperado. Seguem as verificações físicas em #29 e #71. O PR #85 entrou na main e a versão pública 0.10.8 (19) teve assinatura e SHA-256 conferidos. A prova de atualização pelo app entre duas versões públicas segue em #84.

01/01/2027 · Atualizações opcionais (#80, ADR-0056). O PR #81 foi integrado em 4640bab e o CI publicou o APK 0.10.7 com a identidade da 0.9.1. O teste de serviço usa JobService.PERMISSION_BIND. A suíte local passou com 802 testes JVM, 9 de publicação, lint sem bloqueio, R8, verificação de privacidade e testes de aparelho compilados. A revisão encontrou e corrigiu perda da rede selecionada, tentativa órfã, sessão ainda não entregue ao Android e concorrência com início de treino. Mutações detectadas em versão, hash, certificado, origem, redirecionamento, consentimento, interrupção, recuperação e início de treino. A troca entre versões pelo próprio app precisa de duas versões públicas e fica em #84. O aceite físico continua em #29, #30, #31 e #71.

31/12/2026 · Revisão de #81. A publicação confere o destino real da tag, inclusive em nova tentativa, cria a referência sem sobrescrever e verifica o destino após publicar. Nove testes de entrega.

31/12/2026 · Entrega Android (#68, ADR-0055). Link permanente, QR, versão crescente e assinatura isolada da compilação. A publicação depende do ambiente restrito e da variável de ativação. Verificados 771 testes JVM, sete testes de entrega, lint, APK, R8, compilação instrumentada, leitura do QR e mutação do endereço do atalho. Instalação física pendente.

31/12/2026 · `codex/settings-write-feedback` (#69). Uma falha ao gravar preferências recupera o valor daquele controle e avisa a pessoa. Cada campo tem estado independente ao voltar à tela. Uma edição inválida mais recente mantém o texto e o erro. Valores desconhecidos de som e vibração conservam os padrões. As mutações de limite, interpretação, retorno de falha e edição mais recente foram detectadas. Portão com 770 testes, lint sem bloqueios, R8, privacidade e compilação instrumentada verdes.

31/12/2026 · `codex/body-composition-trends` (#70). Evolução de cada medida com data e valor em texto. A tela diferencia ausência, zero registrado e erro de leitura. As legendas do gráfico evitam sobreposição. Quatro mutações detectadas. Portão com 763 testes, lint sem bloqueios, release, privacidade e compilação instrumentada. Validação de fonte ampliada e TalkBack no Galaxy em #29.

31/12/2026 · `codex/routine-recovery` (#69). O erro de leitura cancela aviso e alarme de rotina, sinaliza indisponibilidade na tela e impede salvar sobre um plano que não pôde ser lido. A correção do dado volta a permitir salvar. O agendador tenta reler em 15 minutos durante a vida do processo. A regra de conquista inválida gera só aviso genérico. Quatro mutações detectadas. Portão com 759 testes, lint sem bloqueios, release, privacidade e instrumentação compilada. A entrega em segundo plano no aparelho continua em #71.

31/12/2026 · `codex/pause-clock-correction` (#74). O fim de uma pausa não retrocede antes do início. O cabeçalho, o histórico e o total gravado somam cada duração válida mesmo com uma linha antiga negativa. Quatro mutações detectadas. Portão com 755 testes, lint sem bloqueios, release, privacidade e compilação instrumentada verdes. Sem migração.

31/12/2026 · `codex/safe-editor-callbacks` (#67). O treino bloqueia encerramento repetido, preserva a última série e permite repetir uma ação com falha. Retornos antigos do histórico respeitam o valor mais recente. O editor espera a seleção de exercícios e cancela o salvamento pendente ao voltar. Onze cenários com callbacks controlados e SQLite. Sete mutações detectadas. Portão com 753 testes, lint sem bloqueios, release, privacidade e compilação instrumentada verdes. Testes de teclado e rotação no telefone pendentes.

31/12/2026 · `codex/backup-consistency` (#66). Room v8. O snapshot valida nota de treino, faixa de repetições, lembrete, rotina ativa, técnica e meta antes de concluir a transação. Cópia adulterada falhou com reversão integral. Um limite opcional e uma técnica desativada sobreviveram à ida e volta. Oito mutações detectadas. Portão local com 742 testes, lint sem bloqueios, release, privacidade e compilação do APK de testes verdes. Seletor de documentos e migração física continuam em #71.

31/12/2026 · `codex/workout-draft-rest` (#65). Room v8. A gravação de rascunhos exige a sessão da tela e seu dono no SQL. Excluir a série que originou um drop encerra também o descanso desse drop. A transação já bloqueava notas em exercício de outro treino. A suíte detectou a retirada dessa guarda, das duas verificações de rascunho e da limpeza de descanso. Portão local com 740 testes, lint sem bloqueios, APK sem rede e testes de aparelho compilados. A validação no Galaxy segue em #29, #30, #31 e #71.

28/12/2026 · `claude/estado-mutacoes-regras`. Banco **v8, sem mudança de esquema**. **Portão
rodado pelo Claude na `main` depois dos seis PRs do dia: 737 testes (465 app + 272 domain), 0
falhas, 0 erros; lint com 3 achados, todos `AndroidGradlePluginVersion`; `assembleRelease` verde.**

**Ataque de mutação às quatro regras centrais de honestidade de dados — nenhuma sobreviveu.**
Registro aqui para o próximo chat **não refazer**: estas regras já estão provadas, e teste que
morre é teste que vale.

| regra quebrada de propósito | testes que mataram |
|---|---|
| peso corporal passa a contar no volume de carga | 2 · `bodyWeightIsExcludedFromLoadVolumeOnPurpose`, `bodyWeightCountsForRepsAndAddedLoadButNotForVolume` |
| halter deixa de multiplicar pelo par | 6 · entre eles `dumbbellsCountBothWhileTheScreenStillShowsThePerDumbbellLoad` e `theLoadRecordIsTheWeightThatWasTypedAndNotTheOneVolumeMultiplies` |
| série pela metade vira resultado concluído | 1 · `weightWithoutRepsIsPartialAndIsNeverInvented` |
| série pela metade some como pendente em silêncio | 1 · o mesmo teste, que cobre as duas direções |
| história volta a aceitar escrita (`write()` sem a guarda de `ACTIVE`) | 1 · `aFinishedSessionCannotBeChangedAnyMore` |

**Observação estrutural, não achado:** a imutabilidade do histórico depende de **toda** escrita de
sessão passar por `ActiveSessionRepository.write()`, que é o ponto único com a guarda. Nada impede
estruturalmente que um método novo escreva direto pelo DAO e passe por fora. É a mesma classe de
risco que a §8.5 do `AGENTS.md` fechou para as escritas de histórico — ali a guarda foi para o SQL.
Se um dia alguém adicionar escrita de sessão ativa, a guarda tem de ir junto, ou descer para o SQL.

**Achado menor, para o Coordenador:** `AchievementRepository.java:90` tem
`catch (JSONException) { continue; }` sem log nem contagem. É catálogo do app, não dado do usuário,
então **não fere** a regra de honestidade — mas um erro de digitação no `rule_params` faria a
conquista sumir sem sinal nenhum, inclusive em desenvolvimento. Uma linha de `Log.w` resolve.

28/12/2026 · `claude/roadmap-touch-targets-device`. Banco **v8, sem mudança de esquema**. Mudança
**só de documento**: o portão passou verde em 969 ms porque o Gradle pulou tudo como atualizado —
nada compilável mudou. Os números seguem os da `main`: 737 testes (465 app + 272 domain), 0 falhas,
lint com os 3 `AndroidGradlePluginVersion`. Registro isso em vez de apresentar como medição nova.

Achado **contra o próprio Claude**: o PR #24 subiu dois alvos de toque de 40 para 48 dp e, com isso,
deixou cada linha do `item_plan_set` 8 dp mais alta — mas **não registrou nada na lista "Validar no
aparelho"**. A regra do `AGENTS.md` §7 diz que o Robolectric não prova nada sobre layout, e a de
documentação no mesmo commit que o código vale para quem revisa também. Item agora registrado no
`ROADMAP`: quantas séries cabem sem rolar, se a linha respira a 360 dp com fonte ampliada, e se o
ícone de 24 dp não ficou solto do rótulo dentro do alvo maior.

**Para o próximo chat:** a `main` tem 5 PRs de 28/12 (#21 a #25). A fila de resgate da branch parada
`claude/determined-mccarthy-u3ttk4` está **esgotada** para o lado Android — encerramento duplo,
cronômetro de descanso, guardas de rotina e CSV foram todos conferidos e **já estão certos na `main`
ou não existem nela**. Não vale mais abrir branch para resgatar aquilo.

28/12/2026 · `claude/touch-targets-48dp`. Banco **v8, sem mudança de esquema**. **Portão rodado pelo
Claude nesta branch, depois de trazer a `main`: 737 testes (465 app + 272 domain), 0 falhas, 0 erros;
lint com 3 achados, todos `AndroidGradlePluginVersion`; `assembleRelease` verde.** Os 3 a mais que os
734 do tronco são o guardião novo.

Achado de **documento × código**: `PRODUCT_SPEC` §17, `ARCHITECTURE` §13 e o próprio
`@dimen/touch_target_min` dizem **≥ 48 dp**, e os dois `ImageButton` do `item_plan_set.xml`
(`button_technique_info` e `button_remove_set`) estavam em **40 dp**. O ícone dentro deles continua
com os mesmos 24 dp — só a área de toque cresceu, porque o padding subiu junto de `gym_space_s`
(8 dp) para `gym_space_m` (12 dp): 48 − 2×12 = 24 = 40 − 2×8.

A regra agora é **conferida, não lembrada**: o `LayoutAccessibilityTest` varre `res/layout*/` e
reprova controle tocável com dimensão fixa abaixo de 48 dp sem `minWidth`/`minHeight` que a levante.
Revertendo o conserto, ele acusa com nome e dimensão:
`controls below 48dp: [item_plan_set.xml:button_technique_info layout_width=40dp]`.

**Dois achados refutados aqui**, registrados para não voltarem:

- Os `0dp` de 23 outros controles **não são violação**: em peso ou `ConstraintLayout`, `0dp`
  significa "o pai decide". Um guardião que os acusasse seria apagado na primeira semana, e o teste
  tem um caso provando que ele os aceita.
- O `tools:ignore="ContentDescription"` nesses dois botões **é legítimo**: o
  `ExercisePlanSheet` chama `setContentDescription` neles (linhas 307 e 326) com texto por linha
  ("remover série N"), o que é melhor que descrição fixa no XML.

Ainda **pendente de aparelho** (não mudou): contraste AA medido, ordem de foco e TalkBack.
28/12/2026 · `claude/api28-guard`. Banco **v8, sem mudança de esquema** — só teste e documentação.
**Portão rodado pelo Claude nesta branch, depois de trazer a `main`: 734 testes (462 app + 272
domain), 0 falhas, 0 erros; lint com 3 achados, todos `AndroidGradlePluginVersion`;
`assembleRelease` verde.** Os 4 a mais que os 730 do tronco são o guardião novo.

A `AGENTS.md` §8.1 media desde 26/11/2026 que **o portão não protegia** contra API nova: um
`List.of(...)` no `:domain` dava `BUILD SUCCESSFUL` e zero achados de lint, e virava
`NoSuchMethodError` em API 28–33 no aparelho. O `LocalDate.ofInstant` já derrubou este app uma vez.
A regra estava escrita e continuava sendo cumprida só pela memória de quem lia.

Agora o `ApiCompatibilityTest` varre `src/main/java` dos **dois** módulos e reprova a lista
conhecida, dizendo arquivo, linha e o que escrever no lugar. Plantando a mesma armadilha que a §8.1
descreve, ele acusa:

```
ExerciseDetail.java:12 uses List.of( - write Collections.unmodifiableList(new ArrayList<>(...))
```

**O limite dele está dito na §8.1 e aqui, de propósito:** ele só sabe o que está na lista. Um método
de `java.time` que ninguém listou passa igual. Quem descobrir um novo **acrescenta à lista**, não só
conserta a chamada.

Os dois módulos estavam limpos quando o guardião entrou — ele é preventivo, não corrigiu bug vivo.
Um falso positivo foi refutado no caminho: o `day.isBlank()` do `TrainingCalendarView` **não** é
`String.isBlank`, é método do próprio projeto declarado em `TrainingCalendar.java:36`. Ele está na
lista de exceções do teste, amarrado ao arquivo, com o motivo escrito.

28/12/2026 · `claude/migration-step-tests`. Banco **v8, sem mudança de esquema** — só testes e
documentação. **Portão rodado pelo Claude depois de trazer a `main` para dentro da branch: 730 testes
(458 app + 272 domain), 0 falhas, 0 erros; lint com 3 achados, todos `AndroidGradlePluginVersion`;
`assembleRelease` verde.** Os 2 a mais que os 728 do tronco são os testes de migração das v2 e v3.
(Antes do merge, sozinha, a branch dava 725 sobre uma base de 723.)

O `MigrationTest` cobria as partidas da v1, v4, v5, v6 e v7. Faltavam a **v2 e a v3** — e a v3 é a
que carrega treino gravado, com `workout_session`, `session_exercise` e `set_log`. Agora todo degrau
de onde o banco de alguém pode sair tem teste (a v8 é a atual).

**O que a mutação revelou, e é o motivo real deste PR:** os cinco testes que já existiam conferiam
**presença** (o dado chegou), não **ausência** (o que não existia continua vazio). Pôr
`DEFAULT 'tec-1'` no `ALTER TABLE session_exercise ADD COLUMN exercise_technique_id` — o jeito
"prestativo" de preencher linha antiga, e o erro mais fácil de cometer ali — **passava por cinco dos
sete testes sem acusar nada**. Uma migração assim faz o banco afirmar que um treino anterior às
rotinas pertencia a uma rotina, o que a `AGENTS.md` §6 proíbe. As duas mutações morreram só no teste
novo da v3.

A regra foi endurecida junto, no mesmo commit: `AGENTS.md` §5 agora exige partir **da versão N**, não
só da 1, e cobrar as duas metades; `docs/DATABASE.md` §5 traz a matriz de cobertura e a lista das
colunas que têm de chegar `NULL`.

28/12/2026 · `claude/sql-user-isolation`, primeiro item resgatado da branch parada (ADR-0054,
consequência 5). Versão 0.9.1 (10), banco **v8 sem mudança de esquema** — só `@Query`, que não entra
no `identityHash`, então não há migração a fazer. **Portão rodado pelo Claude nesta branch: 728
testes (456 app + 272 domain), 0 falhas, 0 erros; lint com 3 achados, todos
`AndroidGradlePluginVersion`; `assembleRelease` gerou APK de 4.036.605 bytes.** A base, antes da
mudança, dava 723 — os 5 novos são os testes de isolamento.

O que foi corrigido: as leituras cumpriam a ADR-0006 e as escritas não. `softDeleteSession`,
`rateSession`, `noteSession`, `TemplateDao.softDelete` e `setArchived` filtravam só o id, enquanto o
javadoc de duas camadas (DAO e `HistoryRepository.delete`) afirmava que outro usuário local
recebia 0. Além disso `softDeleteSession` não exigia `status = 'COMPLETED'`, então a mesma chamada
que remove um treino terminado removia o que estava em andamento. As seis mutações foram tentadas e
cinco morreram, cada uma pelo teste escrito para ela.

**Uma correção da branch parada foi recusada, de propósito:** lá o `TemplateDao.touch` também ganhou
filtro de dono. Aqui não ganhou, porque ele é a última instrução de transações cujas outras são
escopadas só por `template_id` — filtrar só o `touch` deixaria o grupo alterado sem
`sync_status = 'PENDING'`, alteração que nunca sincroniza. O alcance está fechado no
`requireTemplate`, uma camada acima. O porquê está no javadoc do método e na nova **`AGENTS.md`
§8.5**, para ninguém "consertar" isso depois.

**Achado refutado no caminho:** suspeitei que outro usuário pudesse editar os grupos do treino
alheio, porque `findGroup`, `setGroupDetails` e `deleteGroup` não filtram dono. Não pode:
`TemplateRepository.updateGroup`, `removeGroup` e `createGroup` chamam `requireTemplate` antes, e
ele lê pelo `findById`, que filtra. Fica registrado para não virar achado de novo.

21/12/2026 · `codex/windows-signing` partiu do [PR #19](https://github.com/thiagojosetj/flowgym/pull/19).
Versão 0.9.1 (10), banco v8. A entrega separou FlowGym e FlowGym Teste no
launcher e documentou o procedimento de [assinatura local](LOCAL_RELEASE.md).
O ensaio com chave descartável verificou a cópia portátil, a recusa de
sobrescrita, a assinatura e o bloqueio de um pacote divergente. A chave de
release foi criada localmente com autorização. Ela não foi enviada ao CI.
O [novo teste do PR #17](https://github.com/thiagojosetj/flowgym/actions/runs/50727707520)
passou com oito testes no emulador e abertura do APK otimizado.
A [execução do PR #18](https://github.com/thiagojosetj/flowgym/actions/runs/50727795489)
passou com nove testes, incluindo exportação, restauração e recusa de senha
inválida no Android. Na 0.9.1 passaram 723 testes locais e a inspeção dos APKs.

### Integridade das rotinas

21/12/2026 · `codex/routine-integrity` partiu do [PR #18](https://github.com/thiagojosetj/flowgym/pull/18).
A revisão descobriu que adiar um ciclo podia transformar a sessão concluída
em treino extra. As prévias e as escritas agora preservam dias cumpridos
ou pulados e o treino em andamento. A tela inicial apresenta o próximo
treino em um único cartão, abaixo da retomada de sessão.

### Transferência manual

21/12/2026 · `codex/local-restore` partiu do [PR #17](https://github.com/thiagojosetj/flowgym/pull/17).
Versão 0.9.0 (9), banco v8. Ajustes ganhou backup com senha (ADR-0052).
O teste com dados sintéticos recuperou o mesmo conteúdo em outro banco, com
histórico, segmentos de séries, medições, rotina e conquistas. Senha errada,
truncamento, destino ocupado e treino ativo foram rejeitados. A assinatura da
main no GitHub estava sem segredos. O dono autorizou gerar a primeira chave
local no PC, sem envio nem instalação no celular.

### Regras compiladas

21/12/2026 · `codex/compiled-privacy` partiu do [PR #16](https://github.com/thiagojosetj/flowgym/pull/16).
A revisão apontou que uma configuração exclusiva de release poderia mudar os
XMLs de backup. O portão agora resolve os IDs pelo manifesto compilado e lê
cada variante empacotada usando aapt2. O teste foi feito sobre o APK encolhido.

Na primeira execução do [PR #17](https://github.com/thiagojosetj/flowgym/actions/runs/50726576498)
a hierarquia ainda mostrava a tela inicial quando o teste de serviço tentou
usar o botão de criar treino. Os dois testes de interface passaram a esperar
pela lista, pelo editor e pela busca com o limite de tempo já existente.

### Dados corporais

21/12/2026 · `codex/body-composition` partiu do [PR #15](https://github.com/thiagojosetj/flowgym/pull/15).
Versão 0.8.0 (8), banco v8. A tela de bioimpedância reutilizou as tabelas de
medição. A revisão e os testes encontraram três problemas no desenvolvimento.
O botão podia continuar desabilitado ao carregar a unidade, o evento de sucesso
era reenviado em laço e a exclusão no histórico de peso apagava os demais valores.
O fluxo corrigido preserva o rascunho na rotação e testa a exclusão nas duas telas.
A execução [do PR #14](https://github.com/thiagojosetj/flowgym/actions/runs/50724631109)
passou com oito testes no emulador e abertura do release.

### Privacidade offline

21/12/2026 · `codex/offline-backup` partiu do [PR #14](https://github.com/thiagojosetj/flowgym/pull/14).
O dono escolheu Android offline, sem envio de dados, e autorizou integrar PRs
após revisão e CI. A instalação no telefone ficou fora do escopo. As regras
de backup agora excluem a nuvem e permitem transferência local de banco e
preferências (ADR-0050). O portão inclui a inspeção do APK de release.

### Pirâmides

21/12/2026 · `codex/pyramids` partiu do [PR #13](https://github.com/thiagojosetj/flowgym/pull/13).
Versão 0.7.0 (7), banco v8. O treino aceita pirâmide crescente ou invertida
por exercício (ADR-0049). A revisão tratou a edição de uma ficha com técnica
inativa sem permitir novas atribuições dessa técnica. A migração preserva as
fichas e os testes do editor rolam até o botão Aplicar.

### Espaçamento

21/12/2026 · `codex/interface-size` partiu do [PR #12](https://github.com/thiagojosetj/flowgym/pull/12).
Os Ajustes ganharam espaçamento compacto, padrão ou ampliado. A revisão exigiu
medir os efeitos reais do tema. O teste detectou a retirada do modo compacto
e verificou a altura dos seletores. A preferência é local.

### Isolamento de testes

21/12/2026 · `codex/test-isolation` partiu do [PR #11](https://github.com/thiagojosetj/flowgym/pull/11).
Os testes que criam banco próprio passaram a usar uma aplicação neutra. No
ambiente com interface, o encerramento de teste desliga a observação de rotina
e fecha o banco. Os testes de isolamento falharam ao retirar essas proteções.

### Observações da sessão

21/12/2026 · `codex/session-notes` partiu do [PR #10](https://github.com/thiagojosetj/flowgym/pull/10).
O treino ativo ganhou observações por exercício e série, exibidas separadamente
no histórico. A revisão reduziu o espaço das ações e acrescentou cobertura de
rotação e limite de tamanho. As execuções de emulador da [v6](https://github.com/thiagojosetj/flowgym/actions/runs/50721987378)
e da [v7](https://github.com/thiagojosetj/flowgym/actions/runs/50722252952) passaram
respectivamente com seis e sete testes e a abertura do release.

### Alertas de descanso

21/12/2026 · `codex/rest-alerts` partiu do [PR #9](https://github.com/thiagojosetj/flowgym/pull/9).
O aviso de fim de descanso passou a ser opcional nos Ajustes. A notificação do
treino usa conteúdo público genérico. Uma ação antiga não pode mais pausar um
treino diferente. O ADR-0048 registra a escolha de validade e privacidade.

### Conquistas

21/12/2026 · `codex/achievements` partiu do [PR #8](https://github.com/thiagojosetj/flowgym/pull/8).
Versão 0.6.0 (6), banco v7. As conquistas usam o catálogo local e guardam a
origem do desbloqueio (ADR-0047). A revisão encontrou um resumo que omitia
níveis simultâneos e uma diferença na ordenação dos recordes. Ambos foram
corrigidos. A lista de migrações passou a ser compartilhada com o app após
o erro da rota v2 no emulador. O [PR #7](https://github.com/thiagojosetj/flowgym/actions/runs/50720563265)
confirmou cinco testes e a abertura do release em emulador API 35 com chave
descartável. A assinatura definitiva e os testes no telefone seguem pendentes.

### Rotinas

21/12/2026 · `codex/routines` partiu do [PR #7](https://github.com/thiagojosetj/flowgym/pull/7).
Versão 0.5.0 (5), banco v6. Foram integrados calendário, revisão de ajustes,
metas, registro de treino planejado ou extra e lembretes opcionais (ADR-0046).
As mutações de esquema, validação da sessão, meta, UI e lembrete falharam como
previsto. A prova física de entrega dos lembretes está no roteiro de testes.

### Emulador descartável

21/12/2026 · `codex/android-emulator` partiu do [PR #6](https://github.com/thiagojosetj/flowgym/pull/6).
O CI ganhou uma etapa de emulador API 35 antes da assinatura. O portão local e a compilação
do APK debug passaram. Consulte a execução de Actions do commit para o resultado do emulador.

### Histórico dos recordes

21/12/2026 · `codex/record-history` partiu do [PR #5](https://github.com/thiagojosetj/flowgym/pull/5).
O histórico de recordes usa os treinos encerrados (ADR-0045), agrupa blocos por sessão
e separa a primeira marca de uma melhora. O portão local passou com 657 testes, lint
sem bloqueios, release e testes instrumentados compilados. A versão do banco continuou em 5.

### Peso corporal

21/12/2026 · `codex/body-weight` partiu do [PR #4](https://github.com/thiagojosetj/flowgym/pull/4).
Versão 0.4.0 (4), banco v5. PRG-05 ganhou registro em kg ou lb, histórico textual, gráfico
e exclusão confirmada. O portão local aprovou 648 testes (390 app e 258 domínio), lint
sem bloqueios, release e compilação dos testes instrumentados. A migração foi testada na
JVM desde v1 e v4. A v5 ainda precisa de teste físico.

### Entregas anteriores

20/12/2026 · A base foi `main` em `c219717` (já inclui o PR #2).
A branch `codex/release-safety` aplicou o ADR-0044 e atualizou quatro bibliotecas AndroidX.
O portão local passou com 637 testes (380 app, 257 domínio), sem falhas ou testes ignorados,
lint sem achados bloqueantes, release R8 e compilação dos testes instrumentados.
A versão do banco permaneceu em 4. O teste para Android 9–11 falhou com o XML anterior.
A simulação da assinatura usou a chave descartável do SDK. A chave oficial não foi usada.

### Correções do treino

A branch `codex/workout-correctness` partiu do [PR #3](https://github.com/thiagojosetj/flowgym/pull/3).
As ações em séries e exercícios conferem a sessão ativa e o proprietário dentro da transação.
Os recordes e o gráfico passaram a ler as etapas concluídas do drop-set. A Activity preserva
a solicitação de permissão ao ser recriada. O teste do teclado passou a aguardar o retorno
ao editor. A execução desse teste no aparelho continua pendente.
O portão local aprovou 641 testes (383 app, 258 domínio), lint sem achados bloqueantes,
release e compilação de testes de aparelho. As quatro mutações falharam como esperado.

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
  - A segunda execução está registrada abaixo. O teste do teclado continua pendente.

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

## O que falta validar

- Abertura do release R8 com assinatura definitiva, restauração do backup, teclado,
  TalkBack e fonte ampliada em aparelho. Use o procedimento em [DEVICE_TESTING.md](DEVICE_TESTING.md).
- Validar a migração até a v8 e os lembretes de rotina com o telefone bloqueado.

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
