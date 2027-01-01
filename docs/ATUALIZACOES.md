# Atualizar o FlowGym no Android

[**Baixar FlowGym.apk**](https://github.com/thiagojosetj/flowgym/releases/latest/download/FlowGym.apk) · [Versões e somas SHA-256](https://github.com/thiagojosetj/flowgym/releases)

[![Código QR do APK oficial](download-flowgym.png)](https://github.com/thiagojosetj/flowgym/releases/latest/download/FlowGym.apk)

O endereço aponta para o último APK publicado com sucesso. Você pode salvar o link nos favoritos.
O Android precisa ser 9 ou posterior. A primeira instalação e a atualização pelo navegador dispensam cabo, Android Studio e conta no GitHub.

1. Se já usa o app, termine o treino e faça uma cópia em **Ajustes → Backup local**. Guarde o arquivo e a senha em locais privados.
2. Abra o link no celular ou leia o QR. Confira se o endereço é o de `thiagojosetj/flowgym` no GitHub. Quem preferir pode comparar o SHA-256 com o arquivo `SHA256SUMS.txt` da mesma versão.
3. Abra **FlowGym.apk**. Se o Android exigir, autorize apenas o aplicativo que abriu o arquivo. Revogue essa autorização depois. Mantenha as proteções gerais do aparelho.
4. Escolha **Atualizar** se já usa a versão de uso diário, ou **Instalar** no primeiro uso. Abra **Ajustes** e confira o número entre parênteses.

**Se o Android recusar a atualização, mantenha o app instalado.** Confira o número da versão e a origem da instalação. O pacote oficial é `io.github.thiagojosetj.flowgym`. A versão **FlowGym Teste** usa outro banco. Siga a [transferência com backup](DEVICE_TESTING.md#transferência-entre-instalações-a-partir-da-versão-090) antes de remover qualquer instalação.

## Como identificar uma entrega

Cada avanço da `main` recebe um código maior. A contagem começa no código 10 da versão 0.9.1 e segue apenas o primeiro pai de cada commit. A partir do código 11, o nome é `0.10.N`, com N igual ao código menos 11. Uma falha no CI, uma entrega ultrapassada ou a suspensão da assinatura podem deixar intervalos entre versões. Reexecutar o mesmo commit mantém o código.

O [CI](https://github.com/thiagojosetj/flowgym/actions/workflows/ci.yml) testa o app e o início da versão minificada em emulador. Um executor separado verifica o resumo do APK e assina somente a ponta da `main`. Outro verifica pacote, versão, certificado e permissões, publica a versão e baixa o APK pelo link público para conferir os bytes. Um PR não publica APK. O artefato intermediário sem assinatura é exclusivo da compilação.

Para administração, veja a [configuração da entrega](DEVICE_SETUP.md#parte-8--publicação-no-github-actions) e a [cópia portátil da chave](LOCAL_RELEASE.md). O usuário do aplicativo não precisa de chaves de assinatura.
