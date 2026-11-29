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

**29/11/2026** · por: Coordenador · entrega **Pré-preenchimento configurável (ACT-03)** concluída

## Onde estamos

| | |
|---|---|
| **Branch** | `claude/determined-mccarthy-u3ttk4` |
| **PR aberto** | [#1](https://github.com/thiagojosetj/flowgym/pull/1) contra `main`, `clean`, CI verde |
| **Último portão rodado** | **609 testes** (374 app + 235 domain), **0 falhas**, lint só com `AndroidGradlePluginVersion` (0 achados bloqueantes no SARIF), `assembleRelease` OK |
| **Banco** | versão **4** |
| **Último ADR** | **ADR-0042** (gráficos em `Canvas`, sem biblioteca) |
| **Quem desenvolve** | o Coordenador e seu time (este arquivo). O **Claude** entrou como **revisor** (`CLAUDE.md`) |

## O que está pronto e provado

Fases 0 a 4 inteiras, Fase 5 em tudo que não toca no banco, **exercícios personalizados do
usuário (LIB-06)** + **proteção do `CatalogSeeder`**, **unidade de carga configurável (`kg` / `lb`,
PRODUCT_SPEC §16)** e **pré-preenchimento pela sessão anterior configurável (`ACT-03`, §4.3 e §16)**
em 29/11/2026:

- Criação, edição, visualização com selo "Personalizado", busca por apelidos e exclusão lógica
  (preservando vínculos em `exercise_muscle`/`exercise_equipment` para templates, snapshots de
  histórico e estatísticas por músculo PRG-04), tudo em JVM/Robolectric sem migração (v4).
- `CatalogSeederTest` agora prova que re-seed com catálogo mais novo mantém exercícios e técnicas
  do usuário ativos, visíveis e com seus vínculos intactos (todas as 4 guardas `WHERE owner_user_id IS NULL`
  de `CatalogDao` matam mutação).
- Unidade de carga configurável (`kg` / `lb`) persistida em `user_setting` (`weight_unit`, fallback
  seguro para `KILOGRAM`), seletor em `SettingsFragment` e conversão aplicada nos 7 pontos antes
  fixos em `KILOGRAM`, mantendo gramas no banco e nas comparações (ADR-0008). 13/13 mutações mortas.
- Pré-preenchimento pela sessão anterior configurável (`prefill_from_previous` em `user_setting`,
  ligado de fábrica, parsing estrito com fallback para `true`, switch em `SettingsFragment`, e
  respeitado nas sugestões e na confirmação de séries sem inventar número em faixas planejadas).
  9/9 mutações mortas.

O detalhe item por item, com todas as mutações e pendências de aparelho, está no
[`ROADMAP.md`](ROADMAP.md). Não copie para cá: lá é a fonte.

## Em andamento agora

**Próxima entrega da fila (sessão atual):** expansão do catálogo (`catalog.json` v2 → v3) + regenerar
`docs/EXERCISE_ART.md`.

## Próximo passo recomendado

Livre de aparelho **e** de banco novo (tudo compatível com a v4):

1. **Ampliar o catálogo** de exercícios (`catalog.json` v2 → v3 + `CatalogSeeder.BUNDLED_VERSION = 3` +
   regenerar `docs/EXERCISE_ART.md` via `tools/exercise_art_prompts.py`).
2. **Ilustração do movimento por exercício** — os prompts estarão em [`EXERCISE_ART.md`](EXERCISE_ART.md).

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
