# Teste em aparelho — Galaxy S24+ (até a v9)

Tudo neste repositório foi provado em JVM (JUnit + Robolectric + `@GraphicsMode(NATIVE)` para os
gráficos e mapas anatômicos; no backend com PostgreSQL 17 real via Testcontainers). **Isso não prova
nada de aparelho real**: os testes Android usam executores sincronizados, então nenhuma consulta
chega "depois", o Robolectric mede texto a 1 px por caractere e nada do foreground service,
notificações em segundo plano/Doze, `WorkManager` com rede `CONNECTED` e backoff após reboot,
`AndroidKeyStore`, teclado real, TalkBack ou APK encolhido pelo R8 roda ali.

Este roteiro cobre **todas as entregas até o banco v9** (Fases 0 a 7 + Bioimpedância + redesign
anatômico + configurações §16 + **Fase 9 — Conta e Sync**).

> **Primeira vez configurando ADB/Android Studio?** Siga antes [`DEVICE_SETUP.md`](DEVICE_SETUP.md).

---

## 0. ANTES DE INSTALAR — backup e migração com dados reais (v4 → v9)

Se você já tem o FlowGym instalado no aparelho com treinos e sessões reais, faça o backup dos **três
arquivos** antes de instalar por cima — o SQLite roda em modo WAL e ler/copiar só o `gym.db` perde
dados recentes ainda no `gym.db-wal`.

```bash
# 1. Confirme qual é o pacote instalado
adb shell pm list packages | grep flowgym
#   release → io.github.thiagojosetj.flowgym
#   debug   → io.github.thiagojosetj.flowgym.debug   (instalam lado a lado)

# 2. Pare o processo só para evitar escrita concorrente durante a cópia
adb shell am force-stop io.github.thiagojosetj.flowgym.debug

# 3. Cópia de segurança FORA da pasta do repositório (o repositório é público!)
adb exec-out run-as io.github.thiagojosetj.flowgym.debug cat databases/gym.db > gym-backup.db
adb exec-out run-as io.github.thiagojosetj.flowgym.debug cat databases/gym.db-wal > gym-backup.db-wal
adb exec-out run-as io.github.thiagojosetj.flowgym.debug cat databases/gym.db-shm > gym-backup.db-shm
```

Antes de atualizar, anote quantos treinos, exercícios personalizados e sessões você tem no histórico.
Em seguida, instale o build novo **por cima** (sem desinstalar):

```bash
cd android-app
./gradlew :app:installDebug
```

Ao abrir o app:
- ✅ Não crasha (`Migration v4 → v5 → v6 → v7 → v8 → v9` conclui sem `IllegalStateException`).
- ✅ Treinos, exercícios personalizados, grupos A1/A2 e sessões antigas permanecem idênticos.
- ✅ Ao abrir Progresso de um exercício antigo pela primeira vez após v6, o backfill preenche o
  histórico de recordes sem travar.

Se falhar, colete o log imediatamente:
```bash
adb logcat -d | grep -iE "room|migration|sqlite|flowgym" | tail -50
```

---

## 1. Preparar e conferir a API do aparelho

```bash
adb devices
adb shell getprop ro.build.version.sdk    # 34+, idealmente 37 (S24+)
```

---

## 2. Testes instrumentados (`connectedDebugAndroidTest`) — 10 testes

> 🔴 **ATENÇÃO — isto DESINSTALA o app de debug e APAGA o banco do aparelho!** Se tiver dados
> reais no `.debug`, faça o backup da Seção 0 **antes** de rodar este comando e restaure/reinstale
> depois.

```bash
cd android-app
./gradlew :app:connectedDebugAndroidTest
```

| Classe / Teste | O que prova no aparelho real |
|---|---|
| `MigrationOnDeviceTest` (8 testes: v1→v9, v2→v9, v3→v9, v4→v9, v5→v9, v6→v9, v7→v9, v8→v9 com dados reais) | Todas as migrações do SQLite real até a **v9** preservando linhas representativas de cada versão e batendo exatamente com os JSONs exportados em `schemas/` |
| `ActiveWorkoutDeviceTest` | Foreground service `health` + notificação persistente na API 34+/37 sobrevivendo sair do app |
| `DeviceSmokeTest` | Catálogo v3 (81 exercícios), teclado real, `ExercisePlanSheet`, criação e exclusão de treino |

Relatório em `android-app/app/build/reports/androidTests/connected/`.

---

## 3. APK Release com R8 (regra `keep` em execução real)

