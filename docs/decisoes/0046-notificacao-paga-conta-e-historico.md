# 0046. Notificação que pagou uma conta, e o histórico do sino (v0.12, só a versão pessoal)

Data: 16/12/2026 · Situação: aceita

## Contexto
Muitas saídas que chegam pelas notificações são o pagamento de algo que já está no app: a conta de luz, a fatura do cartão, a parcela do crediário ou do empréstimo. Até a v0.11, aprovar a saída criava uma **despesa solta**. Para não contar duas vezes, o dono tinha que ignorar a notificação e pagar a conta à mão. Além disso, ignorar não pedia confirmação e o que foi ignorado sumia da vista: ficava gravado, mas não havia onde ver.

## Decisão

### 1. "Foi para pagar uma conta" (item 4.1)
- O botão aparece em cada pré-registro de **saída** (despesa) no sino.
- `NotificacoesServico.contasEmAberto` lista:
  - as contas do mês e as atrasadas (A pagar);
  - as faturas de cartão em aberto;
  - as parcelas de crediário e de empréstimo recebido.

  Entra tudo que vence até 40 dias à frente.
- **Ordem da lista:**
  1. As de valor igual ao da notificação.
  2. As vencidas ou que vencem em até 7 dias.
  3. O resto.

  Dentro de cada grupo, vem primeiro o valor mais próximo e depois o vencimento mais cedo.
- `aprovarComoPagamento` usa o fluxo de pagamento que **já existe**:
  - conta fixa ou avulsa: `PagamentoServico.pagar` (uma despesa, ligada à conta);
  - fatura: `PagamentoCreditoServico.pagarFatura` (transferência);
  - parcela de crediário ou de empréstimo: `pagarParcela` (transferência).
- A conta de origem é a do banco da notificação. A data, a hora e o valor também são os da notificação. **Nunca se cria uma despesa solta a mais.**
- Se o valor for diferente do restante, valem as regras do pagamento: a tela pergunta o que é a diferença (parcial, desconto, juros, multa…), como na tela de pagar. Na fatura paga a menos, a diferença vira um abatimento, sem pergunta (regra 8.5).
- No fim, o pré-registro fica APROVADO, com o `movimentacaoId` da despesa ou da transferência. Isso é auditado.

### 2. Ignorar e histórico (item 4.2)
- Ignorar pede confirmação: "Ignorar esta notificação? Ela fica no histórico…". Ignorar **não apaga**: só marca IGNORADO, como já era.
- O botão "Histórico" no sino abre as notificações tratadas (aprovadas, ignoradas ou conciliadas) dos últimos 30 dias. Cinco aparecem logo e o resto fica em "Ver mais". Cada uma mostra:
  - o banco, o valor, o texto da notificação (tirado da chave que já era gravada) e a data e hora;
  - o que foi feito com ela.
- Uma ignorada tem "Trazer de volta": ela volta para as pendentes, e isso é auditado. Uma aprovada tem "Ver movimentação".
- Nada disso muda o banco. É uma consulta nova (`observarTratadas`) sobre a tabela `pre_registro`, que não é sincronizada.

### 3. Só na versão pessoal
- As telas ficam em `app/src/pessoal`. A versão play não tem o sino, então `verificarManifestoPlay` e `verificarClassesPlay` continuam passando.
- A lógica fica no `:nucleo` (como o resto do `NotificacoesServico`) e é testada lá.

## Testes
`NotificacoesPagarContaTest`:
- aprovar como pagamento de fatura gera uma transferência e deixa a fatura paga, sem despesa nova;
- aprovar como pagamento de conta fixa deixa a conta paga, com uma despesa só;
- um valor diferente pede a natureza da diferença;
- ignorar → histórico → trazer de volta, sem duplicar nada.

`SinoUiTest` testa o mesmo caminho na tela.
