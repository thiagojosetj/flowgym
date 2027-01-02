# Do zero até o app rodando no Galaxy S24+

**Para uso diário**, veja [APK assinado e cópia da chave](LOCAL_RELEASE.md).
A versão de release funciona sem depuração USB. A assinatura local no Windows
não exige enviar uma chave ao GitHub. A parte 8 descreve a opção separada de
assinatura pelo GitHub Actions.

**Para testar o desenvolvimento**, as partes 1 a 7 descrevem a instalação de
debug por cabo. Um APK de release sem assinatura não serve para instalar.
Debug e release usam bancos separados e podem conviver no mesmo aparelho.
Novas compilações de debug se chamam **FlowGym Teste**.

Se já existem dados, siga o [passo 0 e a transferência](DEVICE_TESTING.md)
antes de atualizar a instalação antiga. Preserve o app que contém o histórico.

---

## Parte 1 — O que você precisa ter em mãos

| | |
|---|---|
| Computador | Windows, macOS ou Linux, com ~12 GB livres (Studio + SDK + caches do Gradle) |
| Cabo | o USB-C que veio com o aparelho, ou outro **cabo de dados**. Cabo de carregador barato muitas vezes não tem os fios de dados e o computador nunca vê o celular |
| Repositório | clonado no computador |
| Conta | nenhuma. Não precisa de conta Google, nem de Samsung, nem de Play Store |

Não precisa instalar Java separado: o Android Studio vem com o próprio JDK.

---

## Parte 2 — Instalar o Android Studio (é ele que traz o SDK e o `adb`)

1. Baixe em **<https://developer.android.com/studio>** e instale:
   - **Windows:** rode o `.exe` e siga o assistente.
   - **macOS:** abra o `.dmg` e arraste para *Aplicativos*.
   - **Linux:** descompacte o `.tar.gz` e rode `bin/studio.sh`.
2. Abra o Studio. No primeiro assistente, aceite o padrão e **deixe baixar o SDK** (alguns GB).
3. Instale a plataforma que este projeto compila contra: menu **More Actions → SDK Manager**, aba
   **SDK Platforms**, marque **Android 37** (pode aparecer como *37.0*) e aplique. O projeto tem
   `compileSdk = 37` e `targetSdk = 37`; sem essa plataforma o build falha na primeira tentativa.
4. Abra o projeto: **File → Open** e escolha a pasta **`android-app`**, *não* a raiz do repositório.
   A raiz não é um projeto Gradle — o Studio abriria e não acharia nada.
5. Espere o *Gradle sync* terminar (barra de progresso embaixo).

