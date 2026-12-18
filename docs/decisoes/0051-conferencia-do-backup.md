# 0051. Conferência do backup (v0.13 · PC 0.5.0)

Data: 17/12/2026 · Situação: aceita

## Contexto
Um backup que não abre, ou que abre com números diferentes dos do app, só é descoberto no dia em que é preciso. O item 6 do briefing da v1.0 pede para conferir os backups.

## Decisão
- **A ficha:** junto de cada backup automático (`nkote-auto-<data>.nkote`), o `BackupAutomaticoServico` (no `:nucleo`, usado pelo celular e pelo PC) grava `nkote-auto-<data>.json`. A ficha (`FichaDoBackup`) guarda os números do app naquele instante:
  - saldo total, Disponível e número de movimentações;
  - o saldo de cada conta;
  - o guardado de cada caixinha;
  - o "Falta pagar" de cada cartão e crediário (devido + juros a pagar);
  - a data do app (os juros a pagar dependem dela).
  - Nada de movimentação ou descrição: só totais e nomes.
- **Se a ficha não grava,** o backup continua valendo, e a conferência dele sai parcial.
- **Os 7 da série contam só os `.nkote`;** a ficha de um backup apagado vai junto. Antes desta mudança, a ficha teria entrado na contagem e apagado backups.
- **Conferir** (`ConferenciaDeBackup.conferirOMaisNovo`):
  - pega o backup automático mais novo da pasta (sem nenhum, o `.nkote` mais novo);
  - restaura-o num banco em memória, descartável;
  - calcula a mesma ficha, com a data e a hora do backup, e compara.
- **Resultados:**
  - "Backup de 16/12 conferido ✓";
  - "conferido parcialmente" (sem ficha: backups antigos e manuais; só dá para ver que abre);
  - em vermelho, "não bate com o app", com cada diferença ("Conta “X”: saldo no app era…, no backup é…");
  - em vermelho, "não abre".
- **Quando:**
  - uma vez por semana;
  - no celular, ao abrir a Início e depois de cada backup automático (em todas as versões; nunca durante uma simulação);
  - no PC, depois do backup automático do dia;
  - quando o dono pede: "Conferir agora" em Mais → Backup no celular, "Conferir o backup" no menu do PC.
- **Onde o resultado fica:** fora do banco, sem migração. No celular, em SharedPreferences; no PC, em `%LOCALAPPDATA%\NKote\conferencia-backup.json`.
- **Onde aparece:** no celular, em Mais → Backup; se deu problema, também num cartão vermelho na Início. No PC, no aviso da janela.

## Consequências
- A ficha é calculada logo depois de gravar o backup. Uma alteração feita exatamente entre os dois daria um falso "não bate". Por isso a mensagem pede um backup novo, que resolve.
- Nenhuma regra financeira mudou: a ficha usa os mesmos cálculos das telas.
- Testes:
  - `ConferenciaDeBackupTest` (`:nucleo`, 8): a ficha, conferido, parcial, divergente, não abre, pasta vazia, a semana, os 7 com as fichas;
  - `PcIndependenteTest` (PC): conferência e a semana.
