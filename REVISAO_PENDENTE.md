# REVISÃO PENDENTE — achados a corrigir

> **Para o chat que assumir este repositório: este arquivo é uma lista de tarefas, não
> documentação.** Ele foi escrito por uma revisão do Claude em **05/12/2026** sobre o commit
> `fe4c12e`, e existe só para você corrigir o que está aqui.
>
> **Quando terminar, APAGUE ESTE ARQUIVO** (`git rm REVISAO_PENDENTE.md`) **no mesmo commit da
> última correção.** Ele não deve sobreviver ao trabalho que descreve — um arquivo de pendências
> velho vira exatamente a informação falsa que o `AGENTS.md` §14 existe para evitar.
>
> O que for **refutado** não é apagado em silêncio: mova para `docs/ESTADO.md` como registro de
> achado derrubado, com o motivo, antes de apagar este arquivo (`AGENTS.md` §11, ADR-0028).

---

## O portão, rodado por mim

Não aceitei número de relatório; rodei o portão neste commit:

```
cd android-app && ./gradlew :domain:test :app:testDebugUnitTest :app:lintDebug assembleRelease
```

| | |
|---|---|
| **Testes** | **769** — 465 `:app` + 304 `:domain` |
| **Falhas / erros / ignorados** | **0 / 0 / 0** |
| **Lint** | 3 achados, **todos** `AndroidGradlePluginVersion` (o único consultivo pela régua do `AGENTS.md` §3) |
| **`assembleRelease`** | OK |
| **Classes de teste** | 61 no fonte, **61 executadas** (nenhuma silenciosamente fora) |

**Os números do `docs/ESTADO.md` reproduzem exatamente.** Isso é mérito: o bastão está honesto, e é
a primeira coisa que eu tentei derrubar.

**O portão do backend eu NÃO consegui rodar** — `./mvnw verify` usa Testcontainers, que exige Docker,
e não há Docker neste ambiente. Os **48 testes** alegados em `ESTADO.md` seguem **não verificados por
mim**. O job `backend` do `.github/workflows/ci.yml` roda `./mvnw --batch-mode verify`, então o CI
cobre; a alegação é plausível, só não é prova minha.

---

## Achados

Severidade: **[A]** bug que este ciclo introduziu · **[B]** bug que já existia · **[C]** melhoria.

### 1. [A] O rate limiter não tem configuração segura — os dois valores estão errados

**Onde:** `backend/src/main/java/io/github/thiagojosetj/gym/shared/ratelimit/PublicEndpointRateLimitFilter.java:87-96`
e `backend/src/main/resources/application.yml:60`.

```java
if (properties.trustForwardedFor()) {
    String forwarded = request.getHeader("X-Forwarded-For");
    ...
    String first = forwarded.split(",")[0].trim();
}
return request.getRemoteAddr();
```

A chave do balde é uma escolha binária, e **nenhum dos dois lados é seguro**:

- **`false` (o padrão de hoje):** a chave é `getRemoteAddr()`. Atrás de qualquer proxy reverso —
  nginx, Caddy, o `api` do `compose.yaml` publicado por um balanceador, qualquer PaaS — esse
  endereço é o **do proxy**, igual para todo mundo. Resultado: **um único balde para a internet
  inteira.** 60 requisições por minuto em `/s/` no total, e 20 por minuto de autenticação no total.
  Um usuário sozinho tranca todos os outros. Não é furo de segurança, é indisponibilidade — e
  autoinfligida.
- **`true`:** confia no **primeiro** elemento de `X-Forwarded-For`, que é cabeçalho enviado pelo
  cliente. `curl -H 'X-Forwarded-For: 1.2.3.4'` com um valor novo a cada chamada dá **requisições
  ilimitadas**. O limitador deixa de existir.

**Como reproduzir o segundo caso:** suba o backend, `RATE_LIMIT_TRUST_FORWARDED_FOR=true`, e chame
`/s/{code}` 200 vezes variando o cabeçalho. Nenhuma recebe 429.

