# HANDOVER — onde o projeto parou e como continuar

Documento de passagem de bastão. Leia depois do [`AGENTS.md`](../AGENTS.md), que é o contrato; este
aqui é o estado das coisas.

**Última atualização:** 30/11/2026.

---

## 1. Em uma tela

| | |
|---|---|
| **O que é** | App de musculação **offline-first**, Android, **Java** + Views/XML + Material 3 |
| **Estado** | 🟡 Dá para treinar com ele. Fases 0–4 feitas, Fase 5 feita em tudo que não toca no banco, engine da Fase 6 pronta no `:domain`. **A migração v3 → v4 e o serviço de primeiro plano foram verificados em aparelho em 29/11/2026** |
| **Branch de trabalho** | `claude/determined-mccarthy-u3ttk4`, **alinhada com a `main`** (`575d9d3`) depois do merge do PR #2 |
| **PR** | **nenhum aberto.** O [#1](https://github.com/thiagojosetj/flowgym/pull/1) foi mesclado em 29/11/2026 (`d50e3fd`) e o [#2](https://github.com/thiagojosetj/flowgym/pull/2) em 30/11/2026 (`575d9d3`), ambos como **merge commit** para preservar os corpos dos commits |
| **Portão** | **635 testes** (378 app + 257 domain), 0 falhas, 0 ignorados, lint só com o aviso de AGP, `assembleDebugAndroidTest` OK, `assembleRelease` OK |
| **Banco** | versão **4** |
| **Último ADR** | **ADR-0043** (engine pura da Fase 6 no `:domain`) |
| **Bloqueio principal** | a **keystore de release e os 4 secrets** do GitHub, e o **primeiro `assembleRelease` aberto no aparelho** (R8). Só o dono faz — veja §5 |
| **Quem desenvolve** | outra IA, a partir de [`PROMPT_PARA_A_PROXIMA_IA.md`](PROMPT_PARA_A_PROXIMA_IA.md). O Claude **revisa** (`CLAUDE.md`) |
| **Como é organizado** | um **Coordenador** fala com o dono e despacha os especialistas — [`COORDENACAO.md`](COORDENACAO.md) |
| **Onde o chat anterior parou** | [`ESTADO.md`](ESTADO.md). Leia **sempre** ao assumir um chat novo |

> ⚠️ **Quase nada neste projeto foi validado em aparelho** — e "quase" é novo. Em **29/11/2026**
> rodou a primeira bateria instrumentada num Galaxy S24+ (API 37) e provou **três** coisas: a
> **migração v3 → v4 em SQLite real** com dados, o **serviço de primeiro plano `health` com
> notificação persistente** e a sessão sobrevivendo à rotação. Todo o resto segue provado só em
> JVM/Robolectric, que **não prova nada sobre corrida de threads** (os testes usam executores
> síncronos). A lista completa está em [`ROADMAP.md`](ROADMAP.md): o que foi verificado em aparelho
> está na seção "Verificado em APARELHO — 29/11/2026", e o que falta em "Pendências conhecidas".

---

## 2. Ambiente: do zero ao portão verde

Você precisa de **JDK 21** e do **Android SDK** com a plataforma `android-37.0`.

```bash
# 1. SDK (se não tiver). Ajuste o destino se quiser outro lugar.
#    Pacotes necessários: "platforms;android-37.0" e "build-tools;37.0.0".
sdkmanager --install "platforms;android-37.0" "build-tools;37.0.0"

# 2. Diga ao Gradle onde o SDK está. Este arquivo NÃO é versionado.
echo "sdk.dir=/opt/android-sdk" > android-app/local.properties

# 3. O portão.
cd android-app
./gradlew :domain:test :app:testDebugUnitTest :app:lintDebug assembleRelease
```

A primeira execução baixa bastante coisa e demora. Depois disso, o portão completo leva cerca de
**2 minutos**.

**Se o Maven Central responder HTTP 429** (acontece atrás de alguns proxies corporativos, e o
culpado costuma ser um jar grande como o do Robolectric), aponte o Central para o espelho do Google
num init script **local da máquina**, nunca no repositório:

```groovy
// ~/.gradle/init.d/central-mirror.gradle  — contorno de ambiente, não configuração do projeto
settingsEvaluated { settings ->
    settings.pluginManagement.repositories { maven { url "https://maven-central.storage-download.googleapis.com/maven2/" }; gradlePluginPortal(); google() }
    settings.dependencyResolutionManagement.repositories { maven { url "https://maven-central.storage-download.googleapis.com/maven2/" }; google() }
}
```

**Não comite isso.** O `settings.gradle.kts` do projeto usa `FAIL_ON_PROJECT_REPOS` de propósito,
para haver um lugar só onde auditar de onde o código vem.

### Teste de mutação

É parte do trabalho (`AGENTS.md` §7). O jeito mais rápido é um script que aplica a mutação, roda um
subconjunto do portão, e **desfaz sempre**:

```python
# mut.py — uso: python3 mut.py ARQUIVO "TRECHO_ANTIGO" "TRECHO_NOVO" ":task::*FiltroDeTeste*" "rótulo"
import subprocess, sys, shutil
FILE, OLD, NEW, FILTER, LABEL = sys.argv[1:6]
shutil.copy(FILE, FILE + ".bak")
s = open(FILE, encoding="utf-8").read()
if OLD not in s:
    print("NAO APLICOU |", LABEL); shutil.move(FILE + ".bak", FILE); sys.exit(2)
open(FILE, "w", encoding="utf-8").write(s.replace(OLD, NEW, 1))
task, tests = FILTER.split("::")
r = subprocess.run(["./gradlew", task, "--tests", tests, "--max-workers=2"],
                   capture_output=True, text=True)
print(("KILLED   | " if r.returncode else "SURVIVED | ") + LABEL)
shutil.move(FILE + ".bak", FILE)
```

Guarde-o **fora do repositório** (ele é ferramenta de quem está trabalhando, não do projeto).

> ⚠️ **O `replace(OLD, NEW, 1)` troca só a PRIMEIRA ocorrência.** Se o trecho que você escolheu
> aparece mais de uma vez no arquivo, a mutação cai no lugar errado e você lê o resultado de um
> teste que não é o seu. Em 28/11/2026 isso deu uma mutação "SURVIVED" falsa: o trecho
> `" WHERE id = :id AND deleted_at IS NULL")` existia no `softDelete` **antes** do `setArchived`,
> então a mutação foi para o método errado. Confira com `grep -c` que o trecho é único antes de
> rodar — e um "SURVIVED" inesperado é motivo para desconfiar do trecho, não só do teste.

---

## 3. O que já existe

Resumo. O detalhe item a item está no [`ROADMAP.md`](ROADMAP.md); o que cada coisa **afirma** está
no [`PRODUCT_SPEC.md`](PRODUCT_SPEC.md).

| Fase | Estado | O que tem |
|---|---|---|
| 0 — Fundação | 🟡 | Projeto, Room v1, navegação, Material 3 claro/escuro, R8, CI |
| 1 — Biblioteca | 🟡 | 81 exercícios (v3), 13 grupos / 38 subgrupos, busca sem acento + apelidos, filtros, detalhe, **filtro de subgrupo por imagem** (51 silhuetas geradas de uma fonte só) |
| 2 — Templates | 🟡 | Criar/editar/duplicar/excluir, série a série, 12 técnicas, grupos (supersérie) |
| 3 — Treino ativo | 🟡 | Tela única, registro imediato, cronômetro por timestamps, descanso, notificação, registro **por lado**, **drop-set** em etapas, supersérie com descanso de rodada, finalização honesta |
| 4 — Histórico | ✅ em código | Lista, calendário do mês, detalhe só de snapshots, comparação série a série, excluir, avaliar 1–5, observação |
| 5 — Progresso | 🟡 | **PRG-01/02/03/04 prontos.** Falta só o que precisa de banco novo |
| 6+ | ⬜ | Rotinas, conquistas, backend, sync, compartilhamento, dados corporais |

### Mapa rápido do código que você provavelmente vai tocar

```
android-app/domain/.../domain/
├── session/SessionVolume.java        A §9 em código: o que conta no volume. Mexeu aqui,
│                                     mexeu em TODA tela que mostra número.
├── progress/ExercisePersonalRecords  Os recordes da §10, DERIVADOS (não há tabela)
├── progress/ExerciseProgress         Um exercício ao longo do histórico
├── progress/PeriodStatistics         O que uma semana/mês somou
├── progress/PeriodSession            Uma sessão como ponto de gráfico
├── progress/ProgressWindow           As janelas de filtro da PRG-02
└── progress/TrainingPeriod           Semana / mês / intervalo personalizado

android-app/app/.../
├── AppContainer.java                 A injeção manual. Todo repositório nasce aqui.
├── core/AppExecutors.java            diskIO + mainThread. Não existe outra thread.
├── data/local/dao/SessionDao.java    O DAO maior. MINE_SQL é o filtro de dono+não-excluído.
├── data/repository/ProgressRepository
├── ui/common/Today.java              "hoje" no fuso da PESSOA
├── ui/common/PickedDays.java         o seletor de datas fala UTC
├── ui/common/SafeNavigation.java     navegação que ignora toque que a tela não serve mais
└── ui/progress/SessionChartView.java O gráfico, desenhado em Canvas (ADR-0042)
```

---

## 4. Por onde começar

Em ordem. O primeiro item é do **dono**, não seu.

### 4.1 🟢 Desbloqueado: a migração v3 → v4 rodou em aparelho (29/11/2026)

Era o bloqueio principal deste documento desde a Fase 3. `MigrationOnDeviceTest` passou num
**Galaxy S24+ (API 37)** com `runMigrationsAndValidate`, em SQLite real, e `ServiceOnDeviceTest`
provou o serviço de primeiro plano `health` com notificação persistente.

Com isso **a versão 5 do banco está liberada** — ela empilha sobre uma v4 que já rodou com dados.

> Uma ressalva honesta, que está também no `ROADMAP.md`: o teste constrói o banco v3 **pelo próprio
> esquema do Room**, não a partir do banco que estava no aparelho do dono. Ele prova que a migração
> v3 → v4 roda e valida em SQLite real; não prova que *aquele* banco específico migra sem perda. O
> dono já tem o backup de 397 KB se algum dia a diferença importar.

### 4.2 Agora que a v4 está provada: Fase 5, o resto

| item | o que é | por que está parado |
|---|---|---|
| **PRG-05** | registro de peso corporal + gráfico | tabelas novas → migração **v5**, agora **liberada** |
| **Histórico de recordes** (§10) | guardar **cada PR já batido**, não só o atual | tabela `personal_record` → migração **v5**, agora **liberada** |

Nota importante sobre o segundo: os recordes de **hoje** já funcionam e são **derivados** do
histórico, sem tabela nenhuma — é o que `ExercisePersonalRecords` faz. O que falta é só o
**histórico** deles ("cada novo PR é um novo registro"), que é a única pergunta que o cálculo não
consegue responder.

### 4.3 Coisas que não precisam de aparelho nem de banco novo

- **Fase 1**: ilustração do movimento por exercício (os 81 prompts já estão em
  `docs/EXERCISE_ART.md`). Catálogo ampliado para v3 (81 exercícios) e **exercícios personalizados**
  (LIB-06) já foram entregues em 29/11/2026 sem migração.
- **Fase 2**: técnica do grupo, editar grupo depois de criado e **arquivar/desarquivar** já foram
  feitos (27–28/11/2026). Sobra: técnicas de escopo **exercício** (pirâmides), e essa **precisa da
  v5** — `template_exercise` não tem coluna de técnica, então PIR e PIV seguem sem uso.
- **Fase 6 em diante**, se o dono quiser avançar em vez de fechar pendências.

### 4.4 Uma pendência de produto registrada, não resolvida

A §10 compara "a carga exata em gramas". Com isso, **12 kg por halter empata com uma barra de
12 kg**, apesar de ser o dobro do trabalho. Está implementado como a §10 está escrita. Misturar
bases no mesmo exercício é raro (normalmente são dois exercícios diferentes do catálogo), mas se
for para mudar a regra, **muda na §10 primeiro** — e isso é decisão do dono.

---

## 5. O que só o dono pode fazer

Nenhum agente consegue estes. Não marque nenhum como feito.

1. ~~Rodar `docs/DEVICE_TESTING.md` desde o passo 0 — em especial a migração v3 → v4 com dados
   reais.~~ **Feito em 29/11/2026** no Galaxy S24+ (API 37), com backup de 397 KB antes. Três de
   quatro testes passaram; o quarto (`DeviceSmokeTest`) segue vermelho e é **defeito do teste**, não
   do app — veja o `ROADMAP.md`.
2. **Criar a keystore de release e os 4 secrets do GitHub** (`docs/DEVICE_SETUP.md`). Sem a chave,
   o CI não publica APK — e isso é o comportamento certo, porque o Android recusa instalar um APK
   sem assinatura.
3. **Abrir o APK release (R8) pela primeira vez** — uma regra de `keep` faltando só aparece aí.
4. **Conferir com fonte ampliada e com TalkBack.**
5. ~~Revisar e mesclar o PR #1.~~ **Feito em 29/11/2026** (`d50e3fd`, merge commit para preservar os corpos dos 68 commits).
6. Decidir o que foi deixado como pergunta de produto (seção 4.4) e qualquer ADR com que ele
   discorde.

---

## 6. Antes de abrir o teclado, um checklist

- [ ] Li o `AGENTS.md` inteiro.
- [ ] Li o `PRODUCT_SPEC.md` da parte que vou mexer — inclusive o que ele **se recusa** a afirmar.
- [ ] Procurei no `DECISIONS.md` se já existe um ADR sobre isto.
- [ ] Sei em que branch estou e que **não** devo empurrar para `main`.
- [ ] Rodei o portão **antes** de mudar qualquer coisa, para saber que ele já estava verde.
- [ ] Vou escrever o teste descrevendo a **regra**, e depois quebrar a regra para ver o teste
      morrer.
- [ ] Vou atualizar a documentação **no mesmo commit**.
- [ ] Não vou marcar como feito nada que eu não consiga provar aqui.