> O portão na JVM prova que `assembleRelease` **compila** com R8, nunca que o APK abre sem
> `ClassNotFoundException` / `MissingMethod` por reflexão do Room ou do WorkManager.

Se você já configurou a keystore de assinatura ([`DEVICE_SETUP.md`](DEVICE_SETUP.md) §8):
1. Instale o APK release assinado (`app-release.apk`).
2. Abra, crie um treino, adicione `PIR` ou `PIV`, registre uma série, finalize a sessão, abra Peso
   corporal (com bioimpedância), Rotinas e Conquistas.

---

## 4. Roteiro manual completo no aparelho

Rode junto num terminal:
```bash
adb logcat | grep -iE "flowgym|ActiveWorkoutService|ForegroundService|WorkManager|Room"
```

### 4.1 Navegação, 5 abas e fonte ampliada / `UiScale` (§16)
1. Navegue pelas **5 abas**: **Início**, **Treinos**, **Exercícios**, **Histórico**, **Progresso**.
   - ✅ A barra inferior permanece visível e sem seta "Voltar" nas 5 abas (inclusive **Progresso**).
2. Abra **Configurações** (engrenagem na Início) e alterne **Tamanho da interface**: **Compacto**,
   **Padrão** e **Ampliado**.
   - ✅ Cada troca recria a tela com densidade de fonte proporcional, sem cortar botões ou cartões.
3. Em **Ajustes do Android → Tela → Tamanho da fonte**, suba ao máximo e passe pelas telas em ~360 dp
   de largura útil (especialmente `ExerciseProgressFragment`, `SessionDetailFragment`,
   `BodyWeightFragment`, `AchievementsFragment`, `HomeFragment` e listas com `"Personalizado"`).

### 4.2 Biblioteca v3, mapas anatômicos e exercícios personalizados (`LIB-03`, `LIB-06`)
1. Busque e combine filtros (grupo + subgrupo + equipamento + papel) com os 81 exercícios do catálogo v3.
2. Confira as **figuras anatômicas frente/costas** em tema **claro** e **escuro**:
   - ✅ Peitoral e dorsais/quadríceps/glúteos aparecem simétricos e legíveis; subgrupos pequenos
     (manguito rotador, transverso, glúteo mínimo) se distinguem no carrossel de 40 dp.
3. Crie, edite e exclua um **exercício personalizado**:
   - ✅ Teclado real em campos multilinha ("Como executar"), troca `TOTAL` vs. `PER_IMPLEMENT`,
     diálogos de músculo/equipamento com TalkBack e templates/sessões passadas intactos após excluir.

### 4.3 Treino em andamento, `PIR`/`PIV`, foco pós-série e serviço `health` (`ACT-01..09`)
1. No editor de treino, abra um exercício → **Técnica do exercício** → selecione **Pirâmide crescente
   (`PIR`)** ou **Pirâmide invertida (`PIV`)**, salve, duplique e inicie o treino.
   - ✅ O selo `PIR`/`PIV` aparece no cabeçalho do exercício durante o treino e no resumo/detalhe.
2. Inicie um treino longo (8+ exercícios ou 10+ séries):
   - ✅ Permita `POST_NOTIFICATIONS` e confira notificação persistente (`isForeground=true`, `type=health`),
     Pausar/Abrir, cronômetro após ~2 min com tela apagada, alerta de som/vibração após descanso,
     `force-stop` e reboot mantendo rascunhos e séries confirmadas.
   - ✅ **Pré-preenchimento (§16 / ACT-03)** desligado: "Anterior:" segue visível sem preencher campos
     nem inventar faixa (ex.: `8–10`).
   - ✅ **Avançar para a próxima série ao concluir (§16)** ligado vs. desligado: com teclado real
     aberto, confirmar série ou etapa de drop-set rola suavemente para a próxima pendente quando
     ligado (e não rola quando validação unilateral por lado falha ou quando a opção está desligada).
3. Teste também com **Notificações negadas**: séries confirmadas continuam persistidas sem perda.

### 4.4 Histórico, Recordes (`personal_record`) e `1RM estimado` (§10, §4.4, §4.5)
1. Faça uma sessão nova com **≤ 10 repetições** e carga maior que a anterior (incluindo drop-set e
   unilateral `PER_SIDE`):
   - ✅ Resumo de finalização e `SessionDetailFragment` celebram a superação com selo **`"PR"`**;
     1ª ocorrência aparece como `"Linha de base"` (sem celebração); empate não gera novo PR.
   - ✅ `ExerciseProgressFragment` mostra **`1RM estimado`** rotulado `"estimado · Epley"`, histórico
     cronológico de PRs com `load_basis` (`kg`/`lb` e `/halter`) e, em exercícios só com > 10 reps,
     mostra a nota explícita de indisponibilidade.