**Correção proposta:** não é escolher um dos dois. É política de proxy confiável:

1. Honre `X-Forwarded-For` **apenas** quando o endereço do par (`getRemoteAddr()`) estiver numa lista
   de proxies confiáveis, configurável e vazia por padrão; ou
2. configure `ForwardedHeaderFilter` do Spring e conte **N saltos da direita para a esquerda**, com
   N = número de proxies confiáveis à frente (também configurável).

Em qualquer caso, **documente qual é o modo de produção** e escreva um teste para cada ramo: par
confiável + cabeçalho honrado, par não confiável + cabeçalho ignorado, e cabeçalho forjado não
elevando o limite. Tente matar esses testes por mutação.

### 2. [A] O `AGENTS.md` — o contrato — descreve o repositório errado

**Onde:** `AGENTS.md:26`.

```
├── api/, backend/      só README. Planejados, não começados.
```

Isso é **falso** desde `ddf0e3d`. O `backend/` é uma aplicação Spring Boot completa: Maven, Flyway
até V3, autenticação JWT, endpoints de sync e de compartilhamento, `Dockerfile` multi-stage,
`compose.yaml`, rate limiting e 48 testes.

É o achado mais barato de corrigir e um dos mais graves, porque o `AGENTS.md` é o **primeiro**
arquivo que todo agente lê, e a `Ordem de leitura recomendada` vem logo abaixo dessa árvore. Um
agente novo começa acreditando que não existe backend.

**Correção:** atualize a árvore de diretórios do `AGENTS.md` para o que o repositório é hoje
(`backend/` Spring Boot + Maven, `api/` o contrato OpenAPI, se for o caso). Documento no mesmo
commit que o código é regra do projeto — esta é a dívida de quando `backend/` nasceu.

### 3. [A] O portão de um comando não cobre mais o repositório

**Onde:** `CLAUDE.md:15` e `AGENTS.md:94` dão **um** comando, e ele é só do Android.

O repositório agora tem **duas construções**: Gradle em `android-app/` e **Maven** em `backend/`. A
regra do projeto é "verde antes de **cada** commit". Como está documentada, ela é **impossível de
cumprir** para um commit que toca no backend: o agente roda o comando documentado, vê verde, e
commita com o backend quebrado. O CI pega depois — mas a regra existe justamente para não depender
disso.

O `docs/ESTADO.md` já cita `cd backend && ./mvnw clean verify`. O `CLAUDE.md` e o `AGENTS.md` não.

**Correção:** o portão passa a ser os **dois** comandos, nos dois arquivos, com a ressalva de que o
do backend precisa de Docker (Testcontainers) e de que, sem Docker, o commit do backend fica
dependendo do CI — e isso tem de estar escrito, não suposto.

### 4. [B] Nenhum teste prova que dado escrito na v5..v8 sobrevive às migrações seguintes

**Onde:** `android-app/app/src/test/java/io/github/thiagojosetj/gym/data/local/MigrationTest.java`
(1 `@Test`) contra
`android-app/app/src/androidTest/java/io/github/thiagojosetj/gym/data/local/MigrationOnDeviceTest.java`
(7 `@Test`).

O teste que **o portão roda** encadeia as 8 migrações de v1 até v9 e valida o esquema final pelo
Room. Isso é bom e eu confirmei. Mas ele **sempre parte da v1**, onde `body_measurement`,
`personal_record`, `routine`, `goal`, as tabelas de conquista e as de sync **ainda não existem** —
então não há uma linha nessas tabelas para sobreviver a nada.

Os testes por degrau (v4→5, v5→6, v6→7, v7→8, v8→9) existem, e são bons — mas vivem em
`androidTest`, que **não roda no portão nem no CI**. Só roda quando o dono liga um aparelho. E o
último uso de aparelho foi em **29/11**, na **v4**: as migrações v5 a v9 **nunca foram executadas
contra um banco real**.

