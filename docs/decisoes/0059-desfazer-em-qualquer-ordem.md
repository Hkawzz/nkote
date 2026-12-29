# 0059 — Desfazer pagamentos em qualquer ordem

Data: 29/12/2026 · Versão: v1.0.0 · Completa a [0025](0025-juros-do-parcelamento.md) e a [0058](0058-pagamento-no-cartao.md)

## Contexto

Desfazer um pagamento de cartão ou crediário com juros de parcelamento, quando já havia outro mais novo,
podia deixar o devido diferente das faturas. Eram dois defeitos, os dois desde a v0.6:

1. **Os juros sumiam.** Fatura com duas compras de R$ 100,00, uma delas com R$ 10,00 de juros. Um pagamento
   parcial de R$ 50,00 leva R$ 2,50 dos juros. Depois a compra com juros é paga inteira. Ao desfazer o
   parcial, os R$ 2,50 saíam junto, embora a compra continuasse paga: devido de R$ 97,50, fatura de R$ 100,00.
2. **Os juros descontados voltavam.** Parcial de uma parcela e depois desconto que a quita (ele consome
   juros). Ao desfazer o parcial, o app mostrava de novo, como "juros a pagar", os que o desconto já tinha
   consumido. Aqui **os dados estavam certos**; o cálculo da tela é que esquecia o desconto.

## Decisão

1. **Os juros de uma parcela que continua paga por outro pagamento passam para ele**, em vez de sumir. O
   Desfazer exclui a despesa antiga, como sempre, e lança a parte que falta na data do pagamento que ficou
   com ela. Quando esse for desfeito, os juros saem junto (ou passam adiante, se ainda houver outro).
2. **Quem fica com eles:** o último pagamento da própria parcela. Sem nenhum, o último da fatura.
3. **Só passa o que não cabe mais.** Se a parcela voltou a ficar em aberto, os juros dela voltam a ser
   "juros a pagar", como antes.
4. **O cálculo dos juros a pagar desconta os que o desconto consumiu.** Eles são a parte do abatimento sem
   movimentação, então não é preciso gravar nada novo.
5. **Diferenças antigas não são corrigidas caladas.** O Desfazer só cuida dos juros que ele mesmo soltaria.
6. **A parcela quitada antes do app fica de fora.** Os juros dela foram pagos antes e, por regra, não são
   despesa aqui. Sem esta exceção, eles pareciam "sem lugar", e o Desfazer podia dar a ela os juros de outra
   compra da mesma fatura (achado logo depois da primeira versão desta correção, antes de publicar).

O banco não muda (versão 12).

## Por que não só mostrar os juros soltos como "a pagar"

Seria mais simples (nada a gravar), mas a fatura cobraria juros de uma compra já paga, e eles acabariam na
compra errada.

## Empréstimos

Não tinham o defeito. No recebido, os juros entram na contratação. No concedido, cada recebimento guarda os
juros que ele mesmo reconheceu, então tirar um não mexe nos outros. O teste embaralhado cobre os dois.

## Como achar dados que a versão antiga deixou errados

O defeito 1 pode ter deixado. A tela do cartão ou do crediário já mostra o aviso **"O devido não bate com as
parcelas"**. Em versões anteriores a esta, o aviso também aparecia, sem haver dado errado, no defeito 2;
a partir desta, só aparece quando há mesmo uma diferença. `VisaoCredito.jurosSemLugar` diz a fatura, a compra
e o valor. Outra origem possível, já corrigida na 0058: pagar compras escolhidas numa fatura com abatimento
geral.

O acerto é pelo próprio app: desfazer o pagamento da compra apontada e pagar de novo.
