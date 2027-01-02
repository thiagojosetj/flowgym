# Atualizar o FlowGym no Android

[**Baixar FlowGym.apk**](https://github.com/thiagojosetj/flowgym/releases/latest/download/FlowGym.apk) · [Versões e somas SHA-256](https://github.com/thiagojosetj/flowgym/releases)

[![Código QR do APK oficial](download-flowgym.png)](https://github.com/thiagojosetj/flowgym/releases/latest/download/FlowGym.apk)

O endereço aponta para o último APK publicado com sucesso. Você pode salvar o link nos favoritos.
O Android precisa ser 9 ou posterior. A primeira instalação e a atualização pelo navegador dispensam cabo, Android Studio e conta no GitHub.

1. Se já usa o app, termine o treino e faça uma cópia em **Configurações → Backup local**. Guarde o arquivo e a senha em locais privados.
2. Abra o link no celular ou leia o QR. Confira se o endereço é o de `thiagojosetj/flowgym` no GitHub. Quem preferir pode comparar o SHA-256 com o arquivo `SHA256SUMS.txt` da mesma versão.
3. Abra **FlowGym.apk**. Se o Android exigir, autorize apenas o aplicativo que abriu o arquivo. Revogue essa autorização depois. Mantenha as proteções gerais do aparelho.
4. Escolha **Atualizar** se já usa a versão de uso diário, ou **Instalar** no primeiro uso. Abra **Configurações** e confira o número entre parênteses.

**Se o Android recusar a atualização, mantenha o app instalado.** Confira o número da versão e a origem da instalação. O pacote oficial é `io.github.thiagojosetj.flowgym`. A versão **FlowGym Teste** usa outro banco. Siga a [transferência com backup](DEVICE_TESTING.md#transferência-entre-instalações-a-partir-da-versão-090) antes de remover qualquer instalação.

## Atualizar pelo próprio app

A partir da versão 0.10.8 (19), entre em **Configurações → Atualizações do FlowGym**. Abrir a tela só consulta o estado local. Em versões anteriores, instale a versão atual uma vez pelo link acima.

- **Para verificar agora**, toque em **Verificar atualizações**. Com uma versão nova, confira o número e o tamanho antes de tocar em **Baixar e atualizar**. Se o Android pedir a permissão de instalação, autorize o FlowGym, retorne à tela e repita a escolha. Confirme a instalação no Android.
- **Para atualizar em segundo plano**, use a versão oficial no Android 12 ou posterior. Ative **Atualizar automaticamente** e confirme a escolha. A opção vem desligada. Dar permissão no Android e ligar o agendamento são duas escolhas independentes.
- **Para desligar**, desmarque a opção. Você também pode usar **Gerenciar permissão de instalação** para retirar o acesso especial. Se o Android já estiver instalando a versão, aguarde a conclusão.
- **Se o Android pedir confirmação**, o trabalho em segundo plano para. Abra a tela e prossiga manualmente. Se a instalação falhar, preserve o app antigo e tente pelo navegador.

O agendamento solicita ao Android uma verificação a cada seis horas, em rede sem tarifa e com bateria suficiente. O sistema decide o horário. Cada acesso automático fica preso à rede selecionada, inclusive durante o redirecionamento. A instalação é adiada com um treino ativo ou pausado. O aplicativo impede iniciar uma nova sessão durante a entrega ao instalador do Android. Se você perder a conexão ou fechar a tela durante o download manual, tente novamente. O **FlowGym Teste** não instala atualizações do app oficial.

## Privacidade e verificação

As funções de treino e o backup com senha continuam disponíveis offline. A atualização faz apenas consultas e downloads HTTPS no GitHub e em seu servidor de downloads. O serviço vê o endereço IP e o pedido HTTP. O cliente não transmite treinos, dados de saúde, senha, conta ou identificador do aparelho. Não há analytics. O download fica no cache privado até a cópia para o instalador do Android.

O FlowGym confere o arquivo, a versão e o certificado antes da instalação. Se uma versão precisar de novas permissões, a atualização pelo app será recusada. Confira a mudança na página oficial antes de decidir. Mudou de telefone? A opção de atualização automática precisa ser ativada novamente.

## Como identificar uma entrega

Cada avanço da `main` recebe um código maior. A contagem começa no código 10 da versão 0.9.1 e segue apenas o primeiro pai de cada commit. A partir do código 11, o nome é `0.10.N`, com N igual ao código menos 11. Uma falha no CI, uma entrega ultrapassada ou a suspensão da assinatura podem deixar intervalos entre versões. Reexecutar o mesmo commit mantém o código.

O [CI](https://github.com/thiagojosetj/flowgym/actions/workflows/ci.yml) testa o app e o início da versão minificada em emulador. Um executor separado verifica o resumo do APK e assina somente a ponta da `main`. Outro verifica pacote, versão, certificado e permissões, publica a versão e baixa o APK pelo link público para conferir os bytes. Um PR não publica APK. O artefato intermediário sem assinatura é exclusivo da compilação.

Depois da publicação, um executor separado e sem acesso à chave verifica o APK antigo e o novo. Em um emulador AOSP descartável, o teste abre a versão 0.10.8, escolhe tema escuro e libras e cria uma ficha de teste. Registra 10 repetições com 40 lb, conclui o treino e confere a sessão após reabrir o app. Cancela o primeiro pedido de permissão de instalação e confere se a versão antiga permanece instalada. O executor concede a permissão ao FlowGym virtual e toca em **Baixar e atualizar**. O teste exige a confirmação no instalador do Android, confere os bytes instalados e abre a nova versão para verificar as duas preferências.

Na sessão de teste, o cronômetro muda a cada segundo. O emulador usa um observador de teste separado para identificar campos e botões sem esperar que o relógio pare. Esse observador fica fora do APK de uso diário e não pede permissões. Veja a [ADR-0058](DECISIONS.md#adr-0058--observar-o-treino-em-andamento-no-teste-de-atualização-02012027).

A seguir, o teste confere **Atualizar automaticamente** e a tarefa do FlowGym no agendador do Android. A opção deve começar desligada e a tarefa deve estar ausente. Enquanto aguarda uma escolha no diálogo, o teste verifica a ausência da tarefa. Após **Cancelar**, confere de novo a opção e o agendamento. Só depois de **Ativar** a tarefa pode aparecer. Ao desligar a opção, ela deve ser removida. Uma falha de comunicação com o emulador interrompe o teste. Por fim, o executor abre o app atualizado em um processo novo e exige a mesma ficha, o mesmo exercício e os valores realizados no histórico. Os registros são fictícios e exclusivos do emulador descartável. A execução após seis horas, a instalação em segundo plano e as restrições de bateria do aparelho físico continuam pendentes.

Se um PR que testa a atualização falhar com `Unexpected public release`, compare o código anunciado antes da inicialização do emulador com a versão publicada e os horários no [GitHub Actions](https://github.com/thiagojosetj/flowgym/actions/workflows/ci.yml). Se a versão pública mudou durante o ensaio, aguarde a publicação terminar e repita apenas o teste de atualização do PR. Se a versão não mudou ou a falha persistir, investigue a divergência antes de integrar. Mantenha a exigência de instalar exatamente o APK verificado.

Para administração, veja a [configuração da entrega](DEVICE_SETUP.md#parte-8--publicação-no-github-actions) e a [cópia portátil da chave](LOCAL_RELEASE.md). O usuário do aplicativo não precisa de chaves de assinatura.