O padrão comum em SQLite para adicionar restrição é recriar a tabela e copiar as linhas. Esquecer a
cópia passa neste teste e **apaga o histórico do usuário** — contra a regra de produto "nada é
descartado em silêncio" e "histórico é imutável".

**Correção proposta:** para cada degrau, um teste de JVM que (a) cria o banco na versão N pelo
esquema exportado, (b) **insere linhas** nas tabelas que a versão N tem, (c) migra para N+1, (d)
afirma que as linhas continuam lá com os mesmos valores. `MigrationTestHelper` com
`runMigrationsAndValidate` funciona em JVM/Robolectric — não há razão técnica para esses casos
viverem só no aparelho. Depois, mutação: apague a cópia de linhas de uma migração e veja o teste
morrer. Se não morrer, o teste é decoração.

### 5. [C] App Links pela metade — confirme que é pendência, não esquecimento

**Onde:** `android-app/app/src/main/AndroidManifest.xml:57-63`, `application.yml:53,57`.

O backend já serve `/.well-known/assetlinks.json` (`WellKnownController`), mas o manifest tem
`autoVerify="false"` e `APP_LINKS_ANDROID_SHA256_FINGERPRINTS` nasce vazio. **A favor de quem
escreveu:** há comentário no manifest explicando ("until assetlinks.json is hosted on flowgym.app"),
então é deliberado, não descuido.

Com `autoVerify="false"` o link `https://flowgym.app/s/...` abre o **desambiguador** do Android em
vez do app, e qualquer outro app pode se registrar para o mesmo padrão.

**Correção:** garanta que isto está na lista de pendências do `docs/ROADMAP.md` como item explícito
(domínio + fingerprint + virar `autoVerify="true"`), não só como comentário de código. E **confirme
com o dono se o domínio `flowgym.app` é dele** — veja o item 6.

### 6. [C] O padrão de `SHARING_PUBLIC_BASE_URL` aponta para um domínio que pode não ser do dono

**Onde:** `backend/src/main/resources/application.yml:53` →
`${SHARING_PUBLIC_BASE_URL:https://flowgym.app}`.

Se `flowgym.app` não for um domínio do dono, **todo link gerado sem a variável definida aponta para
um site de terceiro** — e o link carrega o código do compartilhamento. É uma pergunta de uma linha,
com consequência de privacidade.

**Correção:** pergunte ao dono. Se o domínio não é dele, o padrão não pode ser um domínio real que
existe: ou não tem padrão (variável obrigatória, como `AUTH_JWT_SECRET` já é), ou aponta para algo
reservado. Registre a resposta em ADR.

### 7. [C] O `compose.yaml` publica o Postgres na máquina com senha padrão

**Onde:** `backend/compose.yaml:7,9`.

```yaml
POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:-flowgym}
ports:
  - "5432:5432"
```

Para desenvolvimento local isso é convenção e está bem. O risco é que este mesmo arquivo é o
artefato de implantação: rodado num VPS, o banco fica exposto na porta 5432 com a senha `flowgym`.
E o serviço `api` **não precisa** da porta publicada — ele alcança o Postgres pela rede do compose
(`DB_URL` já usa o host `postgres`).

**Correção:** remova a publicação de `5432` do arquivo principal (quem quiser `psql` de fora usa um
override local), ou exija `POSTGRES_PASSWORD` com `:?` como já se faz com `AUTH_JWT_SECRET`.

---

## Achados que eu levantei e que foram REFUTADOS

Registro obrigatório (ADR-0028): achado derrubado não desaparece. **Não "corrija" nada disto.**

1. **"As regras de backup vazam o cofre de credenciais."** `data_extraction_rules.xml` inclui
   `sharedpref` inteiro, e o ADR-0024 é anterior à Fase 9 — eu esperava achar os tokens no backup, e
   com eles o bug clássico de `EncryptedSharedPreferences` restaurado sem a chave do Keystore.
   **Refutado:** `SecureTokenStore.java:114` guarda o arquivo em `getNoBackupFilesDir()`, com chave
   AES-256-GCM presa ao `AndroidKeyStore`. É a implementação correta, e melhor do que a maioria dos
   apps em produção faz.
