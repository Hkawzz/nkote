# 0045. Hora da movimentação (v0.12, banco 12; PC 0.4.0)

Data: 16/12/2026 · Situação: aceita

## Contexto
O dono quer saber em que hora cada gasto aconteceu e ver a lista do dia na ordem em que as coisas aconteceram. Até a v0.11, o lançamento tinha só a data (regra 1.2). Isso evitava erros de fuso, mas deixava o dia sem ordem: dois cafés no mesmo dia apareciam pela ordem em que foram digitados.

## Decisão

### 1. O campo
- `movimentacao.hora`: `INTEGER` anulável, com os **minutos desde a meia-noite** no horário local (0 a 1439). Exemplo: 14:32 = 872.
- No domínio, `Movimentacao.hora` é um `LocalTime?` sem segundos. `Horas` faz a conversão, a leitura (`"14:32"`, `"1432"`, `"9"`) e a ordem.
- **Por que minutos e não `LocalTime` em texto:** um número é simples de ordenar no SQL (`ORDER BY data DESC, hora IS NULL, hora DESC`), não tem formato a combinar entre o celular e o PC e é pequeno no backup e nos lotes. Por continuar separada da data, a hora não muda o dia de nada (o cuidado da regra 1.2 continua valendo).
- A hora é **opcional**. Vazio quer dizer "não sei a hora". Nenhum cálculo usa a hora: saldos, faturas, A pagar, Análises e caixinhas dão os mesmos números.

### 2. De onde vem a hora
| Origem | Hora |
|---|---|
| Lançamento novo no formulário | a hora de agora, que dá para mudar ou apagar |
| Pré-registro aprovado (notificação) | a hora da notificação |
| Pagamento de conta, fatura ou parcela; compra; empréstimo; guardar/retirar/rendimento da caixinha | a hora de agora (`Relogio.horaAgora()`) |
| Compra ou empréstimo "anterior ao app" e os ajustes de "pagas antes do app" | sem hora (são históricos) |
| Tudo o que existia antes da v0.12 | sem hora |

### 3. Ordem
No mesmo dia, a hora mais recente vem primeiro. As sem hora ficam no fim do dia. Quando a hora é igual, o último lançado aparece primeiro, como antes. A mesma regra vale no celular (lista, Início, tela da conta) e no PC (lista e CSV).

### 4. Migração 11 → 12
- `ALTER TABLE movimentacao ADD COLUMN hora INTEGER`. O mesmo SQL (`Migracao11Para12.SQL`) serve ao celular (`MIGRACAO_11_12`) e ao PC (`MIGRACAO_JVM_11_12`).
- Nenhuma linha muda e todas ficam sem hora. O teste (`MigracaoV12Test`) monta um banco 11 fiel a partir do cenário da paridade e confere tabela por tabela, além de conferir que os números (`Paridade`) são idênticos.
- **PC:** antes de migrar, `AberturaDeBackup.bancoNoArquivo` copia o banco (e `-wal`/`-shm`) para `antes-de-migrar/banco-v11-antes-da-v12-<momento>`, ao lado do arquivo, e mantém as 3 cópias mais recentes (`MigracaoPcV12Test`).

### 5. Backup
- O `.nkote` da v0.12 leva `hora` em cada movimentação (`versaoBanco` 12; o formato do arquivo não muda).
- Backups antigos (`.nkpay` e `.nkote` das versões 8 a 11) restauram com a hora vazia e os mesmos números. A matriz está no `MigracaoV12Test`.
- Um backup 12 aberto numa v0.11 é recusado, como antes ("feito numa versão mais nova").

### 6. Sincronização
- Os lotes passam a ter `versaoBanco` 12 e levam a hora no registro, inclusive quando a hora é editada ou apagada.
- Um aparelho que ainda está no banco 11 **pausa** quando encontra um lote 12 (a regra da ADR 0043). Ele não aplica nada nem apaga nada, e retoma quando for atualizado (`SincronizacaoTest`).
- Por isso o celular v0.12.0 e o PC 0.4.0 saem juntos, e o dono atualiza os dois no mesmo dia.

## Consequências
- A regra 1.2 de `regras-financeiras.md` passa a dizer que o lançamento tem data e, se quiser, hora.
- Os testes antigos de migração (1 → 2 até 10 → 11) migram até a versão atual, então passaram a ignorar a coluna nova vazia (`|hora=NULL`), do mesmo jeito que já ignoravam `origemDispositivoId` desde a v0.11. Nenhum teste de regra mudou.
