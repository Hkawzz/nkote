# Changelog

Todas as mudanças relevantes de cada versão. Formato inspirado em [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/), com versões no padrão [SemVer](https://semver.org/lang/pt-BR/).

As notas de cada Release do GitHub são tiradas automaticamente da seção da versão correspondente.

## [1.0.0] - 2026-12-29

> **Antes de atualizar, faça um backup** (Mais → Backup → Fazer backup agora) e guarde o arquivo fora do celular.
> O banco de dados **não muda** (continua na versão 12). Instala por cima do NKote (mesma assinatura).
> Só na versão pessoal: quem usa o NKote para PC, atualize o celular e o PC (1.0.0) no mesmo dia.

### Novo
- **Cartões:** "Escolher compras" paga, num pagamento só, compras de uma ou de várias faturas em aberto.
- **Cartões:** se você pagar um valor diferente do esperado, o app pergunta "O que é essa diferença?" (parcial, desconto, juros, multa…) e mostra quanto foi de cada compra, que você pode corrigir.
- **Simular:** ao encerrar, o resumo mostra também o que você fez, com valor e data, e o "Falta pagar" dos cartões mexidos.

### Mudou
- **A pagar mais clara:**
  - Um botão só, "Preparar [mês]". "Lançar contas fixas" saiu: no Preparar você já escolhe quais entram e o valor.
  - "De meses anteriores, a vencer" mostra, em amarelo, as contas de meses anteriores que ainda não venceram, com o mês delas e "vence em X dias". As sem vencimento têm uma seção própria, e "Deste mês" só tem contas do próprio mês.
  - No Preparar, "O que falta pagar de antes" é só conferência: não há mais nada para "levar". As que você já tinha levado aparecem na seção certa, uma vez só.
  - A revisão separa contas do mês, parcelas e o que falta de antes, e o total é o mesmo "Falta pagar" da tela.

- **Crediário:** a lista mostra "Parcelas de [mês]", e não "Fatura de [mês]".
- Só na versão pessoal: o celular busca o que o PC lançou assim que o app abre ou volta para a tela, e o selo mostra "Buscando…" enquanto espera o Google Drive.

### Corrigido
- **Desfazer pagamentos em qualquer ordem:** desfazer um pagamento antigo do cartão ou do crediário, com outros mais novos, não deixa mais juros no lugar errado. A conta sempre fecha.
- **Rascunhos:** o número inserido aparece onde a tela está, inteiro.
- **Empréstimos** com parcelas alteradas: o total agora conta os acréscimos e os abatimentos ("Pago R$ 0,00 de R$ 930,00", e não de R$ 900,00).

## [0.13.0] - 2026-12-18

> **Antes de atualizar, faça um backup** (Mais → Backup → Fazer backup agora) e guarde o arquivo fora do celular.
> O banco de dados **não muda** (continua na versão 12). Instala por cima do NKote (mesma assinatura).
> Só na versão pessoal: quem usa o NKote para PC, atualize o celular e o PC (0.5.0) no mesmo dia.

### Novo
- **Rascunhos** (Mais → Rascunhos): uma folha para desenhar, escrever e fazer contas com os números do app. Um dedo desenha; dois dedos movem a folha e dão zoom (25% a 400%); funciona com caneta. Uma linha com conta ganha o botão "= resultado". Os rascunhos vão junto no backup.
- **Simular** (Mais → Simular): teste lançamentos sem mexer nos números de verdade. No fim, veja o antes e depois e escolha salvar no app ou descartar.
- **Desfazer**: depois de lançar, editar, excluir ou pagar, a barra de baixo mostra "Desfazer" por 8 segundos.
- **Conferência do backup**: cada backup automático leva uma ficha com os saldos. Uma vez por semana (ou em "Conferir agora"), o app abre o backup e confere se ele bate com a ficha. Se não bater, aparece um aviso vermelho no Início.
- **Boas-vindas** no primeiro uso e esta folha de **Novidades**, que também fica em Mais → Sobre.
- Só na versão do GitHub: **atualizar pelo app**. Em Mais → Sobre → Atualizações, "Procurar atualização" vê se há versão nova nas Releases do NKote e, com o seu OK, baixa e instala por cima, sem perder os dados. A internet só é usada para isso, quando você pede; "Procurar sozinho uma vez por dia" vem desligado.
- Só na versão pessoal: **atualizar pelo app**, lendo a pasta NKote/atualizacoes do Drive (sem internet). Procura sozinho uma vez por dia; a versão nova aparece no Início.
- Só na versão pessoal (sincronização com o PC):
  - Ligar a sincronização em qualquer ordem: se os dois aparelhos têm dados, uma tela pergunta o que fica, e uma cópia é guardada antes da escolha.
  - Aviso "O outro aparelho começou do zero" e o botão "Desligar a sincronização".
  - Selo da sincronização e botão de atualizar no Início, e menos espera para os lançamentos chegarem.

### Mudou
- Animações num padrão só (de 150 a 300 ms), com o "voltar" preditivo do Android. Com "Remover animações" ligado nas configurações do Android, nada anima.
- O menu Mais rola (ele ficou maior que a tela de alguns celulares).
- Só na versão do GitHub: o APK das Releases passa a ser a "versão do GitHub" (a da Play fica só para a loja, sem atualizador). Instala por cima da que você tem, sem perder os dados.

## [0.12.0] - 2026-12-17

> **Antes de atualizar, faça um backup** (Mais → Backup → Fazer backup agora) e guarde o arquivo fora do celular.
> O banco de dados muda para a **versão 12** (as movimentações ganham hora). A atualização migra sozinha; as movimentações antigas ficam sem hora e nenhum valor muda. Instala por cima do NKote (mesma assinatura).
> Quem usa o NKote para PC: atualize o celular e o PC (0.4.0) **no mesmo dia**. Enquanto um estiver na versão antiga, a sincronização fica pausada, sem perder nada.

### Novo
- **Hora nas movimentações:** o formulário tem a hora ao lado da data (uma nova vem com a hora de agora; dá para deixar sem hora). As listas mostram a hora e, no mesmo dia, a mais recente vem primeiro. Pagamentos de contas, faturas e parcelas também guardam a hora.
- **Cartões:** o número grande é o **"Falta pagar"**, com "R$ X da compra + R$ Y de juros" embaixo. O quadro "Juros a pagar" saiu. As faturas em aberto seguem a ordem do vencimento, e as pagas ficam numa seção recolhida "Pagas (N)".
- Só na versão pessoal (notificações dos bancos):
  - "**Foi para pagar uma conta**": uma despesa da notificação paga uma conta, fatura ou parcela em aberto, sem criar uma despesa a mais.
  - Ignorar pede confirmação, e o sino ganhou um **Histórico** dos últimos 30 dias, com "Trazer de volta" e atalho para a movimentação criada.

### Mudou
- Backups antigos (bancos 8 a 11) continuam restaurando; as movimentações vêm sem hora.

## [0.11.3] - 2026-12-14

> O banco de dados **não muda** (continua na versão 11). Instala por cima do NKote (mesma assinatura).
> Inclui a 0.11.2, que não chegou a ser publicada. Na versão do GitHub nada muda: tudo abaixo é da sincronização com o PC, que só existe na versão pessoal.

### Corrigido
- O que era lançado no PC só chegava ao celular depois de alguém abrir a pasta no app do Google Drive. O Drive do celular entregava a lista de arquivos que tinha guardada. Agora, antes de ler, o celular pede ao Drive a lista nova da pasta (o mesmo pedido de "puxar para atualizar" do app Arquivos). Se o Drive não atender o pedido, tudo continua como antes.
- Se o Drive mostra um arquivo do outro aparelho mais novo, mas ainda não entregou o anterior, o app avisa "Faltam arquivos do PC; o Drive do celular ainda não os entregou", em vez de parar calado. Nenhum lançamento é pulado.
- Da 0.11.2: o app parecia sempre "um atrás".
  - Com o app aberto, o celular agora sincroniza logo depois de cada lançamento e busca o que veio do PC a cada minuto.
  - O celular espera o Google Drive trazer a lista nova (até 15 segundos) quando ele avisa que ainda está carregando.

### Novo
- Em Mais → Backup → "Sincronizar com o PC":
  - "Último lote recebido do PC: N, de dd/MM HH:mm";
  - o "Testar pasta" mostra o último arquivo do PC que o celular enxerga e se o Drive aceitou o pedido de lista nova.

## [0.11.1] - 2026-12-10

> O banco de dados **não muda** (continua na versão 11). Instala por cima do NKote (mesma assinatura).

### Corrigido
- Sincronização com o PC (só na versão pessoal): quando o celular e o PC criavam a pasta dos lotes ao mesmo tempo, o Google Drive guardava duas pastas com o mesmo nome e nenhum aparelho via o que o outro lançou. Agora as duas valem como uma só (nada é apagado), e ao ligar a sincronização o celular já cria essa pasta. Na versão do GitHub nada muda.

## [0.11.0] - 2026-12-10

> ⚠️ **Antes de atualizar, gere um backup em Mais → Backup e guarde o arquivo fora do celular.**
> Esta versão **atualiza o banco de dados (versão 11)**: o registro de alterações ganha um campo novo (vazio nos registros que já existem) e são criadas as tabelas da sincronização. Nenhum valor muda. Ela instala por cima do NKote (mesma assinatura).

Preparação para o **NKote no computador, fase 2**.

### Adicionado
- Banco versão 11, com migração 10 → 11 testada (as tabelas ficam idênticas; o backup da v0.10 continua restaurando).
- Por dentro: o motor de sincronização entre o celular e o computador por uma pasta comum (lotes que saem do registro de alterações; vence a alteração mais recente; nada é apagado). Na versão do GitHub ele **não é usado**: não há tela, tarefa nem serviço de sincronização (o CI confere).

### Alterado
- Restaurar um backup desliga a sincronização (só tem efeito na versão pessoal).
- O relógio interno do app nunca volta: duas alterações nunca ficam com o mesmo instante, mesmo se o relógio do celular for ajustado para trás.

## [0.10.1] - 2026-12-10

A versão do GitHub não lê notificações.

### Alterado
- O APK das Releases passa a ser a versão **play**: sem leitura de notificações e sem as funções do computador (o Play Protect bloqueava o APK anterior). Nome do arquivo: `NKote-vX.Y.Z.apk`. Instala por cima (mesma assinatura); o banco continua na versão 10.
- A versão pessoal (notificações e PC) deixa de ser publicada: fica só no computador do dono.
- Conferência nova no CI: a versão play não pode conter as classes da cópia para o PC nem do leitor de notificações.

## [0.10.0] - 2026-12-08

> ⚠️ **Antes de atualizar, gere um backup em Mais → Backup e guarde o arquivo fora do celular.**
> O banco de dados **não muda** nesta versão (continua na versão 10). Ela instala por cima do NKote (mesma assinatura).

Preparação para o **NKote no computador** (fase 1: só leitura).

### Adicionado
- **Só no APK (versão pessoal):** Mais → Backup → **Computador**: "Deixar uma cópia para o PC". Ao sair do app, se algo mudou, o celular grava uma cópia na subpasta **NKote-PC** da pasta escolhida (pode ser a do backup automático, no Google Drive). Ficam só as 3 mais recentes; nenhum outro arquivo da pasta é apagado. Mostra a última cópia e tem "Fazer agora". O NKote do computador lê essa pasta e só mostra os dados (lançar continua sendo no celular).

### Mudado
- Por dentro: as regras, o banco e o backup foram para um módulo compartilhado com o app de computador. **Nada muda no uso do celular**; os números são os mesmos (há um teste que confere isso).

## [0.9.0] - 2026-11-29

> ⚠️ **Antes de atualizar, gere um backup em Mais → Backup e guarde o arquivo fora do celular.**
> Esta versão atualiza o banco de dados (versão 10): guarda a ordem das contas, calcula as **partes** de cada caixinha pelo histórico (o total de cada caixinha não muda) e cria as tabelas dos pré-registros. O app guarda sozinho uma cópia do banco antes de atualizar. Ela instala **por cima do NKote** (mesma assinatura). Sugestão: teste antes no app de debug, com uma cópia dos dados (`docs/roteiro-teste-v0.9.md`).

Os 10 itens do teste da v0.8.

### Adicionado
- **Caixinhas com partes:** cada caixinha mostra de qual conta veio cada parte do dinheiro. Retirar escolhendo a parte (o destino padrão é a conta dela), **Entre partes** (ex.: depositou no banco o dinheiro físico guardado; o total não muda) e rendimento na parte escolhida. Rendimentos antigos ficam em "Sem origem definida", que pode ser movida.
- **Atrasadas:** em A pagar, a seção **Atrasadas** fica no topo, da mais antiga para a mais nova, com "Atrasada" em vermelho e **"venceu há X dias"** no lugar do "ref.". O mesmo texto na Início, no cartão e nos empréstimos.
- **Conta fixa já vencida:** no cadastro (e na edição), "Já tenho uma conta deste tipo vencida e não paga", com data e valor; ela entra na hora como atrasada.
- **Valor pago maior em parcelas pagas antes do app:** no cadastro da compra anterior e em "Corrigir valor pago" na parcela. O excedente vira **Encargos financeiros na data do pagamento**; o devido não muda.
- **Filtros em Movimentações:** por data (um dia ou um intervalo) e por categoria (uma ou várias), com o total do resultado e "Limpar".
- **Editar ordem das contas** (e dos benefícios), arrastando ou pelas setas.
- **Só no APK (versão pessoal):** pré-registros pelas notificações do **Mercado Pago** e do **Bradesco**, no sino da Início. Pix recebido vira entrada; Pix enviado, despesa; Pix para você mesmo e "Você depositou" viram transferência (uma saída e uma entrada de mesmo valor em até 10 minutos viram uma transferência só). **Nada muda no saldo até você aprovar.** Configure em Mais → Notificações dos bancos (acesso a notificações, bateria, conta de cada banco e o seu nome). Avisos que o app ainda não sabe ler ficam em "Não reconhecidas".

### Mudado
- **Início:** sem os blocos Cartões e Caixinhas (continuam nas telas próprias); "Minhas contas" e "Benefícios" ocupam a largura toda quando sobra uma conta na linha.
- **Release:** o APK é a versão pessoal; o AAB (Play) é a versão play, que não lê notificações.
- Backups novos usam o formato 2 (a v0.8 não abre); backups antigos continuam sendo restaurados.

## [0.8.1] - 2026-11-24

> ⚠️ **Antes de atualizar, gere um backup em Mais → Backup e guarde o arquivo fora do celular.**
> Esta versão instala **por cima do NKote 0.8.0** (mesma assinatura) e não mexe no banco de dados. Se você ainda usa o NK Pay, siga primeiro os passos da 0.8.0.

**Logo novo do NKote.**

### Mudado
- **Ícone novo** (bloco de notas com o monograma NK): ícone adaptável com frente, fundo e camada monocromática (ícones temáticos do Android 13+). O app de debug ganha um selo **DEBUG** para não ser confundido com o principal.
- **Mais → Sobre** mostra a assinatura do logo.
- O ícone de 512 px para a Play está em `docs/loja/`.

## [0.8.0] - 2026-11-24

> ⚠️ **Antes de instalar, gere um backup no NK Pay (Mais → Backup e restauração) e guarde o arquivo fora do celular.**
> **O app agora se chama NKote e é instalado como um app novo**, ao lado do NK Pay (o identificador mudou para `com.hkawzz.nkote`). Ele **não** instala por cima e começa vazio; os seus dados passam pelo backup:
> 1. No **NK Pay**, faça um backup (arquivo `.nkpay`) e guarde-o fora do celular.
> 2. Instale o **`nkote-v0.8.0.apk`**. Ele aparece como "NKote", ao lado do NK Pay.
> 3. No NKote, **Mais → Backup → Restaurar de um arquivo** e escolha o `.nkpay`. O banco é atualizado (versão 7) durante a restauração.
> 4. **Confira** saldos, contas, cartões, empréstimos e A pagar com o NK Pay ao lado.
> 5. Só então **desinstale o NK Pay**.
>
> Sugestão: teste antes no app de debug, com uma cópia dos dados (`docs/roteiro-teste-v0.8.md`).

**NKote**: caixinhas de verdade, saldo sem cheque especial, Início completa e backup automático.

### Adicionado
- **Caixinhas:** cada objetivo tem a sua caixinha, uma conta de dinheiro seu separada. **Guardar** e **retirar** são transferências entre a conta e a caixinha (o Saldo total não muda); **mover** entre caixinhas; **rendimento** é uma entrada (categoria Rendimentos). A caixinha **não** é meio de pagamento: não aparece para lançar despesa nem para pagar nada.
- **Início completa:** abaixo do card principal, só quando há conteúdo: Próximos vencimentos (7 dias e atrasados, com atalho para pagar), Cartões (devido e próxima fatura), Caixinhas (até 3) e A receber.
- **Backup automático** (Mais → Backup): escolha uma pasta (pode ser do Google Drive) e a frequência (Diário, padrão; Semanal; Mensal). O app guarda os **7 mais recentes** da série automática e **nunca** apaga os backups feitos à mão. Mostra a data e o resultado do último, tem "Fazer agora" e avisa na Início se falhar. Em Samsung, libere o NKote da economia de bateria.
- **Excluir pela aba Movimentações** um lançamento que pertence a um cartão, empréstimo, caixinha ou conta a pagar explica o motivo e leva à tela certa. A recusa de excluir uma compra com pagamentos lista cada um, com "Desfazer".
- **Mais → Sobre:** política de privacidade (texto provisório) e e-mail de suporte.
- **Release:** além do APK, um **AAB** assinado com a mesma chave (para a Play).

### Mudado
- **Sem cheque especial:** nenhuma saída pode deixar uma conta própria, de benefício ou caixinha negativa. Ex.: "Saldo insuficiente no Pix (R$ 40,00). Registre a entrada antes ou escolha outra conta." Vale para despesas, transferências, pagamentos, empréstimos, guardar, editar, excluir e desfazer.
- **Saldo total** = contas próprias + caixinhas; **Guardado** = soma das caixinhas.
- **Objetivos da v0.7 viram caixinhas zeradas:** como na v0.7 o dinheiro nunca saiu das contas, os saldos continuam iguais; o histórico antigo fica só para leitura, e uma mensagem explica isso uma vez.
- Backups novos terminam em **`.nkote`**; os `.nkpay` continuam sendo aceitos.

### Removido
- O **ajuste** do valor guardado e o aviso de "guardado maior que o saldo" (com caixinhas de verdade, não acontecem mais).

## [0.7.0] - 2026-11-23

> ⚠️ **Antes de atualizar, gere um backup em Mais → Backup e guarde o arquivo fora do celular.**
> Esta versão atualiza o banco de dados (cria as tabelas de objetivos; nenhuma tabela existente muda e nenhum dado é reescrito). O app guarda sozinho uma cópia do banco antes de atualizar. Sugestão: teste antes no app de debug, com uma cópia dos dados (`docs/roteiro-teste-v0.7.md`).

**Objetivos e reservas**, e a preparação do teste profundo.

### Adicionado
- **Aba Objetivos:** reservas sobre o seu dinheiro próprio. O dinheiro continua na conta; o objetivo só separa uma parte dele.
  - Meta e prazo opcionais (sem meta, é uma "caixinha"), ícone e cor; guardado, falta, % e "guardar R$ X/mês até [data]".
  - **Guardar** (bloqueado sem Saldo disponível suficiente), **retirar** (não é despesa), **mover** entre objetivos e **ajustar** o valor guardado (a diferença fica no histórico). Todo movimento pode ser **desfeito**, sem deixar objetivo negativo.
  - **Concluir** e **arquivar** mantêm o guardado; **excluir** só sem nada guardado.
  - Para gastar o dinheiro guardado: retire do objetivo e depois lance a despesa (o "?" explica).
- **Saldo disponível = Saldo total − Guardado** de verdade: com algo guardado, a Início mostra Saldo total e Guardado. Se o guardado passar do saldo, o disponível fica negativo, com aviso; nada é reduzido sozinho.
- **Análises:** seção Objetivos (guardado agora, guardado e retirado no período, progresso).
- **Teste profundo:** `docs/roteiro-teste-profundo.md` (todo o app, com números) e `docs/registro-de-problemas-v0.8.md`.

### Observação
- Guardar, retirar, mover e ajustar **não** são entradas, saídas nem despesas, e não mudam o saldo de nenhuma conta.

## [0.6.0] - 2026-11-23

> ⚠️ **Antes de atualizar, gere um backup em Mais → Backup e guarde o arquivo fora do celular.**
> Esta versão atualiza o banco de dados (acrescenta uma coluna vazia às compras e cria a tabela das pendências levadas; nenhum dado existente é reescrito). O app guarda sozinho uma cópia do banco antes de atualizar. Sugestão: teste antes no app de debug, com uma cópia dos dados (`docs/roteiro-teste-v0.6.md`).

Ajustes dos testes da v0.5 (compra com juros, parcelas antecipadas, excluir e arquivar) e o assistente **Preparar próximo mês**.

### Adicionado
- **Compra parcelada com juros:** informe o valor da compra e o valor da parcela. A despesa da compra é o valor original; os **juros do parcelamento** viram despesa (Encargos financeiros) **parcela a parcela, quando cada uma é paga**. A tela do cartão mostra o **Devido** e os **Juros a pagar**, com "?".
- **Compra anterior ao app:** **parcelas antecipadas**, com o valor pago ou o desconto (o desconto aparece em "Descontos obtidos", no mês da compra). Compras anteriores com juros contam só a parte da compra no devido.
- **Preparar [mês]** em A pagar (e sugerido na virada do mês): contas fixas marcadas com o valor do mês anterior (editável), parcelas do mês para conferência, pendências atrasadas para levar ao mês novo, revisão e confirmação de uma vez. Nada é gravado antes de confirmar, e repetir não duplica.
- **Empréstimos → Pessoas:** editar o nome, arquivar, desarquivar e excluir.
- **Empréstimo anterior:** "Total de parcelas do contrato" e "Parcelas já pagas"; as pendentes ficam numeradas (ex.: 5/12).
- **Cartões e crediários:** "Mostrar arquivados", Desarquivar e Excluir.

### Alterado
- **Excluir** cartão, crediário ou pessoa só sem nada ligado; com histórico, o app explica e oferece **Arquivar**.
- **Arquivar** é recusado enquanto houver valor devido, a pagar ou a receber.
- Pagamentos de fatura, de parcela e de compras escolhidas separam a parte da compra e os juros; **Desfazer** remove os juros junto.

## [0.5.0] - 2026-11-23

> ⚠️ **Antes de atualizar, gere um backup em Mais → Backup e guarde o arquivo fora do celular.**
> Esta versão atualiza o banco de dados (cria a tabela de empréstimos e acrescenta uma coluna vazia às contas a pagar; nenhum dado existente é reescrito). O app guarda sozinho uma cópia do banco antes de atualizar. Sugestão: teste antes no app de debug, com uma cópia dos dados (`docs/roteiro-teste-v0.5.md`).

**Empréstimos**, o Resumo da Início pelo dinheiro que entra e sai, e a ajuda "?".

### Adicionado
- **Empréstimos** (Mais → Empréstimos), em duas abas: **Recebidos** (eu devo) e **Concedidos** (me devem), agrupados por pessoa, com o total, as parcelas e as atrasadas ("vencida há N dias").
  - **Cadastro** com parcelas automáticas ou personalizadas; o app mostra na hora o total e os juros previstos.
  - **Peguei emprestado:** o dinheiro entra na conta, e os juros viram **uma** despesa (Encargos financeiros) na data. Pagar a parcela é só transferência.
  - **Emprestei:** o dinheiro sai da conta. Cada parcela recebida é dividida em **devolução** e **juros recebidos** (receita), na proporção; o último recebimento fecha os centavos.
  - Pagar ou receber **a mais ou a menos**: o app pergunta (parcial, desconto, juros, multa…). Todo pagamento pode ser **desfeito**.
  - **Alterar parcelas** ainda sem pagamento (valor e data, uma ou as seguintes).
  - **Empréstimo anterior ao app:** só as parcelas que faltam, sem mexer no Pix; no "emprestei", com os juros contidos opcionais. Aviso de possível duplicidade.
  - As parcelas de empréstimo que você deve aparecem em **A pagar**.
- **Ajuda "?"** nos indicadores da Início, das Análises e dos Empréstimos: o que é, como é calculado, exemplo e o que não é.
- **Análises:** seção Empréstimos (a pagar, a receber, juros pagos e recebidos, atrasadas) e "Descontos concedidos" separados dos obtidos.
- **Arquivar** cartões e crediários na tela deles.

### Alterado
- **Início:** o card passa a se chamar **Saldo disponível**. O **Resumo do mês** mostra **Entradas, Saídas e Saldo das movimentações** do seu dinheiro próprio: compras no cartão saem quando a fatura é paga, e despesas do VA/VR não são saídas.
- **Análises:** "Despesas registradas" e "Saídas do dinheiro próprio" lado a lado, cada um com "?"; a evolução mensal destaca o mês atual.
- Contas de empréstimo seguem as mesmas proteções dos cartões: não aparecem nas listas para lançar e não aceitam lançamentos avulsos.

## [0.4.0] - 2026-11-23

> ⚠️ **Antes de atualizar, gere um backup em Mais → Backup e guarde o arquivo fora do celular.**
> Esta versão atualiza o banco de dados (cria as tabelas de compras e de pagamentos de fatura e acrescenta ícone e cor às categorias; nenhum dado existente é reescrito). O app guarda sozinho uma cópia do banco antes de atualizar. Sugestão: teste antes no app de debug, com uma cópia dos dados (`docs/roteiro-teste-v0.4.md`).

**Cartões e crediários**, categorias com ícone e cor, a nova tela Início e as Análises.

### Adicionado
- **Cartões e crediários** (Mais → Cartões e crediários): cadastro com limite, dia de fechamento e dia de vencimento; cartão visual com o devido e o limite disponível. O devido **nunca** entra no Disponível.
- **Compra parcelada:** a compra inteira entra como despesa no mês da compra, e as parcelas caem nas faturas pelo dia de fechamento (a última parcela absorve os centavos).
- **Compra feita antes de usar o app:** registra uma dívida que você já tinha, com as parcelas já pagas (ou pagas em parte), sem mexer no Pix nem no Disponível. O app **avisa** quando encontra algo parecido já lançado e nunca converte nada sozinho.
- **Fatura:** pagar um valor (total ou parcial; o valor cobre primeiro as faturas mais antigas em aberto) ou escolher as compras que está pagando. Pagar a fatura é uma transferência, não uma despesa nova. Se pagar a mais, o app pergunta se foi juros, multa, tarifa ou IOF. Fatura vencida fica atrasada no mês original, sem juros automáticos. Todo pagamento pode ser **desfeito**.
- **Crediário:** cada parcela é paga na tela dela, com parcial, desconto (que reduz o que você deve, sem virar receita) e encargos.
- **Faturas em A pagar:** uma linha por fatura, deste mês e atrasadas.
- **Categorias com ícone e cor:** 40 ícones, 12 cores e uma cor personalizada (clareada automaticamente para ficar legível). As categorias que você já tinha recebem uma aparência sugerida pelo nome, registrada no Registro de alterações.
- **Análises** (Mais → Análises): resultado do período, despesas por categoria, evolução mensal, fluxo do dinheiro próprio, contas e carteiras, e cartões. Filtros de este mês, 3, 6 e 12 meses.

### Alterado
- **Nova tela Início:** Disponível em destaque, Minhas contas em 2 colunas, Benefícios em 3 colunas (com Ver todas), o Resumo do mês com seletor e as últimas movimentações agrupadas por dia, com o ícone da categoria.
- **Visual v2:** cards com cantos maiores, destaque com degradê roxo e ícones em quadrados com a cor da categoria.
- Cartões e crediários não aparecem nas listas para lançar movimentações nem no Pagar das contas fixas.
- O app de debug passa a se chamar "NK Pay debug".

## [0.3.0] - 2026-11-22

> ⚠️ **Antes de atualizar, gere um backup em Mais → Backup e guarde o arquivo fora do celular.**
> Esta versão atualiza o banco de dados (só adiciona tabelas novas; nada do que existe é alterado). Por segurança, o app também guarda sozinho uma cópia do banco antes de atualizar.

**Contas a pagar** e um visual refinado.

### Adicionado
- **Aba A pagar:** as contas de cada mês, com o que falta pagar e o que já foi pago. As contas vencidas e não pagas continuam aparecendo como **atrasadas**, no mês original.
- **Contas fixas** (Mais → Contas fixas): os modelos que se repetem todo mês. O botão **"Lançar contas fixas de [mês]"** deixa você escolher quais entram no mês e nunca duplica.
- **Conta avulsa:** algo a pagar uma vez só, com vencimento opcional.
- **Botão Pagar:** escolhe a conta de onde sai o dinheiro, o valor e a data, e mostra antes o que vai ser registrado.
  - **Pagou menos:** pergunta se foi *pagamento parcial* (o restante continua pendente) ou *desconto* (quita, sem criar receita).
  - **Pagou mais:** pergunta se foi juros, multa, tarifa ou IOF. O encargo vira uma despesa separada, em "Encargos financeiros".
  - A despesa é sempre o valor efetivamente pago, no mês em que foi paga.
  - Cada pagamento pode ser **desfeito** (a despesa, o encargo e o desconto saem juntos).

### Alterado
- Visual refinado, mantendo a identidade preta e roxa: espaçamentos, cantos e tipografia padronizados; ícones em um estilo só; item ativo da barra inferior mais claro.
- O botão "+" saiu da Início (lançar continua na aba Movimentações).
- A aba Mais sempre reabre no menu principal.
- Transições mais rápidas.
- Uma despesa criada pelo botão Pagar só pode ser mudada pela própria conta a pagar (desfazendo o pagamento).

### Segurança dos dados
- Migração do banco testada com cópia fiel do banco da v0.2: contas, movimentações, categorias, saldos e histórico ficam idênticos, sem duplicações.
- Backups feitos na v0.2 continuam restauráveis.

## [0.2.0] - 2026-11-22

**Backup e restauração.** A partir desta versão, perder ou trocar de celular não precisa mais significar perder os dados.

### Adicionado
- **Mais → Backup e restauração.**
  - **Fazer backup agora:** gera um arquivo `.nkpay` com tudo (contas, categorias, movimentações, inclusive as excluídas, e o Registro de alterações) e salva onde você escolher, como uma pasta do Google Drive ou Downloads.
  - **Restaurar de um arquivo:** confere o arquivo (se está íntegro e se é de uma versão compatível), mostra a data e o que ele contém e só substitui depois da sua confirmação.
  - Antes de restaurar, o app guarda sozinho uma **cópia do estado atual** ("Cópias antes de restaurar"), para você poder desfazer.
  - A restauração aparece no Registro de alterações.
- **Aviso na Início** quando você ainda não fez nenhum backup, ou quando o último tem 7 dias ou mais.
- 10 testes novos do backup: ida e volta idênticas, nenhuma mistura de dados, desfazer pela cópia automática e recusa de arquivos corrompidos, adulterados ou de versão mais nova.

## [0.1.1] - 2026-11-22

Ajustes de uso pedidos depois do primeiro teste no celular.

### Alterado
- **Digitar valores ficou como nos apps de banco:** o campo começa em 0,00 e cada número entra pela direita (0,01 → 0,12 → 1,27 → 12,78 → 127,80). Não é mais preciso apagar o 0,00. Nos campos que aceitam valor negativo (saldo inicial e ajuste), o botão **+/−** inverte o sinal.
- **Transições mais fluidas:** abrir uma tela desliza da direita e voltar desliza para a direita, em cerca de 0,25 s. Trocar de aba usa um fade rápido. Antes, todas as transições usavam o fade padrão, de 0,7 s.
- **Início mostra o saldo de cada conta** de dinheiro próprio ("Suas contas"). Tocar em uma conta abre a tela dela.

## [0.1.0] - 2026-11-22

Primeira versão para uso no dia a dia: contas, categorias, movimentações e o Registro de alterações. **A partir desta versão, os dados são reais: nenhuma atualização futura pode apagá-los.**

### Adicionado
- **Contas e carteiras** (Mais → Contas e carteiras): criar, editar, arquivar e excluir. Cada conta é *Dinheiro próprio* (Pix, dinheiro, bancos) ou *Benefício* (VA, VR, outro), com saldo inicial, data e cor opcional. A tela da conta mostra o saldo atual calculado e as movimentações dela. Uma conta com movimentações não pode ser excluída: o app oferece arquivar.
- **Categorias** (Mais → Categorias): sugestões criadas na primeira abertura (Alimentação, Moradia, Transporte, Saúde, Lazer, Tecnologia, Assinaturas, Educação, Outros) e a categoria de sistema "Encargos financeiros". Dá para criar, renomear e arquivar. Uma categoria arquivada some das novas escolhas e continua nos registros antigos.
- **Movimentações**: os 4 tipos (entrada, despesa, transferência e ajuste), com um formulário que muda conforme o tipo. O ajuste pode ser informado pelo **novo saldo**, e o app calcula a diferença. A lista é agrupada por dia, com seletor de mês, filtros por tipo e por conta e totais de entradas e despesas do mês (transferências e ajustes não entram).
- **Início**: Disponível em destaque, dinheiro próprio, reservado (R$ 0 até os objetivos chegarem), bloco **Benefícios** separado (nunca somado ao disponível), entradas e despesas do mês, últimas 5 movimentações e botão +. Na primeira abertura, mostra um passo a passo curto.
- **Registro de alterações** (Mais → Registro de alterações): toda criação, edição e exclusão, com data e hora e com o valor antes e depois de cada campo.
- Banco de dados local (Room/SQLite) com esquema versionado e sem migração destrutiva. Toda alteração é gravada na mesma transação da sua auditoria.
- 44 testes automáticos com dados fictícios: regras de saldo, banco de dados e um roteiro de aceite executado pela interface, que também gera capturas de tela.

### Segurança
- A Release só é publicada se o APK estiver assinado com a keystore oficial (o workflow confere a impressão digital do certificado).

## [0.0.1] - 2026-11-21

Primeira versão instalável. Ela não tem funcionalidades financeiras: serve para validar o caminho completo, do código até o celular (CI, assinatura, Release e instalação).

### Adicionado
- Projeto Android (Kotlin, Jetpack Compose e Material 3), com `applicationId` `com.nkpay.app`, para Android 8 ou mais novo.
- Tema escuro próprio (fundo `#09090B`, roxo `#4C1D95` e lilás `#A78BFA`), com algarismos tabulares nos valores.
- Ícone do app e nome "NK Pay".
- Barra inferior com as abas **Início · Movimentações · A pagar · Objetivos · Mais**. Todas mostram telas vazias, sem dados falsos.
- Tela **Mais**, com Contas e carteiras, Categorias, Registro de alterações e **Sobre** (mostra a versão do app).
- Formatação de dinheiro em pt-BR a partir de centavos (`R$ 1.234,56`), com testes.
- CI no GitHub Actions (compila e testa) e Release automática com o APK assinado a cada tag `v*`.
- Documentação: README com o passo a passo de instalação, regras financeiras e registros de decisão.
