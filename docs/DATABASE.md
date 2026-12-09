# Banco de Dados

Modelo local (Room/SQLite) e sua correspondência futura no PostgreSQL. Regras de negócio que
usam esses dados estão em [PRODUCT_SPEC.md](PRODUCT_SPEC.md); a sincronização em [SYNC.md](SYNC.md).

## 1. Convenções

| Convenção | Regra | Motivo |
|---|---|---|
| Chave primária | `id TEXT` com **UUID** gerado no cliente (v7, ordenado por tempo) | Registros nascem offline em qualquer dispositivo sem colisão; o mesmo id vale no servidor e no iOS. O v7 melhora a localidade dos índices (B-tree) no PostgreSQL. |
| Tempo | `*_at INTEGER` = epoch **milissegundos UTC** | Sem ambiguidade de fuso; cálculo de cronômetro por subtração. |
| Data local | `local_date TEXT` ISO `YYYY-MM-DD` + `time_zone TEXT` (IANA) quando a data "do usuário" importa | Um treino às 23h30 em São Paulo pertence àquele dia no calendário, não ao dia UTC. |
| Cargas | `*_weight_g INTEGER` em **gramas** | Inteiros são exatos (sem erro de ponto flutuante), comparáveis por igualdade (PR "reps com a carga X") e seguros em JSON. kg/lb é só exibição (1 lb = 453,59237 g). |
| Enums de comportamento | `TEXT` com código estável (ex.: `WEIGHT_REPS`) | Legível, estável entre versões e plataformas; ordem de declaração em Java não importa. |
| Conteúdo configurável | Tabelas de dados (músculos, equipamentos, técnicas, conquistas, métricas corporais) | Expansível sem nova versão do app. |
| Exclusão | Raízes de agregado usam **exclusão lógica** (`deleted_at`) | Tombstones são necessários para sincronizar exclusões; histórico nunca é apagado em cascata. |
| Dono | `owner_user_id` em todo dado do usuário; `NULL` = catálogo do sistema | O banco nunca pressupõe um único usuário. |
| Sincronização | Só em **raízes de agregado**: `sync_status`, `server_version` (+ `created_at`, `updated_at`, `deleted_at`) | Filhos viajam junto com a raiz (ver SYNC.md §3). |
| Nomes | `snake_case`, tabelas no singular | Igual no Room e no PostgreSQL. |

`sync_status`: `PENDING` (alteração local ainda não enviada) ou `SYNCED`. Linhas do catálogo do
sistema nascem `SYNCED` e nunca são enviadas.

## 2. Esquema implementado — núcleo v3 + evoluções v4..v9 nas subseções (§2a–§2g)

```mermaid
erDiagram
    user_profile ||--o{ workout_template : "owner_user_id"
    muscle ||--o{ muscle : "parent_id"
    exercise ||--o{ exercise_muscle : ""
    muscle ||--o{ exercise_muscle : ""
    exercise ||--o{ exercise_equipment : ""
    equipment ||--o{ exercise_equipment : ""
    workout_template ||--o{ template_exercise : "CASCADE"
    exercise ||--o{ template_exercise : ""
    template_exercise ||--o{ template_set : "CASCADE"
```

### `app_metadata`
| Coluna | Tipo | Notas |
|---|---|---|
| `meta_key` | TEXT PK | `catalog_version`, `current_user_id`, `pr_history_version` |
| `meta_value` | TEXT NOT NULL | |

Fica dentro do banco (e não em SharedPreferences) para que catálogo e banco nunca fiquem
dessincronizados após backup/restauração. As consultas de dados do usuário filtram por
`owner_user_id = (SELECT meta_value FROM app_metadata WHERE meta_key = 'current_user_id')`: assim
as listas observadas reagem sozinhas a uma futura troca de conta, sem guardar o id em estado Java.

### `user_profile`
| Coluna | Tipo | Notas |
|---|---|---|
| `id` | TEXT PK | Identidade local criada na 1ª execução |
| `display_name` | TEXT NULL | |
| `is_local` | INTEGER NOT NULL | 1 = ainda sem conta no servidor |
| `remote_user_id` | TEXT NULL | Preenchido ao vincular conta (Fase 8/9) |
| `created_at`, `updated_at` | INTEGER NOT NULL | |

### `muscle` (catálogo, hierárquico)
| Coluna | Tipo | Notas |
|---|---|---|
| `id` | TEXT PK | UUID fixo do catálogo |
| `parent_id` | TEXT NULL FK → `muscle.id` | `NULL` = grupo; preenchido = subgrupo |
| `code` | TEXT NOT NULL UNIQUE | Ex.: `back`, `back.lats` |
| `name` | TEXT NOT NULL | pt-BR |
| `sort_order` | INTEGER NOT NULL | |

Hoje: 2 níveis (grupo → subgrupo), e o filtro por grupo usa `id = :g OR parent_id = :g`. O esquema
aceita mais níveis; se forem necessários, o filtro passa a usar CTE recursiva.

### `equipment` (catálogo)
`id` TEXT PK, `code` TEXT UNIQUE, `name` TEXT, `sort_order` INTEGER.

