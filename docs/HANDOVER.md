# HANDOVER — onde o projeto parou e como continuar

Documento de passagem de bastão. Leia depois do [`AGENTS.md`](../AGENTS.md), que é o contrato; este
aqui é o estado das coisas.

**Última atualização:** 09/12/2026.

---

## 1. Em uma tela

| | |
|---|---|
| **O que é** | App de musculação **offline-first**, Android, **Java** + Views/XML + Material 3 + backend Spring Boot 4.1 |
| **Estado** | 🟢 Fases 0–10 implementadas (biblioteca v3/81 exercícios, treinos, histórico, progresso, peso corporal, histórico de PRs, rotinas + WorkManager, conquistas, conta + sync HTTPS offline-first, compartilhamento QR/deep link, exportação offline JSON/CSV e localização completa `values-en`), **mas v5–v10+ ainda não foram exercitadas em aparelho físico** |
| **Branch de trabalho** | `claude/determined-mccarthy-u3ttk4`, **à frente da `main`** (`575d9d3`) |
| **PR** | **nenhum aberto.** O [#1](https://github.com/thiagojosetj/flowgym/pull/1) foi mesclado em 29/11/2026 (`d50e3fd`) e o [#2](https://github.com/thiagojosetj/flowgym/pull/2) em 30/11/2026 (`575d9d3`), ambos como **merge commit** para preservar os corpos dos commits |
| **Portão Android** | **785 testes JVM** (`477` `:app` + `308` `:domain`), 0 falhas/ignorados, lint com **0 achados bloqueantes** no `lint-results-debug.xml` (apenas 3 avisos `AndroidGradlePluginVersion`), `assembleRelease` OK e `assembleDebugAndroidTest` OK (**10** testes instrumentados) |
| **Portão Backend** | `cd backend && ./mvnw clean verify`: **61 testes** (PostgreSQL 17 via Testcontainers + `OpenApiContractTest` + proxy confiável + configuração operacional), 0 falhas/erros/ignorados |
| **Banco** | Android Room **v9** (`9.json`) · Backend PostgreSQL Flyway **V3** |
| **Último ADR** | **ADR-0050** (exportação offline-first JSON/CSV via Storage Access Framework) |
| **Bloqueio principal** | Testes no **aparelho físico** (`DEVICE_TESTING.md`, migrações v5→v9 com dados reais), keystore de release / secrets do GitHub, e **primeiro `assembleRelease` aberto no aparelho** (R8). Só o dono faz — veja §5 |
| **Quem desenvolve** | o Coordenador e seu time, a partir do [`AGENTS.md`](../AGENTS.md) e [`COORDENACAO.md`](COORDENACAO.md). O Claude **revisa** (`CLAUDE.md`) |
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
| 0 — Fundação | ✅ em JVM | Projeto, Room v9, navegação, Material 3 claro/escuro, R8, CI (Android + Backend), tradução completa `values-en` |
| 1 — Biblioteca | ✅ em JVM | 81 exercícios (v3 autorais), 13 grupos / 38 subgrupos, exercícios personalizados (`LIB-06`), proteção `CatalogSeeder`, busca sem acento + apelidos, filtros, detalhe, **51 silhuetas SVG/vector** |
| 2 — Templates | ✅ em JVM | Criar/editar/duplicar/arquivar/excluir, série a série, 12 técnicas (incl. `PIR`/`PIV` na v8), grupos (supersérie) |
| 3 — Treino ativo | ✅ em JVM | Tela única, registro imediato, cronômetro por timestamps, descanso, notificação (`health` validado na v4), registro **por lado**, **drop-set** em etapas, supersérie com descanso de rodada, finalização honesta |
| 4 — Histórico | ✅ em JVM | Lista, calendário do mês, detalhe só de snapshots, comparação série a série, excluir, avaliar 1–5, observação |
| 5 — Progresso | ✅ em JVM | **PRG-01/02/03/04/05**, **Peso corporal** + **Bioimpedância** (v5), **Histórico de recordes `personal_record`** (v6), `1RM estimado` |
| 6 — Rotinas & metas | ✅ em JVM | Rotina semanal fixa e cíclica (v7), ajustes *append-only* (`SHIFT`/`SKIP`/`SUBSTITUTE`) com prévia antes/depois, metas semanais, lembretes WorkManager |
| 7 — Conquistas | ✅ em JVM | 36 medalhas progressivas (`achievement_definition`/`tier`/`user_achievement` v8), filtro por categoria |
| 8–10 — Backend, Sync & Compartilhamento | ✅ em JVM + Testcontainers | Backend Spring Boot 4.1 (Flyway V1–V3 + OpenAPI), Conta + JWT/`AndroidKeyStore`, Sync incremental offline-first (v9 + V2), Compartilhamento QR/deep link/Web `/s/{codigo}`, rate limit com proxy confiável, Exportação JSON/CSV (ADR-0050) |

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

Leia [`ESTADO.md`](ESTADO.md) e [`ROADMAP.md`](ROADMAP.md) antes de qualquer alteração.

### 4.1 🟡 Estado do banco e bloqueio de aparelho (v4 validada → v5..v9 pendentes)

Em **29/11/2026**, `MigrationOnDeviceTest` (`v3 → v4`) e o foreground service `health` passaram no **Galaxy S24+ (API 37)**. Depois disso, o esquema evoluiu até **v9** (`v5` peso corporal, `v6` histórico de recordes, `v7` rotinas/metas, `v8` técnicas `PIR`/`PIV` + conquistas, `v9` tabelas de sync) e o backend recebeu **Flyway V1–V3**. Tudo isso está coberto por `MigrationTest` na JVM e compilado em `MigrationOnDeviceTest` (`v1..v8 → v9`), **mas v5–v9 ainda não rodaram num aparelho físico**. Por contrato (`AGENTS.md` §5), **não crie a v10** até o dono validar no aparelho com [`DEVICE_TESTING.md`](DEVICE_TESTING.md).

### 4.2 O que está pronto vs. o que depende do dono

- **Código e testes automatizados:** Fases 0 a 10, exportação offline JSON/CSV (ADR-0050), localização `values-en` e endurecimento operacional do backend estão prontos e verdes nos portões Android + Backend.
- **Depende do dono (sem automação possível):** execução completa de [`DEVICE_TESTING.md`](DEVICE_TESTING.md) no Galaxy S24+ (após backup WAL dos 3 arquivos), revisão de licenciamento antes de eventual inclusão de arte em [`EXERCISE_ART.md`](EXERCISE_ART.md), definição de domínio HTTPS próprio (`SHARING_PUBLIC_BASE_URL` / App Links) caso deseje links web em produção, e configuração da keystore de release no GitHub (`DEVICE_SETUP.md`).

### 4.3 Uma pendência de produto registrada, não resolvida

A §10 compara "a carga exata em gramas". Com isso, **12 kg por halter empata com uma barra de
12 kg**, apesar de ser o dobro do trabalho. Conforme orientação do dono em 30/11/2026, está
implementado como a §10 está escrita, preservando `load_basis` no snapshot (`personal_record`). Se
no futuro for para mudar a regra, **muda na §10 primeiro** — e isso é decisão do dono.

---

## 5. O que só o dono pode fazer

Nenhum agente consegue estes. Não marque nenhum como feito.

1. ~~Rodar `docs/DEVICE_TESTING.md` desde o passo 0 — migração v3 → v4.~~ **Feito em 29/11/2026** no Galaxy S24+ (API 37). **Pendente agora:** rodar [`DEVICE_TESTING.md`](DEVICE_TESTING.md) para validar **v5 → v9**, `connectedDebugAndroidTest` (**10/10**), Fases 5–10, SAF JSON/CSV e `en-rUS` a 360 dp em aparelho físico.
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