2. Teste avaliação 1–5 e observação em texto na sessão (inclusive sair pelo botão Início com teclado aberto),
   exclusão lógica de sessão recalculando PRs daquele exercício e calendário + comparação série a série.

### 4.5 Peso corporal + Bioimpedância (Fase 11)
1. Em **Progresso → Peso corporal**, toque `+` / `Registrar peso` e alterne **Bioimpedância (opcional)**.
2. Com **TalkBack** ligado, confirme que o botão anuncia estado `"Recolhido"` / `"Expandido"`.
3. Digite peso + gordura corporal fora da faixa (`95%`) e salve → erro visível no campo; corrija,
   preencha parte das 6 métricas, salve, edite e limpe métricas opcionais; troque `kg ↔ lb` nas
   Configurações e confirme a conversão das massas musculares/magra/gorda.
4. Com ≥ 2 registros tendo uma métrica (e pelo menos 1 sem ela), alterne os chips acima do gráfico
   em **Peso corporal**: confirme a escala em décimos (`%`/nível) ou `kg`/`lb`, a leitura do toque
   no gráfico e o aviso explícito dos registros do período omitidos sem a métrica.

### 4.6 Rotinas, Metas, Lembretes (`WorkManager`) e Conquistas (Fases 6 e 7)
1. Crie uma rotina **semanal** (`ROU-01`) e um **ciclo de N dias** (`ROU-02`) com lembrete daqui a
   alguns minutos.
2. Na **Início (`ROU-03`)**, teste **Adiantar**, **Remarcar**, **Pular** e **Treino diferente**
   (Substituir vs. Extra) verificando a prévia antes/depois, Consistência vs. Aderência separadas e
   meta semanal (`ROU-05`).
3. Valide o disparo real da notificação do **WorkManager** em segundo plano/Doze e depois desligue
   a chave geral **Notificações de lembrete de rotina** em Configurações → confirme que nenhum
   lembrete dispara (inclusive se o Worker acordar atrasado para trabalho já enfileirado).
4. Em **Progresso → Conquistas**, confira as 36 medalhas nas 6 categorias, filtros por chip e que
   excluir uma sessão do histórico **não** revoga medalhas já desbloqueadas (Q5).

### 4.7 TalkBack geral
- Percorra **Histórico** (duração por extenso), **Treino ativo** (`Grupo A, exercício 1`, lados
  esquerdo/direito), **Progresso**, **Bioimpedância** (`Recolhido`/`Expandido`), **Rotinas**,
  **Conquistas** e a seção **Conta e sincronização** em **Configurações**.

### 4.8 Conta e Sincronização (Fase 9 — v9)
> **Subir backend local para §4.8 e §4.9 (1 comando):** copie `backend/.env.example` para `backend/.env`,
> defina `AUTH_JWT_SECRET` (>= 32 bytes) e rode `cd backend && docker compose up --build -d` (sobe PostgreSQL 17 + API na porta `8080`).

1. Com **dados locais já criados** offline, abra **Configurações → Conta**:
   - ✅ Crie conta (`Cadastrar`), ou entre (`Entrar` / `Google`), confirmando o diálogo explícito
     de **Mesclar dados locais** vs. **Manter perfil separado**.
   - ✅ Verifique o envio automático dos treinos/sessões encerradas e a atualização da contagem de
     pendências e `Última sincronização`.
2. Teste **Sair da conta (Logout)** nas duas modalidades: mantendo cópia local e limpando dados da conta
   (restaurando o perfil local separado quando existente).
3. Teste a persistência do token no `AndroidKeyStore` (fechar e reabrir o app mantém sessão ativa; sem
   rede, registrar séries e criar treinos segue 100% funcional), além de **conflito de edição
   concorrente** exibindo o diálogo de conflitos e disparo real do `SyncWorker` (`NetworkType.CONNECTED`
   e backoff exponencial após perda/retorno de conectividade) em HTTPS contra o servidor.

### 4.9 Compartilhamento (Fase 10 — v9 / Flyway V3)
1. Em **Treinos**, abra o menu (`⋮`) de um treino ativo e toque em **Compartilhar**:
   - ✅ Confirme que **"Incluir cargas planejadas"** e **"Incluir observações"** vêm desligadas por padrão.
   - ✅ Gere o link, copie código/link, teste **Enviar**, verifique contraste/legibilidade do **QR Code**
     com fonte ampliada e a leitura do QR por outro aparelho (câmera nativa / Google Lens).
   - ✅ Confira também o compartilhamento a partir de um cartão em **Rotinas**.