### `exercise`
| Coluna | Tipo | Notas |
|---|---|---|
| `id` | TEXT PK | |
| `owner_user_id` | TEXT NULL | `NULL` = sistema; preenchido = exercício personalizado do usuário |
| `code` | TEXT NULL UNIQUE | Slug estável do catálogo (ex.: `barbell_bench_press`); `NULL` em exercícios personalizados |
| `name` | TEXT NOT NULL | |
| `aliases` | TEXT NULL | Outros nomes usados em academias ("puxador", "pulley") |
| `search_text` | TEXT NOT NULL | `normalize(name + aliases)` — minúsculas, sem acentos |
| `description`, `instructions`, `tips`, `common_mistakes`, `notes` | TEXT NULL | Instruções: um passo por linha |
| `tracking_type` | TEXT NOT NULL | `WEIGHT_REPS`, `BODYWEIGHT_REPS`, `REPS_ONLY`, `DURATION`, `WEIGHT_DURATION` |
| `load_basis` | TEXT NOT NULL | `TOTAL` (barra/máquina) ou `PER_IMPLEMENT` (cada halter) |
| `implement_count` | INTEGER NOT NULL | Implementos simultâneos (2 = dois halteres) |
| `laterality` | TEXT NOT NULL | `BILATERAL` ou `UNILATERAL` |
| `is_active` | INTEGER NOT NULL | Status ativo/inativo |
| `created_at`, `updated_at`, `deleted_at` | INTEGER | |
| `sync_status`, `server_version` | TEXT, INTEGER NULL | |

### `exercise_muscle`
PK (`exercise_id`, `muscle_id`); `role` TEXT (`PRIMARY`/`SECONDARY`); `sort_order` INTEGER (o
primeiro PRIMARY é o destaque). FK para `exercise` com CASCADE. Índice em `muscle_id`.

### `exercise_equipment`
PK (`exercise_id`, `equipment_id`); `is_primary` INTEGER. Índice em `equipment_id`.

Exclusão lógica de exercício personalizado marca `is_active = 0`, `deleted_at` e `sync_status = PENDING`, mas **preserva** seus vínculos em `exercise_muscle` e `exercise_equipment`: templates salvos, sessões passadas e estatísticas por músculo (PRG-04) continuam funcionando. No re-seed do catálogo, `CatalogDao` protege exercícios e técnicas do usuário com `WHERE owner_user_id IS NULL`.

### `workout_template` (raiz de agregado)
| Coluna | Tipo | Notas |
|---|---|---|
| `id` | TEXT PK | |
| `owner_user_id` | TEXT NOT NULL | |
| `name` | TEXT NOT NULL | |
| `description` | TEXT NULL | |
| `notes` | TEXT NULL | Observação **permanente** do treino |
| `sort_order` | INTEGER NOT NULL | Ordem na lista "Meus treinos" |
| `archived_at` | INTEGER NULL | Arquivado ≠ excluído |
| `origin` | TEXT NOT NULL | `CREATED`, `DUPLICATED`, `IMPORTED` |
| `origin_template_id` | TEXT NULL | De onde veio a cópia (sem FK: pode ser de outro usuário) |
| `created_at`, `updated_at`, `deleted_at` | INTEGER | |
| `sync_status`, `server_version` | | |

### `template_exercise` (filho)
`id` TEXT PK · `template_id` FK CASCADE · `exercise_id` FK · `position` INTEGER · `rest_seconds`
INTEGER NOT NULL (0 = sem descanso automático) · `notes` TEXT NULL (observação permanente deste
exercício neste treino) · `side_mode` TEXT (`COMBINED`/`PER_SIDE`).

### `template_set` (filho) — "SetPlan"
`id` TEXT PK · `template_exercise_id` FK CASCADE · `position` INTEGER · `target_reps_min` /
`target_reps_max` INTEGER NULL (faixa 8–10; valor fixo quando iguais) · `target_weight_g` INTEGER
NULL · `target_duration_s` INTEGER NULL · `rest_seconds` INTEGER NULL (sobrescreve o do exercício) ·
`technique_id` TEXT NULL FK → `training_technique.id` (NULL = série normal de trabalho).

### `training_technique` (catálogo, v2)
| Coluna | Tipo | Notas |
|---|---|---|
| `id` | TEXT PK | UUID fixo do catálogo |
| `owner_user_id` | TEXT NULL | `NULL` = sistema; preenchido = técnica do usuário (futuro) |
| `code` | TEXT NOT NULL UNIQUE | Badge curto: `AQ`, `D`, `RP`, `MR`, `CL`, `F`, `PIR`, `PIV`, `SS`, `BI`, `TRI`, `GS` |
| `name` | TEXT NOT NULL | |
| `scope` | TEXT NOT NULL | `SET` (série), `EXERCISE` (sequência de séries), `GROUP` (liga exercícios) |
| `counts_as_working_set` | INTEGER NOT NULL | 0 no aquecimento: fica fora de volume e recordes |
| `description`, `instructions` | TEXT NULL | Conteúdo do ⓘ na interface |
| `params_schema` | TEXT NULL | JSON com parâmetros (quedas, mini-séries) — ainda não usado |
| `sort_order`, `is_active`, `created_at`, `updated_at` | | |

O índice único é só em `code` enquanto existirem apenas linhas do sistema. Antes de permitir técnicas
criadas pelo usuário, trocar por um índice em (`owner_user_id`, `code`) — lembrando que, no SQLite,
vários `NULL` são considerados distintos em índices únicos.

### `user_setting` (v2)
PK (`owner_user_id`, `setting_key`) · `value` TEXT · `updated_at` · `sync_status`. Chaves atuais:
`rest_default_seconds`, `rest_sound_enabled`, `rest_vibration_enabled`, `weight_unit` (`KILOGRAM` ou
`POUND`, com fallback para `KILOGRAM` em valor ausente ou corrompido) e `prefill_from_previous`
(`true` ou `false`, parsing estrito com fallback para `true` em valor ausente ou corrompido).
Preferências **da conta** ficam aqui (seguem o usuário para outro aparelho); as **do aparelho**
(tema, tamanho da interface) ficam em SharedPreferences.

**Por que filhos não têm `deleted_at`/`sync_status`:** o agregado "treino" é salvo e sincronizado
como uma unidade. Ao salvar, os filhos são substituídos em uma transação, **preservando seus UUIDs**
(o rascunho carrega os ids), então referências externas continuam válidas.

