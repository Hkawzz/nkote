# Roteiro: trocar o app de debug pelo NKote pessoal assinado

Até a v0.11, o NKote do dia a dia era o **app de debug** (`com.hkawzz.nkote.debug`, com o selo DEBUG). A partir da v0.12.0, a versão pessoal sai **assinada com a chave oficial** (`com.hkawzz.nkote`, sem o selo). São dois apps diferentes no celular: os dados **não passam sozinhos** de um para o outro. Eles passam pelo backup.

O APK `NKote-v0.12.0-pessoal.apk` fica só no computador do dono. Ele nunca vai para o GitHub.

Faça tudo num dia calmo, com o celular carregado. Leva uns 20 minutos.

## 1. Backup manual no app de debug, guardado fora do celular
- No app de debug: Mais → Backup → **Fazer backup agora**.
- Copie o arquivo `.nkote` para fora do celular (Drive, computador ou e-mail para você mesmo).
- Confira o tamanho e a data do arquivo copiado.

## 2. Desligue o acesso às notificações do app de debug
- Configurações do Android → Notificações → **Acesso às notificações** → o NKote de debug (o do ícone com o selo DEBUG) → desligar.
- Assim os dois apps não criam o mesmo pré-registro duas vezes.

## 3. Instale o `NKote-v0.12.0-pessoal.apk`
- Passe o arquivo para o celular e abra. Se o Android pedir, permita instalar desta fonte.
- O app de debug **continua instalado**. Não desinstale ainda.

## 4. Restaure o backup no app novo e confira 5 números
- No app novo: Mais → Backup → **Restaurar de um arquivo (.nkote ou .nkpay)** → escolha o `.nkote` do passo 1.
- Compare com o app de debug, lado a lado:
  1. **Saldo total**;
  2. **Saldo disponível**;
  3. **uma fatura** (o "Falta pagar" de um cartão);
  4. o **A pagar do mês**;
  5. **uma caixinha** (o guardado).
- Se algum número não bater, pare aqui e continue usando o app de debug.

## 5. Ligue o acesso às notificações no app novo
- Configurações do Android → Notificações → **Acesso às notificações** → NKote → ligar.
- Em Mais → Notificações dos bancos, confira se o Mercado Pago e o Bradesco estão ligados.

## 6. Religue a sincronização com o PC
- Restaurar um backup **desliga** a sincronização. No app novo: Mais → Backup → **Sincronizar com o PC** → ligar. Isso cria uma **base nova**.
- No PC (0.4.0), aparece a faixa da base nova. Clique em **"Recomeçar com a base nova"**. O banco antigo do PC é guardado, não apagado.
- Lance algo pequeno no PC e veja se chega ao celular, e o contrário. Depois apague os dois lançamentos de teste.

## 7. Use 2 ou 3 dias antes de desinstalar o debug
- Use só o app novo. **Não lance nada no app de debug** nesses dias.
- Se tudo estiver certo depois de 2 ou 3 dias, desinstale o app de debug. Guarde o backup do passo 1 por mais um tempo.

## Se algo der errado
O app de debug continua com tudo até o passo 7. É só voltar a usá-lo, religar o acesso às notificações dele e avisar o que aconteceu.
