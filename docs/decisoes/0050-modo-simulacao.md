# 0050. Modo simulação (v0.13)

Data: 17/12/2026 · Situação: aceita

## Contexto
O item 5 do briefing da v1.0 pede um modo para testar à vontade (lançar, excluir, preparar o mês) sem mexer nos dados de verdade, e depois decidir. Para salvar, a ordem do briefing é usar o mecanismo de lotes da sincronização, "e se não servir, pare e relate antes de inventar outro". **Serviu**, como descrito abaixo.

## Decisão
- **No celular**, nas três versões. **Correção (v1.0.0, 29/12/2026):** esta decisão dizia que o briefing não pedia a simulação no PC. Pedia. Ela existe no PC desde a 1.0.0 (ADR 0018 do PC), com as mesmas peças do `:nucleo`.
  - Mais → **Simular** começa a partir dos **números de agora** (um backup do app restaurado no banco da simulação) ou do **último backup** (o automático mais novo da pasta; sem pasta, o dono escolhe um arquivo).
  - O banco da simulação é `simulacao.db`, com o mesmo esquema (versão 12) e as mesmas migrações.
- **A interface troca de banco:**
  - A `MainActivity` fornece o container da simulação no lugar do real (`LocalContainer`) e recria a navegação (`key`), para nenhuma tela ficar com o container antigo.
  - Em todas as telas aparece a faixa amarela **"Simulação · nada aqui é real ainda"**, com "Encerrar".
  - O container do app de verdade continua em `NkPayAplicacao.container`. As notificações dos bancos vão para ele, e o sino some durante a simulação.
- **Pausado enquanto houver simulação:** a sincronização com o PC (`sincronizarAgora` sai antes), o backup automático (o worker sai), a tela de backup e restauração e as cópias antes de sincronizar. O selo e a faixa da sincronização somem da Início.
- **Sobrevive a fechar o app:** a ficha `simulacao/simulacao.json` (origem, quando começou, posição da auditoria no começo) é gravada por `.tmp` e renomeada. Ao abrir o app, se ela existe, a interface volta para a simulação antes da primeira tela.
- **Encerrar:** antes e depois (Disponível, Saldo total, Movimentações; no app × na simulação) e o número de registros mexidos, com "Salvar no app", "Descartar" e "Voltar à simulação".
- **Salvar no app, pelo mecanismo de lotes** (`AplicadorDaSimulacao`, no `:nucleo`):
  1. **O que mudou** são as auditorias do `simulacao.db` depois da posição inicial, nas tabelas sincronizadas, no formato `Lote`/`AlteracaoNoLote` (o mesmo da pasta). A restauração inicial não entra.
  2. **Conflito item por item:** um registro é conflito quando, no app, ele não é mais o que a simulação tinha no começo (o `antes` da primeira auditoria dele na simulação). Isso acontece quando o app mudou depois ou quando a simulação partiu de um backup antigo. O dono escolhe, um por um, "Manter o do app" (o padrão) ou "Usar o da simulação". Sem conflito, salva direto.
  3. **Antes de gravar,** guarda `antes-da-simulacao-<data>.nkote` (na pasta do backup automático, ou na pasta interna do app).
  4. **Grava numa transação só,** na ordem em que as mudanças foram feitas. Cada registro recebe o `atualizadoEm` de agora (assim a escolha vence também no PC) e uma auditoria **local** (sem origem), com o resumo "… (da simulação)". A sincronização então manda tudo ao PC como qualquer lançamento.
- **Descartar:** nada vai para o app. O banco e a ficha vão para `simulacoes/descartadas/<data>/`, onde ficam as 3 últimas. As salvas vão para `simulacoes/aplicadas/`, também com as 3 últimas.

## Mudanças na v1.0.0
- **Resumo ao encerrar** (`AplicadorDaSimulacao.resumo`, no `:nucleo`, igual nos dois): além do antes e depois, mostra a lista do que foi feito, com valor e data, e o "Falta pagar" dos cartões e crediários mexidos, no app e na simulação.
  - Uma compra aparece uma vez, e não uma vez por parcela. O que foi criado e desfeito dentro da simulação não aparece.
- **"Salvar no app" grava uma vez só.** Cada linha gravada no registro do app leva a marca da simulação (`simulacao-<início>-<n>`). Se ela já existe, nada é gravado de novo. Vale para toque duplo e para o app fechado logo depois de gravar.

## Consequências
- Nenhuma regra financeira mudou: os números da simulação são os mesmos cálculos sobre outro banco.
- O banco continua na versão 12; `simulacao.db` é um arquivo novo, não uma migração.
- Exclusões são lógicas (`excluidoEm`), então viajam como qualquer edição. Uma exclusão física, se existir, não vai, como já acontece na sincronização.
- Testes:
  - `SimulacaoTest` (`:nucleo`, 6): a simulação não toca o app, salvar leva só as mudanças como alterações locais, conflito e escolha do dono, a escolha da simulação vence no PC.
  - `SimulacoesTest` (app, 4): salvar com a cópia antes, descartar guarda as 3 últimas, sobrevive a fechar o app, e as capturas da faixa e da tela de encerrar.
