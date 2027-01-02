# Teste em aparelho — Galaxy S24+

O CI verifica regras, telas e persistência na JVM e no emulador Android. Falta
conferir hardware, One UI, teclado, acessibilidade, som com tela apagada e avisos
no seu aparelho. Os testes usam dados fictícios. Preserve a instalação com seu histórico.

Este documento é o roteiro para fechar essas pendências. A ordem importa: o **passo 0** só dá para
fazer **uma vez**, antes de instalar a versão nova.

> **Primeira vez?** Faça antes o [`DEVICE_SETUP.md`](DEVICE_SETUP.md): ele instala o Android Studio
> e o SDK, libera a depuração no aparelho e deixa o `adb` respondendo. O passo 0 logo abaixo já usa
> `adb`, então sem aquilo pronto ele não roda.

---

## Isolamento dos testes locais

O Robolectric usa `android.app.Application` por padrão. Testes que precisam da
interface do FlowGym selecionam `TestGymApplication` explicitamente e usam o
banco em memória. Ao encerrar o ambiente de teste, a aplicação de teste
desconecta o observador de lembretes e fecha o banco. As migrações e a
simulação de reabertura continuam usando seus próprios arquivos temporários.
Não há dependência de `onTerminate` no Android instalado.

## Transferência entre instalações a partir da versão 0.9.0

1. Preserve a instalação que já contém treinos. Se a versão antiga for
   anterior à 0.9.0, primeiro faça a cópia de segurança do passo 0 abaixo.
   Para atualizar essa instalação, use o mesmo pacote e a chave original.
2. Finalize o treino em andamento. Em **Configurações → Backup local**, exporte para
   Downloads ou armazenamento interno. Use uma senha única e guarde-a fora
   do arquivo. Só considere a cópia válida após o aviso de verificação.
3. Na instalação de destino, antes de treinar ou mudar configurações de conta,
   abra **Configurações → Backup local → Restaurar backup**. Escolha seu arquivo,
   confirme e digite a senha. Só use arquivos que você mesmo gerou.
4. Confira as fichas, o último treino com suas séries, as medidas, os recordes
   e a rotina antes de aposentar a instalação antiga. O tema e o espaçamento
   permanecem os do destino. Confira a permissão de notificações no aparelho.
5. Volte a **Configurações** e confira o descanso, a unidade de peso, som, vibração
   e preenchimento com a série anterior. Feche e reabra a tela. Os cinco valores da
   cópia restaurada devem continuar lá sem exigir uma nova edição.

A cópia contém dados privados, inclusive exclusões lógicas. Evite pastas que
outros apps sincronizam automaticamente. Se cancelar a senha após escolher
um destino, pode restar um arquivo vazio. Não use esse arquivo para restaurar.
A restauração não mescla bancos. Nunca limpe o app que contém os dados para
testar uma cópia.

## 0. ANTES DE INSTALAR — a migração para a v8 com dados reais

A versão 0.7.0 atualiza o banco das **versões 4 a 7 para a 8**, em etapas. O teste automatizado (`MigrationOnDeviceTest`) prova
que a migration roda e que o Room valida o resultado, mas não prova nada sobre **os seus dados**.

**Privacidade e limite deste procedimento.** Desde o ADR-0050, as regras do app
excluem o backup automático em nuvem. A transferência direta de aparelho para
aparelho ainda depende do Android e pode levar o banco e as preferências.
Esta mudança não apaga backups antigos.

Os comandos com `run-as` abaixo servem para **debug**. Em uma instalação
**release**, mantenha o app e os dados intactos. Uma reinstalação ou a troca
de chave pode tornar o histórico inacessível. Não desinstale para contornar
uma falha de assinatura.

Se você já tem a versão debug instalada com dados reais, faça isto primeiro:

```bash
# 1. Confirme que o app atual está instalado e qual é o applicationId
adb shell pm list packages | grep flowgym
#   release → io.github.thiagojosetj.flowgym
#   debug   → io.github.thiagojosetj.flowgym.debug   (instalam lado a lado)

# 2. Pare o app. ATENÇÃO: force-stop NÃO consolida o WAL - ele mata o processo, e o SQLite só
#    faz checkpoint num fechamento limpo. Depois dele o gym.db-wal CONTINUA cheio. Serve só
#    para o app não escrever durante a cópia.
adb shell am force-stop io.github.thiagojosetj.flowgym.debug

# 3. Cópia de segurança do banco: os TRÊS arquivos, sempre. O Room usa WAL, então o gym.db
#    sozinho é meio banco - tudo gravado desde o último checkpoint está no gym.db-wal, e
#    restaurar só o .db perderia exatamente as sessões mais recentes.
#    GUARDE OS ARQUIVOS FORA DA PASTA DO REPOSITÓRIO: eles contêm os seus treinos e o seu
#    histórico, e o repositório é público. O .gitignore barra *.db como rede, não como permissão.
adb exec-out run-as io.github.thiagojosetj.flowgym.debug \
  cat databases/gym.db > gym-v4-backup.db
adb exec-out run-as io.github.thiagojosetj.flowgym.debug \
  cat databases/gym.db-wal > gym-v4-backup.db-wal
adb exec-out run-as io.github.thiagojosetj.flowgym.debug \
  cat databases/gym.db-shm > gym-v4-backup.db-shm
```

> ⚠️ **Nunca tire conclusão lendo o `gym.db` sozinho** - nem procurando um nome, nem lendo a
> versão do esquema no cabeçalho. Medido em 29/11/2026 num S24+: depois de criar um treino e dar
> force-stop, o `gym.db` seguia com a data da semeadura e **sem** o treino, enquanto o
> `gym.db-wal` crescia de 313 KB para 317 KB. A busca pelo nome dizia "não gravou" e o app
> estava **certo** - o registro estava no WAL, que é parte do banco. Para inspecionar, copie os
> três arquivos e abra com o `sqlite3`, que aplica o WAL; ou confie na própria tela do app, que
> lê os dois.

Guarde o conjunto original em pasta privada. Faça a verificação em outra cópia, com
os três arquivos lado a lado. Confira `PRAGMA integrity_check;` e os dados esperados no
SQLite. Se um arquivo não existir no aparelho, confirme isso antes de tratar a cópia
como completa. Não restaure o arquivo principal sozinho sobre um banco com WAL de
outra versão. Não faça testes de desinstalação em uma instalação com dados pessoais.
O comando `run-as` deste roteiro só serve para o pacote de debug.

**Antes de atualizar, anote** (ou tire print): quantos treinos você tem, quantas sessões no
histórico, e o nome + o volume de uma sessão específica. É com isso que você compara depois.

### O teste em si

Instale a versão nova **por cima**, sem desinstalar (desinstalar apaga o banco e o teste perde o
sentido):

```bash
cd android-app
./gradlew :app:installDebug
```

Abra o app. **O que tem de acontecer:**

- O app abre. Não crasha.
- Todos os treinos continuam lá, com os mesmos exercícios e as mesmas séries planejadas.
- O histórico mostra as mesmas sessões, com a mesma duração e o mesmo volume que você anotou.
- Nenhum exercício aparece com rótulo de grupo (A1/A2), porque nenhum grupo existia na v3.

**Como falha:** `IllegalStateException: Migration didn't properly handle...` ou
`Room cannot verify the data integrity`, com crash ao abrir. Pegue o log:

```bash
adb logcat -d | grep -iE "room|migration|sqlite|flowgym" | tail -40
```

Se isso acontecer, **pare** e me mande esse trecho — é defeito da migration, e os seus dados ainda
estão no backup.

---

## 1. Preparar o aparelho

