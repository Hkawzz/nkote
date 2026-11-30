# 0036 — Caixinhas com partes por origem (banco 9)

**Estado:** aceita (briefing da v0.9: item 7) · v0.9

## Contexto
O dono guarda dinheiro físico e dinheiro de banco na mesma caixinha e quer ver de onde vem cada parte, mover entre elas (depositou no banco o dinheiro físico, que continua guardado) e escolher de qual parte sai a retirada.

## Decisão
- **Tabela `parte_caixinha`** (banco 9): cada linha diz quanto entrou (+) ou saiu (−) de uma parte (a conta de origem) de uma caixinha, ligada à movimentação que a gerou. O saldo de uma parte é a soma das linhas válidas (de movimentações não excluídas). Nada é gravado como saldo.
- **"Sem origem definida" não tem saldo próprio:** é o que sobra (saldo da caixinha − partes atribuídas). Assim o total da caixinha continua sendo o saldo da conta CAIXINHA, e a soma das partes sempre bate com ele. Ela só aparece com saldo.
- **Operações:** guardar de X aumenta a parte X; retirar sai da parte escolhida (limitado ao saldo dela; destino padrão = a conta da parte); mover para outra caixinha leva a parte junto; rendimento entra na parte escolhida (padrão: a parte de banco com maior saldo, senão a primeira). Sem escolha (chamadas antigas), a saída começa pela parte da conta de destino e o resto sai das outras, da mais antiga para a mais nova.
- **Mover entre partes:** duas linhas sem movimentação, com o mesmo grupo. Não muda o total nem o saldo de nenhuma conta; não entra em entradas, despesas nem Análises. Auditado e pode ser desfeito.
- **"Banco" × dinheiro físico** (para o padrão do rendimento): conta com ícone "dinheiro" ou com "dinheiro" no nome é física; as outras são de banco.
- **Desfazer** (uma movimentação ou um movimento entre partes) é recusado se deixar alguma parte negativa.
- **Migração 8 → 9:** cria a tabela e recalcula as partes pelo histórico, em ordem cronológica (guardar de X → X; retirada → primeiro a parte da conta de destino, depois as outras da mais antiga para a mais nova; rendimentos e o que não dá para atribuir → "Sem origem definida"). Nenhuma linha existente muda.
- **Backup:** formato 2 (versões anteriores recusam). Backups antigos (`.nkote` da v0.8 e `.nkpay`) são restaurados e as partes são recalculadas pela mesma regra da migração.