> **Se o Studio reclamar da versão do Gradle ou do plugin** ("unsupported Android Gradle Plugin
> version"), ele está mais velho que o projeto, que usa AGP 9.4.1 e Gradle 9.7.1. Atualize em
> **Help → Check for Updates**. Isso só afeta o Studio: compilar pelo terminal com `./gradlew`
> funciona independente da versão dele.

**✅ confira:** o sync termina sem erro em vermelho, e na árvore de arquivos aparecem as pastas
`app` e `domain`.

---

## Parte 3 — Conseguir usar o `adb` no terminal

O `adb` é o programa que fala com o celular pelo cabo. O Studio já o instalou, mas o terminal ainda
não sabe onde ele está. Ele fica em:

| Sistema | Caminho |
|---|---|
| Windows | `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe` |
| macOS | `~/Library/Android/sdk/platform-tools/adb` |
| Linux | `~/Android/Sdk/platform-tools/adb` |

A maneira mais simples, sem configurar nada: abra o terminal **dentro dessa pasta** e use `./adb`
(ou `.\adb.exe` no Windows). Para poder chamar de qualquer lugar, acrescente a pasta ao `PATH`:

- **Windows:** procure "variáveis de ambiente" no menu Iniciar → *Variáveis de ambiente* → em
  **Path** (do usuário) → *Novo* → cole o caminho da pasta `platform-tools`. Feche e reabra o
  terminal.
- **macOS / Linux:** acrescente ao fim do `~/.zshrc` (macOS) ou `~/.bashrc` (Linux):
  ```bash
  export PATH="$PATH:$HOME/Library/Android/sdk/platform-tools"   # macOS
  export PATH="$PATH:$HOME/Android/Sdk/platform-tools"           # Linux
  ```
  Depois `source ~/.zshrc` (ou `~/.bashrc`), ou feche e reabra o terminal.

**✅ confira:** `adb version` responde algo como `Android Debug Bridge version 1.0.41`.

---

## Parte 4 — Preparar o celular

Os nomes dos menus mudam entre versões da One UI, e eu não tenho como conferir o seu aparelho
daqui. Se um nome não bater exatamente, use a **busca (lupa) dos Ajustes** com a palavra-chave que
eu der.

### 4.1 Liberar as Opções do desenvolvedor

**Ajustes → Sobre o telefone → Informações de software** → toque **7 vezes** em **Número da
versão**. Ele pede o seu PIN e avisa "Modo de desenvolvedor ativado". Um menu novo, **Opções do
desenvolvedor**, aparece no fim dos Ajustes (às vezes dentro de *Ajustes → Primeiros socorros* ou
*Ajustes → Opções do desenvolvedor*, dependendo da versão).

### 4.2 Ligar a Depuração USB

**Ajustes → Opções do desenvolvedor → Depuração USB** → ligar. Confirme o aviso.

### 4.3 Proteções do aparelho

Se o telefone bloquear comandos por cabo, mantenha a proteção e use o emulador
para os testes de desenvolvimento. A instalação do APK assinado não exige
liberar comandos USB. Não autorize computadores desconhecidos.

### 4.4 Conectar o cabo e autorizar

Ligue o cabo no computador. Na **primeira vez**, o celular mostra **"Permitir depuração USB?"** com
uma impressão digital RSA. Confirme a origem e autorize apenas um computador de confiança
pelo tempo necessário. Desligue a depuração quando terminar.

Se nada aparecer, abra a notificação de USB ("Carregando este dispositivo via USB") e troque para
**Transferência de arquivos (MTP)**.

**✅ confira:** `adb devices` lista o aparelho com a palavra `device` do lado:

```
List of devices attached
R5CT30XXXXX     device
```

- `unauthorized` → o diálogo do 4.4 não foi aceito. Desconecte, reconecte e olhe a tela do celular.
- lista vazia → cabo sem fios de dados, Bloqueador automático ligado, ou falta driver no Windows
  (instale o *Samsung USB Driver for Mobile Phones*, ou o *Google USB Driver* pelo SDK Manager →
  aba **SDK Tools**).

E confira em qual API você está, porque algumas regras do Android que este projeto nunca pôde testar
valem **da API 34 em diante**:

```bash
adb shell getprop ro.build.version.sdk      # 34 = Android 14, 35 = 15, 36 = 16
```

---

## Parte 5 — Pegar o código deste trabalho

Para instalar a versão integrada, use a branch `main`. Para conferir uma mudança em revisão,
use a branch indicada no PR e a instalação de teste da Parte 6.

```bash
cd caminho/para/flowgym
git fetch origin
git switch main
git pull --ff-only
grep -E "versionCode|versionName" android-app/app/build.gradle.kts
```

Compare a versão com a tela de Ajustes. O APK de teste e o de uso diário têm bancos
separados. Antes de atualizar uma instalação com dados, consulte o passo 0 de
[DEVICE_TESTING.md](DEVICE_TESTING.md).

---

## Parte 6 — Instalar o app no celular

Use um emulador ou aparelho de desenvolvimento sem dados a preservar. Se já houver
uma instalação com dados, faça primeiro a [cópia e a verificação](DEVICE_TESTING.md).
Confira o destino em `adb devices` e desconecte os outros aparelhos antes de prosseguir.

**Pelo Android Studio** (mais simples): no alto da janela, no seletor de dispositivo, escolha o
ambiente isolado e clique no ▶ (*Run*). Ele compila, instala e abre.

**Pelo terminal:**

```bash
cd android-app
./gradlew :app:installDebug          # Windows: gradlew.bat :app:installDebug
```

A primeira vez demora bastante (baixa Gradle e as dependências); depois fica rápido.

Se der **`SDK location not found`**, crie o arquivo `android-app/local.properties` com uma linha:

```properties
sdk.dir=/Users/seu-usuario/Library/Android/sdk
```

trocando pelo caminho da Parte 3 (no Windows use barras duplas:
`sdk.dir=C:\\Users\\seu-usuario\\AppData\\Local\\Android\\Sdk`). Esse arquivo **nunca é
versionado** — já está no `.gitignore`, e tem que continuar assim, porque guarda um caminho da sua
máquina.

**✅ confira:** o app abre no celular. Ele se instala como **`io.github.thiagojosetj.flowgym.debug`**
e aparece na gaveta de apps; se você já tinha uma versão release instalada, as duas **convivem**,
porque o id de debug termina em `.debug`.

---

## Parte 7 — Agora sim, testar

Use o [roteiro de testes](DEVICE_TESTING.md) com uma instalação descartável
e dados fictícios, inclusive na conferência manual da seção 3.
A suíte instrumentada da seção 2 remove a instalação de teste ao terminar.

Se já existe uma versão com histórico, preserve-a. A cópia e a conferência de
compatibilidade do passo 0 vêm **antes** de qualquer instalação sobre essa versão.
Em um aparelho novo, sem banco anterior, a migração não se aplica.

---

## Parte 8 — Publicação no GitHub Actions

[Guia de atualização e QR](ATUALIZACOES.md). O endereço público continua igual quando a versão muda.

Para manter a identidade da versão 0.9.1, use a chave original com o alias `flowgym`. Antes de habilitar entregas, revise o workflow e confirme que apenas código de confiança pode entrar na `main`.

1. No repositório oficial, crie o ambiente `flowgym-release` com uma única regra de implantação para a **branch** `main`. Não inclua tags ou curingas.
2. Restrinja os segredos do Actions a esse ambiente. Use `FLOWGYM_KEYSTORE_BASE64` para o PKCS12 codificado em Base64 e `FLOWGYM_KEYSTORE_PASSWORD` para a senha. Configure em um canal privado. Nunca coloque os valores em arquivos de projeto, argumentos de terminal, relatórios, issues ou capturas.
3. Ative a variável de repositório `FLOWGYM_CLOUD_SIGNING` com valor `true`. Confira o próximo push aprovado em Actions e a versão em Releases. Para suspender novas assinaturas, altere a variável para `false`.
4. Mantenha a [cópia portátil privada](LOCAL_RELEASE.md). O Actions não substitui a guarda da chave.

O SHA-256 do certificado esperado é `9f15544fca484d8a8666698e8a6e0f8bf82cfe24e822b987627eaf9416117048`. Essa impressão identifica a chave pública e permanece igual a cada entrega. O SHA-256 do arquivo APK muda a cada versão.

## Quando der errado

| O que você vê | Causa mais provável | O que fazer |
|---|---|---|
| `adb devices` vazio | cabo só de carga, ou Bloqueador automático | troque o cabo; refaça 4.3 |
| `adb devices` diz `unauthorized` | o diálogo RSA não foi aceito | reconecte e olhe a tela do celular |
| `INSTALL_FAILED_USER_RESTRICTED` | Bloqueador automático / instalação por USB bloqueada | refaça 4.3 |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | já existe um app com o mesmo id, assinado com outra chave | preserve a instalação e o banco. Confirme o pacote e use a chave original para atualizar |
| `SDK location not found` | falta `local.properties` | Parte 6 |
| `Unsupported Android Gradle Plugin version` | Studio mais velho que o projeto | atualize o Studio, ou compile pelo terminal |
| `Failed to install the following SDK components: platforms;android-37` | plataforma não instalada | Parte 2, item 3 |
| APK recusado pelo Android | arquivo errado, versão anterior ou assinatura incompatível | preserve a instalação e confira o [APK oficial](ATUALIZACOES.md) |
| CI verde sem nova versão | PR, branch diferente, commit ultrapassado ou publicação suspensa | confira os trabalhos de assinatura e publicação da última execução na main |
| Versão parece antiga | duas instalações com nomes parecidos | confira o número entre parênteses em Ajustes |
| Falha ao abrir | possível erro de inicialização, migração ou minificação | registre a versão do app, o Android e os passos com dados fictícios |

Ao abrir uma issue, remova informações pessoais de qualquer exemplo. Evite anexar logs completos, cópias de treino e arquivos de assinatura.
