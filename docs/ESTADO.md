# ESTADO — o bastão entre chats

> **Este arquivo é a memória que sobrevive à troca de chat.** Quem assume lê
> [`AGENTS.md`](../AGENTS.md), [`COORDENACAO.md`](COORDENACAO.md) e este arquivo, e continua.
>
> **Atualize-o em todo ponto de parada**, e commite junto com o código. Um `ESTADO.md` velho é pior
> que nenhum: ele faz o chat novo trabalhar com confiança sobre uma informação falsa.
>
> Escreva no passado e em fatos. "Deve funcionar" não vai aqui — vai em "pendente de aparelho".

---

## Atualizado em

**29/11/2026** · por: Coordenador · **Engine da Fase 6 (Rotinas, Metas, Aderência e Lembretes)** implementada no `:domain` (ADR-0043)

## Onde estamos

| | |
|---|---|
| **Branch** | `claude/determined-mccarthy-u3ttk4` |
| **PR aberto** | [#1](https://github.com/thiagojosetj/flowgym/pull/1) contra `main`, `clean`, CI verde |
| **Último portão rodado** | **633 testes** (377 app + 256 domain), **0 falhas**, **0 ignorados**, lint só com `AndroidGradlePluginVersion` (0 achados bloqueantes no SARIF), `assembleRelease` OK |
| **Banco** | versão **4** |
| **Último ADR** | **ADR-0043** (engine pura da Fase 6 no `:domain` antes da migração v5) |
| **Quem desenvolve** | o Coordenador e seu time (este arquivo). O **Claude** entrou como **revisor** (`CLAUDE.md`) |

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

O detalhe item por item, com todas as mutações e pendências de aparelho, está no
[`ROADMAP.md`](ROADMAP.md). Não copie para cá: lá é a fonte.

## Em andamento agora

Engine pura da Fase 6 entregue no `:domain` (`domain.routine`) sem tocar no banco v4. As demais
frentes listadas no item 2 dependem de decisão/insumos do dono antes de entrar no código
(termos de licença das ilustrações `LIB-05` para repo público, início da Fase 8 `backend/` ou
revisão da `ADR-0020` sobre idioma/locale).

## Próximo passo recomendado

1. **No dono (desbloqueia o projeto):** validar a **migração v3 → v4 em aparelho real** seguindo
   [`DEVICE_TESTING.md`](DEVICE_TESTING.md), abrir o APK release (R8) e configurar a keystore
   ([`DEVICE_SETUP.md`](DEVICE_SETUP.md)), liberando assim a **migração v5** (PRG-05, histórico de
   recordes, pirâmides em `template_exercise`, persistência/UI da Fase 6).
2. **Sem aparelho/v5 (se quiser priorizar antes disso):** estruturar `backend/` e `api/` (Fase 8,
   Spring Boot + OpenAPI) ou definir licença das imagens de `LIB-05` ([`EXERCISE_ART.md`](EXERCISE_ART.md)).

## Bloqueado, e em quem

**No dono** (nenhum agente consegue; não marque como feito):

1. Rodar [`DEVICE_TESTING.md`](DEVICE_TESTING.md) desde o passo 0 — em especial a **migração
   v3 → v4 com dados reais, com backup antes**.
2. Criar a keystore de release e os 4 secrets do GitHub ([`DEVICE_SETUP.md`](DEVICE_SETUP.md)).
3. Abrir o APK release (R8) pela primeira vez.
4. Conferir com fonte ampliada e com TalkBack.
5. Revisar e mesclar o PR #1.

**Na migração v5** (que por sua vez espera o item 1 acima):

- **PRG-05 (peso corporal)** e o **histórico** de recordes da §10.
- **Técnicas de escopo exercício** (pirâmides, PIR/PIV): `template_exercise` não tem coluna de
  técnica, então as duas técnicas seguem no catálogo sem uso.

## Decisões deste chat que ainda não estão em ADR

Nenhuma. As decisões de 27–28/11 estão no `PRODUCT_SPEC` (§6.3.1) e no `ROADMAP`; nenhuma delas
contradiz ADR existente, então não houve ADR novo.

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
