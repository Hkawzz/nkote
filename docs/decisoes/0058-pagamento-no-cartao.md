# 0058 — Pagamento no cartão: compras de várias faturas e valor diferente do esperado

Data: 28/12/2026 · Versão: v1.0.0 (itens 11 e 12 do briefing) · Muda a decisão 7 da [0015](0015-fatura-e-pagamento-de-credito.md)

## Contexto

O dono pagou de uma vez duas parcelas de faturas diferentes e não conseguiu lançar: "Escolher compras"
só aceitava a fatura aberta. E pagar menos no cartão era sempre parcial, sem dizer o porquê, ao
contrário dos empréstimos e do crediário.

## Decisão

1. **`pagarCompras` aceita compras de qualquer fatura em aberto do mesmo cartão.** Continua sendo **uma
   transferência só**, ligada a cada parcela. "Desfazer" desfaz tudo, e as telas dizem isso.
2. **A trava dos abatimentos gerais é conferida fatura por fatura**, e a mensagem diz o mês. Se uma
   falhar, nada é gravado.
3. **Valor diferente do esperado: o app pergunta**, sem nada marcado, como nos empréstimos. Menor:
   parcial, desconto ou outro abatimento. Maior: juros, multa, tarifa, IOF ou outro acréscimo.
4. **"Um valor"**: parcial continua sendo abatimento geral; desconto ou outro abatimento **quita** a
   fatura aberta e as anteriores em aberto.
5. **"Escolher compras"**: a diferença é dividida na proporção do restante de cada compra, a última fecha
   os centavos, e o dono pode corrigir cada uma (a soma tem de bater com o valor pago). Parcial deixa o
   resto na própria compra. Toda compra marcada recebe pelo menos R$ 0,01.
6. **As contas do desconto são as do crediário** ([0025](0025-juros-do-parcelamento.md)), no mesmo código
   (`aplicarPlano`): consome primeiro os juros do parcelamento, e só o que passar vira AJUSTE positivo no
   cartão. Nunca é receita, e entra em "Descontos obtidos".
7. **O desconto é dividido por compra também em "Um valor".** Assim, pagar a fatura por um valor ou
   marcando todas as compras dela dá o mesmo resultado. Consequência: numa fatura que mistura compras com
   e sem juros, cada compra consome só os próprios juros.
8. **Compatibilidade:** `pagarFatura` com valor menor e **sem** classificação continua parcial. Quem obriga
   a responder é a tela.
9. **A notificação "Foi para pagar uma conta"** faz a mesma pergunta na fatura. Ela compara com o total até
   aquela fatura, porque o pagamento cobre antes as anteriores em aberto.

A regra fica no `:nucleo` (`PagamentoDeCompras`), e a tela mostra o mesmo plano que o serviço grava. O
banco não muda (versão 12).

## Correção junto

Numa fatura com abatimento geral, pagar uma compra sem juros podia deixar na fatura menos do que os juros
ainda a pagar, e a conta "Devido = restante − juros a pagar" deixava de fechar. Agora os juros que não
cabem mais na fatura viram despesa no mesmo pagamento (e saem junto no "Desfazer").

## Fora desta versão

Um lançamento só para parcelas de cartões diferentes, ou para várias parcelas de crediário. As telas do PC
vêm no bloco dos cartões do PC, com o mesmo `:nucleo`, antes de a v1.0.0 sair.