2. Em outro aparelho (ou conta anônima), abra o link via deep link (`flowgym://share/{codigo}`) e também colando manualmente a URL `/s/{codigo}` configurada em `SHARING_PUBLIC_BASE_URL` ou o código curto em **Treinos → Importar**:
   - ✅ Prévia mostra nome, exercícios, aviso explícito de cargas/observações omitidas e aviso caso
     exista exercício personalizado; confirmar importa **cópia independente** (editar o original não
     altera a cópia, e rotina importada entra **inativa**).
3. No autor, toque em **Revogar compartilhamento** e tente abrir o mesmo código novamente:
   - ✅ App mostra mensagem clara de link revogado (`410 Gone`), sem abrir cópia parcial.
4. Abra **Meus links compartilhados** (em **Configurações → Conta**, **Treinos → ⋮** e **Rotinas → ⋮**):
   - ✅ Links ativos, expirados e revogados aparecem com rótulo textual claro; ações ficam disponíveis só para ativos, e revogar exige confirmação explícita antes de chamar `DELETE`.
5. Com o backend rodando (`docker compose up --build -d`), teste também `GET /s/{codigo}` no navegador do celular e `/.well-known/assetlinks.json`.

### 4.10 Exportação e restauração offline de dados (JSON e CSV — ADR-0050 e ADR-0051)
1. Em **Configurações → Seus dados**, confirme que o aviso sobre arquivos sem criptografia está visível.
2. Toque em **Exportar backup completo (JSON)**, escolha um destino no seletor de arquivos do sistema e confirme o salvamento e o `Snackbar` de feedback (abra o `.json` e confira seções e ausência de tokens).
3. Toque em **Exportar histórico de séries (CSV)**, salve o arquivo e confira abertura limpa em editor/planilha (`weight_g` + unidade configurada).
4. Toque em **Exportar medidas corporais (CSV)**, salve o arquivo e confira células vazias em métricas não registradas e valores de bioimpedância na unidade configurada.
5. Toque em **Importar backup (JSON)**, selecione o `.json` salvo pelo `OpenDocument`, confira a data e contagens na janela de prévia, confirme **Restaurar** e verifique o `Snackbar` e os dados restaurados sem duplicação.

---

## 5. Checklist de fechamento em aparelho

- [ ] 0. Backup WAL (3 arquivos) + migração real até **v9** sem perda de dados
- [ ] 2. `./gradlew :app:connectedDebugAndroidTest` — **10/10 verdes**
- [ ] 3. APK **release (R8)** instalado e exercitado de ponta a ponta (incluindo `SyncWorker` e `SecureTokenStore`)
- [ ] 4.1 5 abas com barra visível (inclusive Progresso) + `UiScale` + fonte máxima a 360 dp
- [ ] 4.2 Catálogo v3, mapas anatômicos claro/escuro e exercícios personalizados (`LIB-06`)
- [ ] 4.3 `PIR`/`PIV`, foco pós-série com teclado real, drop-set, supersérie, alerta tela apagada, `force-stop` e reboot
- [ ] 4.4 Recordes (`PR` vs. `Linha de base`), `1RM estimado` (≤ 10 e > 10 reps) e recálculo na exclusão
- [ ] 4.5 Peso corporal + Bioimpedância (`Recolhido`/`Expandido`, `kg ↔ lb`, edição/limpeza e gráficos por métrica com aviso de omissão)
- [ ] 4.6 Rotinas + prévia antes/depois + WorkManager real (chave por rotina e chave geral §16) + Conquistas (36 medalhas, Q5)
- [ ] 4.7 TalkBack nas telas principais
- [ ] 4.8 Conta, mesclagem vs. perfil separado, logout seguro, `AndroidKeyStore`, `SyncWorker` (`NetworkType.CONNECTED`) e sync HTTPS entre dois aparelhos
- [ ] 4.9 Compartilhamento (QR Code, deep link `flowgym://share` / HTTPS, `/s/{codigo}` no navegador, `Meus links compartilhados`, importação como cópia independente, revogação `410` e TalkBack/360 dp)
- [ ] 4.10 Exportação e restauração offline (SAF `CreateDocument` JSON/CSV + `OpenDocument` com prévia e confirmação em Configurações)
- [ ] 4.11 Idioma inglês (`en-rUS` a 360 dp: conferência visual de truncamento e quebra de linha nas 5 abas + Configurações)