### `workout_session` (raiz de agregado, v3)
| Coluna | Tipo | Notas |
|---|---|---|
| `id` | TEXT PK | |
| `owner_user_id` | TEXT NOT NULL | |
| `template_id` | TEXT NULL | **Sem FK**: o template pode ser excluído sem tocar o histórico |
| `name` | TEXT NOT NULL | Snapshot do nome do treino no início |
| `notes` | TEXT NULL | Observação **desta sessão** |
| `status` | TEXT NOT NULL | `ACTIVE`, `COMPLETED`, `DISCARDED` |
| `started_at` | INTEGER NOT NULL | |
| `ended_at` | INTEGER NULL | |
| `time_zone` | TEXT NOT NULL | Fuso em que o treino foi feito |
| `local_date` | TEXT NOT NULL | Data ISO naquele fuso: é por ela que o calendário agrupa |
| `total_paused_ms` | INTEGER NOT NULL | **Cache**: recalculado das pausas ao finalizar; nenhuma leitura o trata como verdade |
| `rating` | INTEGER NULL | Avaliação 1–5 (sem interface ainda) |
| `rest_set_log_id` | TEXT NULL | Série cujo descanso está correndo (sem FK: estado transitório) |
| `rest_ends_at` | INTEGER NULL | **Instante** em que o descanso termina |
| `rest_remaining_ms_when_paused` | INTEGER NULL | Descanso congelado enquanto a sessão está pausada |
| `created_at`, `updated_at`, `deleted_at` | INTEGER | |
| `sync_status`, `server_version` | | |

Índices: `owner_user_id` e (`owner_user_id`, `local_date`).

**Uma sessão ativa por usuário** é garantida por `countActive()` + inserção **na mesma transação**, na
thread única de disco — não por índice: o Room não declara índice único parcial, e criar um por fora
faz a validação de esquema falhar ao abrir o banco (ADR-0032).

### `session_pause` (v3)
`id` TEXT PK · `session_id` FK CASCADE · `started_at` INTEGER NOT NULL · `ended_at` INTEGER NULL
(`NULL` = pausa aberta, ou seja, a sessão está pausada agora).

### `session_exercise` (v3)
`id` TEXT PK · `session_id` FK CASCADE · `exercise_id` FK (o catálogo só é desativado, nunca apagado)
· `template_exercise_id` TEXT NULL · `position` · **snapshots**: `exercise_name`, `tracking_type`,
`load_basis`, `implement_count`, `laterality`, `side_mode`, `rest_seconds`, `permanent_notes` ·
`notes` (da sessão) · `previous_session_exercise_id` (ponteiro congelado para a comparação, sem FK) ·
`started_at` NULL.

Músculos **não** são copiados: estatísticas por grupamento leem o catálogo atual, então uma correção
anatômica também corrige o passado (§4).

### `set_log` (v3)
`id` TEXT PK · `session_exercise_id` FK CASCADE · `parent_set_id` TEXT NULL (auto-FK: segmentos de
drop-set/rest-pause, ainda sem interface) · `position` · `technique_id` FK →
`training_technique.id` · **planejado**: `planned_reps_min`, `planned_reps_max`, `planned_weight_g`,
`planned_duration_s`, `planned_rest_seconds` (NOT NULL) · **realizado**: `weight_g`, `reps`,
`reps_left`, `reps_right`, `duration_s` · `status` (`PENDING`/`COMPLETED`/`SKIPPED`) · `completed_at`
· `notes`.

Um campo de realizado em `NULL` significa **"ainda não confirmado"**. Sugestões nunca são gravadas
aqui: elas são derivadas da sessão anterior (PRODUCT_SPEC §6.5). O pareamento com a sessão anterior é
por **ordinal entre as séries de trabalho**, calculado em Java (`WorkingSetPairing`), porque o SQLite
da API 28 não tem funções de janela — e porque dado derivado se corrige com um release, enquanto uma
coluna exigiria migration (ADR-0033).

### Leituras do histórico (Fase 4) — **sem mudança de esquema**

A Fase 4 não criou nem alterou nenhuma tabela: o banco continua na **versão 3**. Tudo o que o
histórico mostra já estava gravado desde a v3 — inclusive `local_date`, `time_zone` e `rating`, que
existiam sem ninguém ler. O que entrou foram consultas novas em `SessionDao`:

| Consulta | O que responde |
|---|---|
| `observeCompletedSessions()` / `findCompletedSessions()` | a lista, uma linha por sessão, com as pausas já somadas e os exercícios e séries feitas já contados em SQL |
| `findPreviousSessionOfTemplate(templateId, startedAt)` | a sessão anterior **do mesmo template**, para a comparação do §11 |

Três detalhes que não são opcionais:

- **`status = 'COMPLETED'` é explícito.** Uma sessão descartada também tem `ended_at`: "terminou" não
  é "aconteceu". Filtrar por `ended_at IS NOT NULL` traria o lixo de volta.
- **`parent_set_id IS NULL` na contagem de séries.** Hoje não existe nenhuma linha filha, mas os
  segmentos de drop-set/rest-pause vão ser exatamente isso — sem o filtro, o dia em que aquela tela
  entrar todas as sessões passadas passam a contar séries a mais, silenciosamente.
- **As pausas são somadas de `session_pause`, não lidas de `total_paused_ms`**, que é só cache (§2).

O **volume** continua fora do SQL, e de propósito: as regras do PRODUCT_SPEC §9 (carga por implemento
multiplicada, reps por lado somadas, peso corporal e séries por tempo fora) vivem em `SessionVolume`,
no `:domain`. Reimplementá-las em SQL daria à lista e à tela da sessão duas chances de discordar — e
a "N séries não incluídas no volume" tem de significar a mesma coisa nos dois lugares.

