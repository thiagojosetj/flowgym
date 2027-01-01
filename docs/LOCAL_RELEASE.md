# Versão de uso diário no Windows

O APK de uso diário é o **FlowGym** (pacote `io.github.thiagojosetj.flowgym`).
Compilações novas de desenvolvimento aparecem como **FlowGym Teste** e usam
o sufixo `.debug`. Uma versão de teste antiga pode ter o mesmo nome da versão
definitiva. Verifique a versão em Configurações antes de registrar treinos.

## Se você já tem treinos no celular

Preserve a instalação antiga. Debug e release têm bancos separados. Para levar
os treinos de uma para a outra, use [o roteiro de transferência](DEVICE_TESTING.md#transferência-entre-instalações-a-partir-da-versão-090).
Atualizar o debug antigo exige a chave de debug original. Faça a cópia anterior
à migração se ele ainda não possui o recurso **Configurações → Backup local**.
Nunca desinstale a única cópia dos seus dados para resolver uma incompatibilidade.

## Primeiro uso de um APK assinado

Confira o resumo SHA-256 do APK e a procedência antes de usá-lo. Transfira o
arquivo por um meio privado. Se o aparelho exigir uma autorização temporária,
restrinja-a ao aplicativo de arquivos usado e revogue-a depois. Não desative
a proteção geral do telefone. O APK assinado dispensa depuração USB. A versão
de uso diário funciona sem conta ou internet.

## Como preservar a chave

A chave de assinatura e a senha do arquivo de treinos têm finalidades diferentes.
A chave permite assinar atualizações compatíveis. A senha que você escolhe no
celular protege uma cópia dos treinos. Guarde as duas com cuidado.

O utilitário [Sign-LocalRelease.ps1](../tools/Sign-LocalRelease.ps1) requer
Windows, PowerShell 7.2 ou superior, Git, Python 3.11+ com o inicializador py e JDK 21 no PATH. Ele usa uma pasta privada
em `%LOCALAPPDATA%\FlowGym\Signing`. O arquivo `release.p12` é protegido por
uma senha aleatória. O arquivo `release.dpapi` protege essa senha com o
[DPAPI do usuário atual](https://learn.microsoft.com/en-us/powershell/module/microsoft.powershell.security/convertfrom-securestring).
Copiar esses dois arquivos para outro computador pode não permitir recuperar
a chave. **Faça uma cópia portátil antes de trocar o Windows ou o perfil.**

No PowerShell 7, na raiz do projeto, selecione uma pasta privada preexistente
em uma unidade local, de preferência um dispositivo removível desconectado
após a cópia. Substitua o caminho abaixo pelo local escolhido.

```powershell
.\tools\Sign-LocalRelease.ps1 -BackupTo 'E:\Cofre\flowgym.p12'
```

Digite uma senha nova de pelo menos 16 caracteres quando solicitada. Use o
gerenciador de senhas de sua confiança. Compare a impressão digital SHA-256
exibida com a do certificado do APK. Mantenha a cópia e a senha fora do
repositório e de pastas sincronizadas. Não compartilhe esses arquivos ou
senhas por chat, ticket, e-mail ou log.

Para recuperar uma cópia portátil em outro PC, abra **Generate Signed Bundle
or APK → APK** no Android Studio, selecione o arquivo protegido, alias
`flowgym` e a senha de exportação para a chave e o repositório. Escolha
`release` e confira o certificado antes de atualizar. Preserve essa chave para
as versões seguintes. Veja o [guia de assinatura do Android](https://developer.android.com/studio/publish/app-signing).

## Compilar e assinar uma atualização

Use somente um checkout revisado e de confiança. O script não baixa SDKs,
não instala o app e não grava segredos no GitHub. Antes de assinar, confira
a revisão, o CI e o número da versão. O SDK do Android deve estar em
`ANDROID_HOME`, com Build Tools 37.0.0. Use uma sessão sem a variável
`FLOWGYM_KEYSTORE_FILE`. Se o Gradle já estiver assinando o APK, este
procedimento separado não se aplica. O script confere a variante e a versão
contra os metadados do Gradle antes de publicar o arquivo.

Use o Python 3.11 ou posterior e um clone completo do repositório. Na raiz, execute

```powershell
$env:FLOWGYM_RELEASE_CODE = py -3 -B tools/release.py
if ($LASTEXITCODE -ne 0) { throw 'Histórico incompleto' }
Set-Location android-app
.\gradlew.bat :domain:test :app:testDebugUnitTest :app:lintDebug assembleRelease :app:assembleDebugAndroidTest
if ($LASTEXITCODE -ne 0) { throw 'Falha no build' }
java ..\tools\CheckReleasePrivacy.java
if ($LASTEXITCODE -ne 0) { throw 'Falha na verificação do APK' }
Set-Location ..
.\tools\Sign-LocalRelease.ps1 -OutputApk 'E:\Entregas\FlowGym.apk'
```

Escolha um nome novo em uma pasta existente para o APK. A ferramenta só
publica o arquivo depois de verificar a assinatura com o `apksigner`.
Para conferir o arquivo depois de transferi-lo, compare o resultado de
`Get-FileHash -Algorithm SHA256` com o da entrega original.

## Primeira chave para um novo projeto

Somente se nunca houve versão assinada e ainda não existe uma chave,
execute `.\tools\Sign-LocalRelease.ps1 -CreateKey` uma vez e guarde a cópia
portátil. Se já houver uma chave, use a original. O script recusa sobrescrever
o diretório de assinatura. A opção de assinatura no GitHub Actions é separada
e não é necessária para este procedimento.