Depurador ligado, cabo conectado e app instalado: tudo isso está no
[`DEVICE_SETUP.md`](DEVICE_SETUP.md), passo a passo. Daqui em diante este roteiro assume que

```bash
adb devices          # lista o aparelho como "device", não "unauthorized"
```

já funciona, e que a versão `debug` está instalada (a `release` não é assinada e o Android recusa
instalá-la).

Antes de começar, anote em qual API você está:

```bash
adb shell getprop ro.build.version.sdk    # 34 (Android 14), 35 (15), 36 (16), 37...
```

Esse número importa: as regras de tipo de foreground service que nunca rodaram aqui valem **da API
34 em diante**. `minSdk` do projeto é 28 e `targetSdk` é 37.

**Se o aparelho reportar 37**, é o caso mais severo possível e o melhor para achar defeito: com
`targetSdk` igual à API do aparelho, o Android **não aplica nenhuma camada de compatibilidade** — o
app recebe o comportamento novo inteiro, sem as concessões que um `targetSdk` menor ganharia. O que
passar aí passa em qualquer coisa abaixo. (Medido em 29/11/2026 num S24+ reportando 37.)

---

## 2. Testes instrumentados

### Compatibilidade na JVM

A tarefa `:app:testDebugUnitTest` executa 13 cenários também no Android 9 simulado (#103).
No relatório, confira os casos com o sufixo `[28]` ao lado da execução no SDK alvo. São
sete de assistência, dois de treino, dois de ficha e biblioteca, um de navegação e um
de Progresso. O teste de navegação representa o teclado antigo pelo espaço ocupado na
janela. Nas APIs modernas, envia a área e a visibilidade do teclado separadamente.

Na API 28, a aplicação de teste só simula a concessão interna do AndroidX se encontrar
no manifesto a declaração com proteção por assinatura e a solicitação pelo próprio
pacote. Nenhuma permissão do usuário é concedida por esse ajuste. O Robolectric usa
a JVM do computador. O teste não comprova a instalação nem o teclado de um Android 9 real.

### No GitHub Actions

Todos os bancos de teste usam a mesma cadeia de migrações da instalação
(`AppDatabase.migrations()`). A execução de 21/12 encontrou um erro específico
da cópia da lista no teste v2, que terminava em v5. A lista duplicada foi removida.

Cada PR e cada push na main executam os testes num emulador descartável de API 35 no Linux.
Nas primeiras trocas de aba, o teste espera a janela ter foco, o teclado fechar e o
item ficar visível na mesma posição em duas medições. Envia um toque pelo Espresso e
confere a seleção antes de procurar a tela de destino. Se o toque falhar, a verificação
termina com erro, sem repetir o gesto (#107).

O script `tools/check_emulator.sh` confere a quantidade de testes contra as anotações
`@Test` do código e exige sucesso. Depois ele abre o APK reduzido pelo R8 e verifica
a tela inicial com UI Automator. Essa cópia usa a chave de debug do executor e fica
fora dos artefatos de instalação. Em caso de falha, confira os logs no artefato
`reports`. O teste no CI não substitui a conferência física de notificações, bateria,
teclado, acessibilidade, assinatura definitiva ou atualização com dados pessoais.

### No aparelho

> 🔴 **Isto DESINSTALA o app e apaga o banco.** O `connectedAndroidTest` do AGP instala o app e o
> APK de teste, roda, e **remove os dois** no fim. Confirmado em 29/11/2026: depois da execução o
> app não estava mais no aparelho e só voltou com `:app:installDebug`.
>
> **Portanto rode esta seção ANTES do passo 0**, nunca depois. Seguir o documento na ordem dos
> números, com dados reais no aparelho, significa confirmar que a migração preservou o seu
> histórico e **apagá-lo em seguida** — e nada no comando sugere isso, porque você está "rodando
> testes", não desinstalando. Se já tem dados, faça o backup do passo 0 (os três arquivos) antes
> de rodar o que está aqui.

São 4, e cobrem o que o Robolectric não alcança:

```bash
cd android-app
./gradlew :app:connectedDebugAndroidTest
```

| Teste | O que prova |
|---|---|
| `MigrationOnDeviceTest.migratesFromVersion1KeepingThePlannedSets` | v1 → v8 no SQLite de verdade, preservando as séries |
| `MigrationOnDeviceTest.migratesFromVersion2CreatingTheSessionTables` | v2 → v8 |
| `MigrationOnDeviceTest.migratesVersion4KeepingExistingSessions` | v4 → v8, sessão preservada e definição de peso disponível |
| `MigrationOnDeviceTest.migratesVersion5KeepingBodyWeights` | v5 → v8, medições preservadas |
| `MigrationOnDeviceTest.migratesVersion6PreservingRoutines` | v6 → v8, rotina preservada |
| `MigrationOnDeviceTest.migratesVersion7PreservingExercises` | v7 → v8, exercícios antigos sem técnica atribuída |
| `DeviceSmokeTest.createsATemplateWithOneExerciseAndRemovesIt` | o fluxo básico na UI real |
| `ActiveWorkoutDeviceTest.startingAWorkoutPostsTheOngoingNotificationAndSurvivesLeavingTheApp` | **o foreground service `health` sobe e a notificação aparece** |

O relatório sai em `android-app/app/build/reports/androidTests/connected/`.

O teste de treino ativo exercita
`startForeground(..., FOREGROUND_SERVICE_TYPE_HEALTH)` numa API 34+. Se ele falhar com
`MissingForegroundServiceTypeException` ou `ForegroundServiceStartNotAllowedException`, o problema é
de manifest/permissão e eu preciso ver o stack trace.

---

## 3. Roteiro manual

Faça com `adb logcat` rodando numa janela:

```bash
adb logcat | grep -iE "flowgym|ActiveWorkoutService|ForegroundService|NotificationManager|Room"
```

### 3.1 Notificação e foreground service (API 34+) — pendência antiga, a mais crítica

1. Primeira vez que você iniciar um treino, o app pede **notificações**. **Permita.**
2. Inicie um treino. Puxe a barra de status.
   - ✅ Notificação persistente com o **nome do treino** e um **cronômetro que anda**.
   - ✅ Ações **Pausar** e **Abrir**.
   - ✅ Não dá para dispensar arrastando (é ongoing).
3. Confirme que o serviço está realmente em primeiro plano:
   ```bash
   adb shell dumpsys activity services io.github.thiagojosetj.flowgym.debug | grep -iE "isForeground|foregroundServiceType|ActiveWorkoutService"
   ```
   - ✅ `isForeground=true` e o tipo `health`.
4. Toque **Pausar** na notificação → o cronômetro congela, e na tela o estado é "pausado".
5. Toque **Abrir** → volta para o treino em andamento, não para a Início.
6. Saia do app pelo gesto de voltar e espere ~2 min com a tela apagada.
   - ✅ A notificação continua lá e o cronômetro continua certo (ele é calculado de timestamps, não
     incrementado — se ficar parado ou pular, é bug).

**Como falha:** o serviço morre logo após iniciar (já aconteceu neste projeto), ou
`ForegroundServiceStartNotAllowedException` no logcat.

### 3.2 Notificação NEGADA — o caminho que não pode perder dado

1. **Ajustes → Apps → FlowGym (debug) → Notificações → desligar.**
2. Inicie um treino e registre 2 séries.
3. Feche o app (gesto de voltar) e reabra.
   - ✅ A Início mostra "você tem um treino em andamento", e as 2 séries estão lá.
   - ✅ **O pior caso é treinar sem notificação. Perder uma série é bug.** (ADR-0034)

### 3.3 Alerta de descanso com a tela apagada

1. **Configurações do app → descanso padrão → 15 s**, som e vibração ligados.
2. Inicie um treino, confirme uma série, **apague a tela imediatamente**.
3. Espere 15 s sem tocar em nada.
   - ✅ Toca o som **e** vibra, com a tela apagada.
   - ✅ Ao acender, o descanso já terminou e **saiu da tela** (um descanso terminado que continuava
     aparecendo foi bug corrigido na Fase 3 — vale reconferir).
4. Repita no modo **Não perturbe** e anote o que acontece. Não sei dizer sem aparelho.

### 3.4 Force stop e reboot no meio do treino

1. Inicie um treino, registre 2 séries, deixe uma com valor digitado **sem confirmar**.
2. **Ajustes → Apps → FlowGym (debug) → Forçar parada.**
3. Reabra.
   - ✅ Faixa "treino em andamento" na Início; as 2 séries confirmadas estão lá.
   - ✅ O valor digitado e não confirmado também sobreviveu (ele é gravado ao sair do campo —
     ADR-0031).
4. Agora **reinicie o aparelho** com um treino em andamento e reabra.
   - ✅ Mesma coisa. A notificação **não** volta sozinha (não há BOOT_COMPLETED) — isso é esperado;
     ela volta quando você abre o treino.

### 3.5 Teclado real — inclui o que é novo neste PR

Numa sessão com muitos exercícios (monte um treino de ~8 exercícios × 5 séries):

1. Toque no campo de **carga** da primeira série.
   - ✅ Teclado numérico com **vírgula** (pt-BR). Digitar `42,5` funciona.
   - ✅ A linha que você está editando **não fica atrás do teclado**.
2. **Novo — registro por lado:** no editor, abra um exercício **unilateral** (ex.: rosca unilateral),
   marque **"por lado"**, salve, inicie o treino.
   - ✅ No lugar do campo único de reps aparecem **dois**, "E" e "D".
   - ✅ O botão **Próximo** do teclado salta de E para D; **Concluído** fecha.
   - ✅ Preencher só um lado e tocar ✓ → **recusa** com "Preencha os dois lados para concluir a
     série". Preencher os dois → conclui.
   - ✅ E 10 / D 9 e finalizar → o resumo diz **19 repetições**. Não 10, não 20.
3. **Novo — etapas de drop-set:** na linha de uma série, toque o botão **+** no cabeçalho da linha.
   - ✅ Aparece uma linha recuada "Etapa 1" com seus próprios campos.
   - ✅ Registre 40×10 na série e 30×8 / 20×6 em duas etapas, finalize.
   - ✅ O resumo diz **volume 760 kg** e **1 série feita** (não 3). É a decisão do §9.1/ADR-0037.

4. Em outro treino, digite **7** repetições e toque em **Finalizar** com o teclado aberto.
   A prévia deve contar uma série preenchida. Volte, mude para **9**, finalize e confira o resumo.
   Repita apagando as repetições e mantendo a carga. A prévia deve indicar uma série parcial.
5. Preencha uma etapa com **30 kg × 8** deixando a série principal vazia. Ao finalizar,
   confira se o aviso identifica a série. Volte, digite **40 kg × 10** na série principal
   e confira o resumo de **1 série**, **18 repetições** e **640 kg**.
6. Planeje uma barra fixa com **25 kg de assistência**. Confira a indicação no treino e confirme
   a sugestão com o campo de carga em foco. Na próxima sessão, confira a assistência em **Anterior**.
   Digite **20,5**, use **Trocar sinal** e confira o sinal de menos. Crie uma etapa com outra carga
   e alterne o sinal só nela. Gire a tela e confira os dois valores antes de concluir. Repita em lb.
   Com TalkBack, confira se o botão informa de qual série ou etapa muda o sinal. Em um exercício
   com barra e anilhas, confira que o botão não aparece e que colar **−20** impede a confirmação.

### 3.6 Cinco abas, teclado e fonte ampliada

1. Percorra **Início**, **Treinos**, **Exercícios**, **Histórico** e **Progresso**.
   Confira se cada aba mantém ícone, rótulo e destaque de seleção. A seta de voltar
   deve ficar oculta nessas cinco telas.
2. Em **Progresso**, abra **Peso corporal**. Confira se a barra inferior some e a seta
   de voltar aparece. Volte e confirme que a barra reaparece com **Progresso** selecionado.
3. Em **Exercícios**, abra o teclado pela busca. A barra deve sumir enquanto o teclado
   está aberto. Feche o teclado e confira se pode ir diretamente para **Progresso**.
4. Repita a 360 dp com a maior fonte disponível e com TalkBack. Registre se algum
   rótulo ficou cortado ou se o foco saiu da aba ao voltar. Confira também o resumo
   da sessão no histórico, a linha de série com quatro botões e a folha de agrupar.

### 3.6.1 Biblioteca em janela baixa

1. Aumente a fonte e abra **Exercícios** em paisagem. Com o teclado aberto, busque
   **supino**. Role a área acima da lista, escolha **Peito** e um subgrupo e confira se
   o texto da busca permanece. Role os resultados até o último e abra seus detalhes.
2. Em uma ficha, adicione exercícios. Selecione um resultado, mude a altura da janela e
   confirme a seleção. Confira se o botão fica acessível e se o exercício volta à ficha.
3. Repita com uma consulta sem resultados. Confira se dá para ler a mensagem inteira,
   limpar os filtros e voltar à busca usando também o TalkBack.

### 3.7 Novo — histórico

1. Finalize 3 sessões do mesmo treino, com cargas diferentes.
2. Aba **Histórico**:
   - ✅ Mais recentes primeiro; "Hoje"/"Ontem" nas recentes, data nas antigas.
   - ✅ Uma sessão **descartada** não aparece.
3. Abra a mais recente:
   - ✅ Duração total e efetiva, séries, repetições, volume.
   - ✅ Se alguma série ficou fora do volume (peso corporal, tempo, sem carga): a linha
     "N séries não incluídas no volume" **tem de estar lá**.
   - ✅ Comparação com a anterior: ↑ ↓ = e **percentual só quando o anterior era > 0**.
4. Teste a imutabilidade: **edite o treino** (renomeie, troque cargas, remova um exercício), volte ao
   histórico e abra a sessão antiga.
   - ✅ **Nada mudou.** Nome, exercícios e planejado continuam como eram no dia.
5. Vire o aparelho na tela de detalhe.
   - ✅ Redesenha igual, sem piscar e sem reconsultar (é carregado uma vez — ADR-0036).

### 3.8 Novo — supersérie

1. No editor de um treino com 2+ exercícios, menu ⋮ de um exercício → **"Agrupar com…"**.
   - ✅ Folha com os outros exercícios e um campo de descanso da rodada.
   - ✅ Marcar só um (ou nenhum) → recusa, nada é gravado.
2. Agrupe dois.
   - ✅ Os cards passam a ler **A1** e **A2**.
   - ✅ O descanso mostrado é o **da rodada**, não o do exercício.
3. **Salve o treino, reabra.** ✅ O grupo continua lá. (Era bug: salvar desagrupava tudo.)
4. **Duplique o treino.** ✅ A cópia também tem a supersérie. (Mesmo bug.)
5. Inicie o treino:
   - ✅ A tela mostra A1 e A2.
   - ✅ Confirme a série 1 de A1 → **não inicia descanso**.
   - ✅ Confirme a série 1 de A2 → **inicia** o descanso da rodada.
   - ✅ Faça fora de ordem (A2 antes de A1): o descanso começa quando o **segundo** terminar,
     qualquer que seja. É a regra do §6.3 como foi implementada.
6. **"Desagrupar"** → os rótulos saem e **os dois exercícios continuam no treino**.

### 3.9 TalkBack (acessibilidade)

**Ajustes → Acessibilidade → TalkBack → ligar.** Depois desligue, é cansativo.

- ✅ Na lista do histórico, a linha é anunciada com nome, data, **duração em palavras** ("58 minutos
  e 12 segundos", não "58 dois pontos 12"), exercícios e séries.
- ✅ Um exercício agrupado é anunciado "Grupo A, exercício 1: Supino", não "A1".
- ✅ Os campos por lado são anunciados "Repetições do lado esquerdo/direito", não "E"/"D".
- ✅ Na comparação, a direção é falada ("aumentou"/"diminuiu"), não só a flecha.

---

### Conferir o peso corporal

Em **Progresso → Peso corporal**, registre duas medições de teste. Confira data, hora,
gráfico e histórico. Troque a unidade em Configurações e confirme que os registros antigos
são convertidos. Feche e reabra. Cancele uma exclusão e confirme outra. Verifique
que os volumes de treino permaneceram iguais.

### Verificar a sessão em espaço reduzido

Com dados fictícios, aumente a fonte e selecione a interface Grande. Abra um treino
longo e registre uma série com descanso. Confira se o contador, o campo editado e os
quatro ajustes permanecem visíveis. Teste em retrato e paisagem ao abrir e fechar
o teclado. Quando a altura for pequena, a pausa muda para um ícone e a conclusão
usa a marca de seleção. Confira com o TalkBack se a ação muda de Pausar para Retomar.
O ícone de avançar deve anunciar Pular. Cancelar a confirmação de encerramento deve
preservar a série. Retorne à altura normal e confira se o cabeçalho completo reaparece.

## 4. O que me mandar

Para qualquer coisa que falhar:

```bash
adb logcat -d > logcat.txt          # logo depois do problema, antes de reabrir o app
adb bugreport flowgym-bug.zip       # se foi crash ou ANR
```

E diga: qual passo, o que esperava, o que viu, e `adb shell getprop ro.build.version.release` (a
versão do Android).

## 5. Checklist

- [ ] 0. Migração para a v8 com dados reais, sem perder nada
- [ ] 2. `connectedDebugAndroidTest` — 4/4 verdes
- [ ] 3.1 Notificação + serviço `health` em primeiro plano
- [ ] 3.2 Notificação negada não perde série
- [ ] 3.3 Som e vibração com a tela apagada
- [ ] 3.4 Force stop e reboot
- [ ] 3.5 Teclado real, por lado, etapas de drop-set
- [ ] 3.6 Cinco abas, navegação de retorno, teclado e fonte ampliada
- [ ] 3.7 Histórico, imutabilidade, rotação
- [ ] 3.8 Supersérie: rótulos, descanso da rodada, salvar e duplicar
- [ ] 3.9 TalkBack

### Rotinas e lembretes no telefone

- [ ] Criar uma semana fixa e um ciclo com descanso. Confirmar a prévia ao adiar,
  pular ou substituir e conferir se cancelar preserva o plano.
- [ ] Começar um extra, encerrá-lo e verificar o treino que ficou pendente.
  Trocar a rotina e reabrir o app para conferir a meta e o histórico.
- [ ] Ativar um lembrete, negar a permissão e depois concedê-la. Verificar o conteúdo
  na tela bloqueada, a desativação, o reinício e a troca de fuso. Anotar o horário
  de entrega com e sem economia de bateria. O horário do alarme é aproximado.

### Conquistas

- [ ] Verificar o resumo com vários níveis ganhos e a avaliação do treino em
  tela pequena e com fonte ampliada. A lista deve continuar rolável.
- [ ] Conferir o dia do treino perto da meia-noite, mudar o fuso e reabrir
  Progresso → Conquistas. O dia registrado deve ser o mesmo.
- [ ] Em uma instalação de teste, remover a sessão de origem e conferir que o
  progresso é recalculado e os níveis já obtidos permanecem.