#### Invariante: `counts_as_working_set` **nunca muda** para um `technique_id` já publicado

Levantado na revisão adversarial de 28/09/2026 (ADR-0028) e **confirmado**: se uma série é aquecimento
não está gravado em `set_log`. A consulta faz `LEFT JOIN training_technique` e lê
`counts_as_working_set` **na hora da leitura**, então virar esse booleano numa técnica já existente
reescreveria o volume e a linha "N séries não incluídas no volume" de sessões **passadas**.

É dívida de modelagem **anterior** à Fase 4 (a coluna e o JOIN existem desde a v2/v3; o histórico só
foi a primeira tela onde isso ficaria visível) e **não é alcançável hoje**: `TechniqueDao` é somente
leitura, o único escritor é o `CatalogSeeder`, e ele só roda quando uma **nova versão do app** sobe o
`BUNDLED_VERSION`. Ou seja, só um release deliberado dispara isso.

**Regra, então:** mudar se um método conta como série de trabalho exige um **`technique_id` novo**,
nunca virar o booleano de um id já publicado. Uma técnica aposentada continua correta sozinha —
`deactivateSystemTechniques` só marca `is_active = 0` e o JOIN não filtra por isso, então sessões
antigas continuam lendo a definição que valia no dia.

Se um dia isso precisar ser **estruturalmente impossível** em vez de acordado: snapshot de
`counts_as_working_set` em `set_log`, o que é migration v4 + `4.json` + teste de migration. Não é
urgente e não bloqueou a Fase 4.

**Índices:** nenhum foi criado. `workout_session` tem índice em `owner_user_id`, e a ordenação por
`started_at` e a busca por `template_id` são varredura em cima disso. No volume de dados de uma pessoa
(centenas de sessões) isso não se mede; quando medir, um índice é uma migration v5 com teste, não um
ajuste solto.

## 2b. Esquema — versão 4 (grupos de exercícios)

Primeira mudança de esquema desde a v3. Só **cria**: duas tabelas novas e duas colunas anuláveis.
Nenhuma linha existente é reescrita, e um exercício sem grupo lê `group_id IS NULL` — que é o que
todo template e toda sessão gravados antes desta migration já têm.

### `template_exercise_group` (v4)
`id` TEXT PK · `template_id` FK CASCADE · `label` TEXT NOT NULL ("A", "B" → A1, A2) ·
`technique_id` FK → `training_technique` (NULL = agrupamento sem técnica) ·
`rest_after_round_s` INTEGER NOT NULL · `position` INTEGER NOT NULL.
Índices: `template_id`, `technique_id`.

### `session_exercise_group` (v4)
Mesma forma, ligada a `workout_session` (CASCADE), **mais `technique_code`**: o snapshot do badge.

O código é **gravado, não lido por JOIN**, e isso é de propósito. A revisão adversarial de
28/09/2026 achou exatamente essa exposição em `training_technique.counts_as_working_set`, que hoje
sobrevive só como invariante documentada porque snapshotar depois custaria outra migration. Aqui a
tabela é nova, então a coluna é de graça — e uma sessão passada continua mostrando o badge que
mostrava no dia.

### Colunas novas
`template_exercise.group_id` e `session_exercise.group_id`, ambas TEXT NULL com índice e
**`ON DELETE SET NULL`**. SET NULL e não CASCADE: desagrupar é uma edição normal, e CASCADE ali
apagaria o exercício junto com o grupo — perder o treino do usuário para corrigir um rótulo.

O descanso fica no **grupo**, não em cada exercício: numa supersérie A1/A2 ele começa quando a
**rodada** termina (PRODUCT_SPEC §6.3), então pertence à rodada, não a um exercício dela.

## 2c. Esquema — versão 5 (peso corporal e métricas corporais)

Primeira mudança de esquema após a validação em aparelho da v4. Só **cria** três tabelas novas e
semeia a definição `body_weight` — nenhuma tabela existente é alterada.

### `body_metric_definition` (catálogo, v5)
| Coluna | Tipo | Notas |
|---|---|---|
| `id` | TEXT PK | UUID fixo da métrica (`b8c4f1d2-6e9a-4f3c-9b2d-1a7e5c8d3f01` para `body_weight`) |
| `code` | TEXT NOT NULL UNIQUE | Código estável (`body_weight`) |
| `name` | TEXT NOT NULL | Nome em pt-BR (`Peso corporal`) |
| `unit` | TEXT NOT NULL | `"g"` para peso corporal (gramas inteiros, ADR-0008; conversão kg/lb só na borda) |
| `sort_order` | INTEGER NOT NULL | Ordem de exibição |

### `body_measurement` (raiz de agregado, v5)
| Coluna | Tipo | Notas |
|---|---|---|
| `id` | TEXT PK | UUID v7 |
| `owner_user_id` | TEXT NOT NULL | |
| `measured_at` | INTEGER NOT NULL | Epoch ms UTC da gravação |
| `local_date` | TEXT NOT NULL | Data ISO `YYYY-MM-DD` vivida pela pessoa |
| `source` | TEXT NOT NULL | `MANUAL` (PRG-05; futuras fontes externas na Fase 11) |
| `device_name` | TEXT NULL | Reservado para balanças/dispositivos (Fase 11) |
| `notes` | TEXT NULL | Observação opcional (em branco normaliza para `NULL`) |
| `created_at`, `updated_at`, `deleted_at` | INTEGER | Exclusão lógica (`deleted_at`) |
| `sync_status`, `server_version` | TEXT, INTEGER NULL | |

Índices: `owner_user_id` e (`owner_user_id`, `local_date`).