2. **"Classes de teste não estão rodando."** 61 classes com `@Test` no fonte, 61 com XML de
   resultado, diferença vazia. **Refutado.**
3. **"Os números de portão do `ESTADO.md` não reproduzem (378 vs 465 no `:app`)."** **Refutado, e o
   erro era meu:** eu li o diretório de resultados enquanto o portão ainda estava escrevendo. Na
   contagem final: 465 `:app` + 304 `:domain` = **769**, exatamente o que o `ESTADO.md` afirma.
4. **"A página pública não tem CSP."** **Refutado:** `PublicSharePageController` envia
   `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer` e
   `Cache-Control: no-store`. Meu grep anterior tinha truncado a saída.

---

## O que está certo e NÃO deve ser mexido

Para o próximo chat não "melhorar" o que já está bom:

- **A regra de ouro sobreviveu à Fase 9.** Gravar série não depende de rede:
  `ActiveSessionRepository.java:373-374` só chama `syncScheduler.enqueueIfSignedIn()` — enfileiramento
  no WorkManager, assíncrono, com guarda de nulo — e marca `SyncStatus.PENDING` localmente. O
  `ActiveSessionViewModel` não tem **nenhuma** referência a rede. Era o que eu mais queria achar
  quebrado e está intacto.
- **`DomainApiCompatibilityTest` tem autoteste.** Ele varre o `:domain` por APIs 30+/34+ e **prova
  que o detector detecta**, com 6 violações numa amostra, e falha se não encontrar arquivo nenhum —
  a armadilha de aprovação vazia. Transformar uma conferência manual recorrente em teste é o
  movimento certo.
- **Nenhum segredo versionado.** Nada de `.jks`, `.env`, `local.properties`. Todo o
  `application.yml` vem de variável de ambiente, `AUTH_JWT_SECRET` é obrigatório (`:?`),
  `ddl-auto: validate`, Swagger desligado por padrão, `health` sem detalhes.
- **Nenhum `fallbackToDestructiveMigration`** em todo o repositório.
- **Escape de HTML correto** na página pública (`HtmlUtils.htmlEscape` em título, código, deep link,
  resumo e linha de privacidade), e o payload compartilhado não carrega identidade do dono.
- **`ConcurrentHashMap.compute`/`computeIfPresent`** no rate limiter: toda mutação do `Deque`
  acontece sob o lock do bin. A concorrência está correta; o problema do item 1 é a **chave**, não o
  balde.

---

## O que eu não consegui verificar

- **O portão do backend** (48 testes): exige Docker para Testcontainers, indisponível aqui.
- **Qualquer coisa de aparelho.** As migrações **v5 a v9 nunca rodaram em aparelho** — o último uso
  foi em 29/11 na v4. Isso é do dono, e o item 4 acima existe justamente para a rede de segurança
  não depender disso.
- **Mutação nos testes novos.** Os 15/15 e 6/6 relatados pelo Coordenador eu não re-executei neste
  ciclo; são alegação, não prova minha.

---

## Ordem sugerida

1. **Item 2** (`AGENTS.md`) — minutos, e desbloqueia a confiança de todo agente seguinte.
2. **Item 1** (rate limiter) — o único com consequência em produção nos dois sentidos.
3. **Item 3** (portão nos dois comandos) — barato, e evita commit verde com backend quebrado.
4. **Item 4** (testes de migração por degrau na JVM) — o maior trabalho, e o que protege o
   histórico do usuário.
5. **Itens 5, 6, 7** — dois deles são pergunta ao dono, não código.

Ao terminar: mova os refutados para `docs/ESTADO.md`, atualize `ESTADO.md` com o portão novo, e
**apague este arquivo no mesmo commit.**
