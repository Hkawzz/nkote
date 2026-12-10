# Roteiro: NKote no computador, fase 2 (celular v0.11.0 + PC 0.2.0)

Para o dono, com os dados reais. Cada passo diz o que fazer e o que deve acontecer. Se algo sair diferente, **pare** e anote o passo, o que apareceu e a hora.

## 1. Backup manual (antes de tudo)
1. No celular, em **Mais → Backup → Fazer backup agora**, salve o arquivo numa pasta do Google Drive **e** baixe uma cópia para o computador.
2. Confira que o arquivo `.nkote` está nos dois lugares.

## 2. Atualizar o celular e o PC
1. **Celular:** instale o APK pessoal da v0.11.0 por cima do app de hoje.
   - Se o Android disser que a assinatura não confere, **não desinstale**. Pare e avise.
   - Se o Play Protect bloquear, toque em "Mais detalhes → Instalar assim mesmo". Se não houver essa opção, pare e avise.
2. Abra o NKote. Os números têm de ser **os mesmos de antes**: Saldo disponível, saldo de cada conta, faturas e A pagar. Nesta versão o banco passa para a versão 11, mas nenhum valor muda.
3. **PC:** abra o NKote do computador (0.2.0). Ele ainda mostra a cópia de leitura, como antes.

## 3. Ligar a sincronização
1. No celular, vá em **Mais → Backup → Sincronizar com o PC**.
2. Escolha a **mesma pasta** em que está a NKote-PC: a pasta de cima dela, não a NKote-PC. Pode usar "Usar a pasta do backup automático" se for essa.
3. Toque em **Fazer backup e ligar**. O app pede onde salvar o backup: salve no Drive. Depois aparece "Backup salvo e sincronização ligada".
4. Espere o Google Drive do computador baixar a pasta **NKote-Sync**, ao lado da NKote-PC. Leva alguns minutos.
5. No PC, aparece a faixa roxa **"O celular ligou a sincronização"**. Clique em **Começar a sincronizar**.
   - O selo do topo passa a **"Sincronizado · HH:MM"**.
   - Aparece o botão **+**.
   - Os números do PC são os mesmos do celular.

## 4. Do PC para o celular, e do celular para o PC
1. **No PC:** clique em **+** (ou Ctrl+N) e lance uma **despesa de teste** de R$ 1,00 com a descrição "TESTE PC". **Enter** salva.
2. Espere 1 a 2 minutos. O PC sincroniza sozinho a cada minuto, ou você pode clicar no botão de atualizar.
3. **No celular:** feche e abra o app, ou use **Sincronizar agora**. A "TESTE PC" tem de aparecer em Movimentações. O Drive do celular pode levar alguns minutos.
4. **No celular:** lance uma despesa de R$ 1,00 com a descrição "TESTE CELULAR" e saia do app.
5. **No PC:** em até alguns minutos, a "TESTE CELULAR" aparece.
6. Confira o saldo da conta usada: é o mesmo nos dois aparelhos.

## 5. Sem internet nos dois, depois reconectar
1. Desligue a internet do celular e pause o Google Drive do computador (ícone do Drive → Pausar sincronização).
2. Lance R$ 1,00 "OFFLINE PC" no PC e R$ 1,00 "OFFLINE CELULAR" no celular.
3. Religue a internet do celular e retome o Drive do computador.
4. Em alguns minutos, os **dois** lançamentos aparecem nos **dois** aparelhos, com os saldos iguais.
5. Se aparecer um aviso de saldo negativo, anote. Ele só avisa e não apaga nada.

## 6. Apagar os lançamentos de teste
1. No PC, em Movimentações, abra cada lançamento de teste e clique em **Excluir**. Se excluir o errado, use **Desfazer**, que aparece embaixo logo depois.
2. Pode também excluir pelo celular. A exclusão de um aparelho aparece no outro.
3. Confira que os saldos voltaram ao que eram no passo 2.

## Se algo der errado
- O banco do PC fica em `%LOCALAPPDATA%\NKote\banco`. As cópias feitas antes de cada sincronização ficam em `%LOCALAPPDATA%\NKote\antes-de-sincronizar`, no PC, e na pasta interna do app, no celular.
- Nada da pasta NKote-Sync é apagado por nenhum dos dois apps. **Não apague arquivos dela à mão.**
- O backup do passo 1 restaura tudo como estava. Restaurar desliga a sincronização, e para ligar de novo o roteiro recomeça do passo 3.