### `body_metric_value` (filho, v5)
`id` TEXT PK · `measurement_id` TEXT NOT NULL FK → `body_measurement.id` (`ON DELETE CASCADE`) ·
`metric_id` TEXT NOT NULL FK → `body_metric_definition.id` (`ON DELETE NO ACTION`) · `value` REAL
NOT NULL.

Índices: `measurement_id`, `metric_id` e índice **único** em (`measurement_id`, `metric_id`),
garantindo no banco que uma mesma medição nunca carregue duas vezes a mesma métrica. Modelo
chave-valor pronto para receber as métricas opcionais de bioimpedância da Fase 11 sem nova
migração.

## 2d. Esquema — versão 6 (histórico de recordes pessoais)

Primeira mudança de esquema após a v5: cria apenas `personal_record` e seus cinco índices, sem
alterar nenhuma tabela existente. O histórico de bancos anteriores é reconstruído uma única vez na
abertura (`PersonalRecordRepository.ensureBackfilled`, controlado por `app_metadata.pr_history_version`).

### `personal_record` (v6)
| Coluna | Tipo | Notas |
|---|---|---|
| `id` | TEXT PK | UUID v7 gerado no cliente |
| `owner_user_id` | TEXT NOT NULL | |
| `exercise_id` | TEXT NOT NULL FK → `exercise.id` (`ON DELETE NO ACTION`) | Catálogo só é desativado |
| `record_type` | TEXT NOT NULL | `MAX_WEIGHT`, `MAX_REPS_AT_WEIGHT`, `MAX_SET_VOLUME`, `MAX_SESSION_VOLUME`, `EST_1RM` |
| `value` | INTEGER NOT NULL | Valor do marco: gramas em carga/volume/1RM; número de reps em `MAX_REPS_AT_WEIGHT` |
| `weight_g` | INTEGER NULL | Carga exata em gramas que chaveia `MAX_REPS_AT_WEIGHT`; `NULL` em `MAX_WEIGHT` (onde `value` já é gramas) e recordes de volume |
| `reps` | INTEGER NULL | Repetições associadas à série recordista (`NULL` em `MAX_SESSION_VOLUME`) |
| `load_basis` | TEXT NOT NULL | `TOTAL` ou `PER_IMPLEMENT`, preservado do snapshot da sessão (volume usa `TOTAL`) |
| `session_id` | TEXT NOT NULL FK → `workout_session.id` (`ON DELETE CASCADE`) | Sessão em que o marco aconteceu |
| `set_log_id` | TEXT NULL FK → `set_log.id` (`ON DELETE SET NULL`) | Série específica do recorde (`NULL` em `MAX_SESSION_VOLUME` ou se a série for apagada) |
| `achieved_at` | INTEGER NOT NULL | Epoch ms UTC do registro |
| `is_baseline` | INTEGER NOT NULL | `1` na 1ª ocorrência do tipo (linha de base, sem celebração); `0` em superação real |

Índices: `owner_user_id`, (`owner_user_id`, `exercise_id`), `exercise_id`, `session_id` e `set_log_id`.

**Dado derivado e recalculável:** `PersonalRecordRepository` grava novos marcos dentro da mesma
transação de finalização do treino (`ActiveSessionRepository.finish`), e recalcula os exercícios
afetados dentro da transação de exclusão lógica de sessão (`HistoryRepository.delete`), usando a
mesma engine pura `PersonalRecordHistory` no `:domain`. Leitura em `PersonalRecordDao` também
exige `s.owner_user_id = current_user_id`, `s.deleted_at IS NULL` e `s.status = 'COMPLETED'`.

## 2e. Esquema — versão 7 (rotinas, ajustes, metas e vínculo de sessão)

Versão 7 adiciona as quatro tabelas da Fase 6 (`routine`, `routine_slot`, `routine_adjustment`,
`goal`) e duas colunas anuláveis em `workout_session` (`routine_id`, `routine_date`) com índice em
`routine_id`. **Não há FK em `workout_session.routine_id`:** excluir uma rotina nunca apaga nem
altera o histórico imutável de sessões.

### `routine` (raiz de agregado, v7)
| Coluna | Tipo | Notas |
|---|---|---|
| `id` | TEXT PK | UUID v7 gerado no cliente |
| `owner_user_id` | TEXT NOT NULL | |
| `name` | TEXT NOT NULL | |
| `kind` | TEXT NOT NULL | `WEEKLY` (fixa) ou `CYCLE` (N dias a partir da âncora) |
| `anchor_date` | TEXT NOT NULL | ISO `YYYY-MM-DD` da data âncora |
| `is_active` | INTEGER NOT NULL | Exclusividade por usuário garantida em transação ao ativar |
| `reminder_enabled` | INTEGER NOT NULL | `1` ligado, `0` desligado |
| `reminder_time` | TEXT NOT NULL | Horário local ISO `HH:mm` (ex.: `07:00`) |
| `reminder_lead_minutes` | INTEGER NOT NULL | Antecedência em minutos (`0..720`) |
| `created_at`, `updated_at`, `deleted_at` | INTEGER | Exclusão lógica (`deleted_at`) |
| `sync_status`, `server_version` | TEXT, INTEGER NULL | |

Índices: `owner_user_id`, (`owner_user_id`, `is_active`).

### `routine_slot` (filho, v7)
`id` TEXT PK · `routine_id` TEXT NOT NULL FK → `routine.id` (`ON DELETE CASCADE`) · `day_index`
INTEGER NOT NULL (`0..6` semanal; `0..N-1` ciclo) · `template_id` TEXT NULL (sem FK; `NULL` =
descanso planejado) · `label` TEXT NULL.
Índices: `routine_id` e índice **único** em (`routine_id`, `day_index`).

### `routine_adjustment` (eventos *append-only*, v7)
`id` TEXT PK · `routine_id` TEXT NOT NULL FK → `routine.id` (`ON DELETE CASCADE`) · `kind` TEXT NOT
NULL (`SHIFT`, `SKIP`, `SUBSTITUTE`) · `effective_date` TEXT NOT NULL (ISO `YYYY-MM-DD`) · `days`
INTEGER NOT NULL (`+k` adia, `-k` adianta, `0` nos demais) · `template_id` TEXT NULL (usado em
`SUBSTITUTE`) · `session_id` TEXT NULL FK → `workout_session.id` (`ON DELETE SET NULL`) ·
`created_at` INTEGER NOT NULL.
Índices: `routine_id`, (`routine_id`, `effective_date`), `session_id`. A posição no ciclo nunca é
armazenada como contador mutável — é derivada pela engine pura (`RoutineEngine`, ADR-0043).

### `goal` (raiz de agregado, v7)
`id` TEXT PK · `owner_user_id` TEXT NOT NULL · `kind` TEXT NOT NULL (`SESSIONS_PER_WEEK`) ·
`target` INTEGER NOT NULL (`1..14`) · `starts_on` TEXT NOT NULL (ISO `YYYY-MM-DD`) · `ends_on` TEXT
NULL · `is_active` INTEGER NOT NULL · `created_at`, `updated_at`, `deleted_at` · `sync_status`,
`server_version`.
Índices: `owner_user_id`, (`owner_user_id`, `is_active`).

### Colunas novas em `workout_session` (v7)
`routine_id` TEXT NULL (sem FK, com índice `index_workout_session_routine_id`) e `routine_date`
TEXT NULL (ISO `YYYY-MM-DD` do slot planejado que originou a sessão).

## 2f. Esquema — versão 8 (técnicas de exercício e conquistas)

Versão 8 adiciona o suporte a técnicas de escopo exercício (`PIR`/`PIV`) no planejamento e no
snapshot da sessão, além das três tabelas da Fase 7 (PRODUCT_SPEC §13).

### Colunas novas de técnica por exercício (v8)
- `template_exercise.technique_id` TEXT NULL FK → `training_technique.id` (`ON DELETE SET NULL`),
  com índice `index_template_exercise_technique_id`.
- `session_exercise.technique_id` TEXT NULL (sem FK: snapshot da sessão encerrada permanece
  independente de alterações posteriores no catálogo).

### `achievement_definition` (v8)
`id` TEXT PK · `owner_user_id` TEXT NULL (`NULL` = catálogo do sistema) · `code` TEXT NOT NULL
(índice único) · `category` TEXT NOT NULL (`STRENGTH`, `CONSISTENCY`, `ADHERENCE`, `VOLUME`,
`EXPERIENCE`, `RECORDS`) · `name` TEXT NOT NULL · `description` TEXT NOT NULL · `icon_key` TEXT NOT
NULL · `rule_type` TEXT NOT NULL · `exercise_id` TEXT NULL · `sort_order` INTEGER NOT NULL ·
`is_active` INTEGER NOT NULL. Índices: único em `code`, índice em `owner_user_id`.

### `achievement_tier` (v8)
`id` TEXT PK · `definition_id` TEXT NOT NULL FK → `achievement_definition.id` (`ON DELETE CASCADE`) ·
`level` INTEGER NOT NULL (`1..4`) · `name` TEXT NOT NULL (`Bronze`, `Prata`, `Ouro`, `Platina`) ·
`threshold` INTEGER NOT NULL. Índices: `definition_id` e único em (`definition_id`, `level`).

### `user_achievement` (v8)
`id` TEXT PK · `owner_user_id` TEXT NOT NULL · `definition_id` TEXT NOT NULL FK →
`achievement_definition.id` (`ON DELETE CASCADE`) · `tier_id` TEXT NOT NULL FK →
`achievement_tier.id` (`ON DELETE CASCADE`) · `unlocked_at` INTEGER NOT NULL · `session_id` TEXT
NULL FK → `workout_session.id` (`ON DELETE SET NULL`, preservando Q5 mesmo se sessões forem
removidas) · `sync_status` TEXT NOT NULL DEFAULT `'PENDING'` (adicionado na v9). Índices:
`owner_user_id`, `definition_id`, `tier_id`, `session_id` e único em (`owner_user_id`, `tier_id`).
Progresso é **calculado**, nunca armazenado.

## 2g. Esquema — versão 9 (cursores de sync, arquivo de conflitos e estado de envio de eventos)

Versão 9 adiciona as duas tabelas de suporte à Fase 9 (`SYNC.md` §4 e §6) e a coluna
`sync_status` (`DEFAULT 'PENDING'`) nas três tabelas de eventos *append-only* (`routine_adjustment`,
`personal_record`, `user_achievement`), evitando reenvio de eventos já confirmados pelo servidor.

### `sync_state` (v9)
| Coluna | Tipo | Notas |
|---|---|---|
| `scope` | TEXT PK | Ex.: `user:<uuid>` para o cursor de pull do usuário |
| `cursor` | INTEGER NOT NULL | Último `seq` recebido no `/api/v1/sync/pull` (`0` = resync completo) |
| `last_success_at` | INTEGER NULL | Epoch ms UTC da última sincronização bem-sucedida |
| `updated_at` | INTEGER NOT NULL | Epoch ms UTC da última atualização do cursor |

### `sync_conflict` (v9)
| Coluna | Tipo | Notas |
|---|---|---|
| `id` | TEXT PK | UUID v7 |
| `owner_user_id` | TEXT NOT NULL | Dono do registro |
| `entity_type` | TEXT NOT NULL | Tipo de agregado/entidade (`SYNC.md` §3) |
| `entity_id` | TEXT NOT NULL | UUID da entidade afetada |
| `strategy` | TEXT NOT NULL | `SERVER_WINS_ARCHIVE_LOCAL`, `CONFLICT_COPY`, `LWW_WITH_WARNING` |
| `local_payload` | TEXT NULL | Snapshot JSON da cópia local perdedora (recuperável em sessões/metas) |
| `server_version` | INTEGER NULL | Versão canônica do servidor envolvida |
| `summary` | TEXT NOT NULL | Mensagem visível ao usuário |
| `created_at` | INTEGER NOT NULL | Epoch ms UTC |
| `resolved_at` | INTEGER NULL | `NULL` enquanto não reconhecido pelo usuário |

Índices: `owner_user_id` e (`owner_user_id`, `resolved_at`).

## 3. Tabelas planejadas (próximas migrations)

### Fase 1 — mídia
`exercise_media`: `id`, `exercise_id`, `kind` (`IMAGE_START`, `IMAGE_END`, `THUMBNAIL`,
`ANIMATION`, `VIDEO`), `source_uri`, `local_path`, `mime_type`, `width`, `height`, `size_bytes`,
`duration_ms`, `license`, `attribution`, `sort_order`.

### Fase 2 — grupos de exercícios (o que falta)
- ✅ `template_exercise_group` e `template_exercise.group_id` entraram na **v4** (ver §2b).
- ✅ `template_exercise.technique_id` (esquema de séries por exercício, `PIR`/`PIV`) entrou na **v8**
  (ver §2f). Faltam parâmetros customizados opcionais (`.technique_params` em exercício/série).

### Fase 3 — o que ficou de fora da v3 (migrations futuras)
As sessões **já existem** (ver §2). Continuam planejados, e **não foram criados** na v3:
- `session_exercise_group` e `session_exercise.group_id` — entram com os grupos (supersérie), junto
  com `template_exercise_group`.
- ✅ `workout_session.routine_id` e `.routine_date` entraram na **v7** (ver §2e).
- Segmentos de drop-set/rest-pause: ✅ a coluna `set_log.parent_set_id` **existe** desde a v3, todas as consultas agregadas filtram `parent_set_id IS NULL` e o treino ativo já registra e persiste etapas via `ActiveWorkout` (`set_log.parent_set_id`).

### Fase 5 — recordes e peso corporal
- ✅ `personal_record` entrou na **v6** (ver §2d).
- ✅ `body_metric_definition`, `body_measurement` e `body_metric_value` entraram na **v5** (ver §2c).

### Fase 6 — rotinas e metas
- ✅ `routine`, `routine_slot`, `routine_adjustment`, `goal` e `workout_session.routine_id/.routine_date`
  entraram na **v7** (ver §2e).

### Fase 7 — conquistas
- ✅ `achievement_definition`, `achievement_tier` e `user_achievement` entraram na **v8** (ver §2f).

### Configurações e sync
- `user_setting`: **já implementada** (ver §2). Todas as preferências de conta atuais (`weight_unit`,
  `prefill_from_previous`, descanso padrão, som e vibração) já usam esta tabela.
- ✅ `sync_state` e `sync_conflict` entraram na **v9** (ver §2g).

### Somente no servidor — PostgreSQL (Flyway V1–V3 implementados)
- **Implementadas em `backend/src/main/resources/db/migration/V1__create_identity_tables.sql`:**
  - `app_user` (`id uuid PK`, `email`, `email_normalized` único, `email_verified`, `email_verified_at`,
    `display_name`, `created_at`, `updated_at`, `deleted_at` com índice parcial).
  - `user_credential` (`id uuid PK`, `user_id` FK `CASCADE`, `provider` `PASSWORD|GOOGLE`,
    `provider_subject`, `password_hash`, constraint `chk_user_credential_payload` e índices únicos
    `(user_id, provider)` e parcial `(provider, provider_subject)`).
  - `refresh_token` (`id uuid PK`, `user_id` FK `CASCADE`, `family_id`, `token_hash` único SHA-256,
    `device_label`, `issued_at`, `expires_at`, `revoked_at`, `replaced_by_id` FK `SET NULL`).
  - `email_verification_token` (`id uuid PK`, `user_id` FK `CASCADE`, `token_hash` único SHA-256,
    `expires_at`, `used_at`, `created_at`).
  - `password_reset_token` (`id uuid PK`, `user_id` FK `CASCADE`, `token_hash` único SHA-256,
    `expires_at`, `used_at`, `created_at`).
- **Implementadas em `backend/src/main/resources/db/migration/V2__create_sync_and_catalog_tables.sql` (Fase 9):**
  - `catalog_release` (`version integer PK`, `checksum`, `payload jsonb`, `published_at`).
  - `sync_aggregate` (PK `(owner_user_id, entity_type, entity_id)`, `server_version bigint`,
    `payload jsonb`, `client_updated_at`, `updated_at`, `deleted_at` com índice parcial).
  - `sync_event` (PK `(owner_user_id, entity_type, entity_id)`, `payload jsonb`, `client_created_at`,
    `created_at` para eventos *append-only* `routine_adjustment`, `personal_record`, `user_achievement`).
  - `change_log` (`seq bigserial PK`, `owner_user_id`, `entity_type`, `entity_id`, `server_version`,
    `deleted`, `created_at`, índice `(owner_user_id, seq)`).
  - `sync_user_retention` (`owner_user_id uuid PK`, `min_valid_cursor bigint`, `last_purged_at`).
- **Implementadas em `backend/src/main/resources/db/migration/V3__create_sharing_tables.sql` (Fase 10):**
  - `share_link` (`id uuid PK`, `owner_user_id uuid` FK `CASCADE`, `kind` `'WORKOUT_TEMPLATE'|'ROUTINE'`,
    `source_id text`, `title text`, `share_code text` único de 8 caracteres sem ambiguidade,
    `share_token text` único de 256 bits URL-safe, `include_planned_weights boolean DEFAULT false`,
    `include_notes boolean DEFAULT false`, `snapshot jsonb` imutável *whitelisted*, `created_at`,
    `expires_at` com constraint `expires_at > created_at`, `revoked_at`, índices
    `(owner_user_id, created_at DESC)` e `(owner_user_id, kind, source_id)`).
- **Android na Fase 10:** mantém o banco local Room na versão **9** (ADR-0047 — importação grava nos
  agregados existentes como cópia independente `TemplateOrigin.IMPORTED` e `SyncStatus.PENDING`).

## 4. Snapshots e histórico

- Sessões copiam do template e do exercício tudo o que é necessário para **reexibir e recalcular**
  a sessão (nome, semântica de carga, planejado por série). Mudar o template ou renomear um
  exercício não altera o passado.
- Excluir um template é **lógico** e não toca sessões (`workout_session.template_id` não tem FK).
- Músculos de um exercício **não** são copiados: estatísticas por grupamento usam o catálogo atual
  (a identidade do exercício é estável; correções anatômicas devem valer para o histórico).

## 5. Migrations

- `exportSchema = true`; os JSONs de esquema ficam versionados em `android-app/app/schemas/`.
- Toda mudança de esquema = nova versão + `Migration` explícita + teste de migration.
- **v1 → v2** (`AppDatabase.MIGRATION_1_2`): cria `training_technique` e `user_setting`, e adiciona
  `template_set.technique_id` (com FK e índice). O `MigrationTest` monta um banco v1 a partir do
  schema exportado, insere um treino e abre com o Room: se a migration divergir do esquema esperado,
  o teste falha (verificado quebrando o índice de propósito).
- **v2 → v3** (`AppDatabase.MIGRATION_2_3`): cria as quatro tabelas de sessão. **Só cria tabelas** —
  nada existente é tocado, então uma atualização interrompida não pode danificar os treinos que o
  usuário já tem. O `MigrationTest` vai de v1 a v3 e também prova o cascade: excluir uma sessão
  remove pausas, exercícios e séries.
- **v3 → v4** (`AppDatabase.MIGRATION_3_4`): cria `template_exercise_group` e
  `session_exercise_group`, e adiciona `group_id` (`ON DELETE SET NULL`) em `template_exercise` e
  `session_exercise`. Validada no SQLite real do aparelho (Galaxy S24+, API 37) via
  `MigrationOnDeviceTest`.
- **v4 → v5** (`AppDatabase.MIGRATION_4_5`): cria `body_metric_definition`, `body_measurement` e
  `body_metric_value` (com índice único em `(measurement_id, metric_id)` e cascade no filho) e
  semeia `body_weight` (`unit = "g"`) com `INSERT OR IGNORE`. O `MigrationTest` vai de v1 a v5 e
  prova a semente, a unicidade por medição/métrica e o cascade.
- **v5 → v6** (`AppDatabase.MIGRATION_5_6`): cria `personal_record` (com FKs `exercise` `NO ACTION`,
  `workout_session` `CASCADE` e `set_log` `SET NULL`, incluindo `load_basis`) e seus 5 índices. O
  `MigrationTest` vai de v1 a v6 e prova a preservação de `load_basis`/`is_baseline`, `SET NULL` ao
  excluir `set_log` e `CASCADE` ao remover `workout_session`.
- **v6 → v7** (`AppDatabase.MIGRATION_6_7`): cria `routine`, `routine_slot` (com índice único
  `(routine_id, day_index)` e `CASCADE`), `routine_adjustment` (`CASCADE` em `routine`, `SET NULL`
  em `workout_session`) e `goal`, e adiciona `workout_session.routine_id` (indexado, sem FK) e
  `workout_session.routine_date`. O `MigrationTest` vai de v1 a v7 e prova unicidade de slot,
  cascatas, `SET NULL` e vínculo na sessão.
- **v7 → v8** (`AppDatabase.MIGRATION_7_8`): adiciona `template_exercise.technique_id` (`ON DELETE
  SET NULL`, indexado), `session_exercise.technique_id` e as tabelas `achievement_definition`,
  `achievement_tier` e `user_achievement` (`ON DELETE SET NULL` em `session_id`, índice único em
  `(owner_user_id, tier_id)`). O `MigrationTest` vai de v1 a v8 e prova `SET NULL`, unicidade de
  desbloqueio e cascatas.
- **v8 → v9** (`AppDatabase.MIGRATION_8_9`): cria `sync_state` e `sync_conflict` (índices em
  `owner_user_id` e `(owner_user_id, resolved_at)`), e adiciona `sync_status TEXT NOT NULL DEFAULT
  'PENDING'` em `routine_adjustment`, `personal_record` e `user_achievement`. O `MigrationTest` vai
  de v1 a v9 e prova o estado de conflitos e o valor padrão `PENDING` nos eventos.
- **Nunca** `fallbackToDestructiveMigration` em builds de release: o usuário usa o app de verdade.

## 6. Correspondência com PostgreSQL (Fase 8)

| SQLite (Room) | PostgreSQL |
|---|---|
| `TEXT` UUID | `uuid` |
| `INTEGER` epoch ms | `timestamptz` (conversão na API: ISO-8601 UTC) |
| `INTEGER` gramas | `integer` |
| `INTEGER` 0/1 | `boolean` |
| `TEXT` enum | `text` + `CHECK` (ou tabela de referência) |
| `TEXT` JSON | `jsonb` |
| `server_version` | `bigint` incrementado a cada alteração aceita |
