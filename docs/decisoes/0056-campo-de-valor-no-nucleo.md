# 0056 — Campo de valor "igual aos bancos", com a regra no `:nucleo`

Data: 18/12/2026 · Versão: v1.0.0 (item 5) · Junto com o PC 1.0.0 (ADR 0012 do PC)

## Contexto

No celular, o `CampoDinheiro` já preenchia o valor da direita, como os apps de banco: digitar 1, 2,
3, 4 mostra 0,01 → 0,12 → 1,23 → 12,34, sem digitar vírgula. A regra estava dentro do componente de
tela. O PC usava texto livre: era preciso digitar a vírgula, e o dono pediu o mesmo comportamento
do celular em todos os campos de valor.

O componente de tela não pode ir para o `:nucleo` (o núcleo não tem Compose), e o PC tem uma cópia
própria do visual (ADR 0001 do PC). Copiar a regra para o PC seria ter duas regras que podem se
separar.

## Decisão

- A regra vai para o `:nucleo`: `DigitacaoDeValor.aplicar(exibido, novo)` devolve os centavos
  depois de uma tecla, de apagar ou de colar (ou `null` para recusar).
  - Cada dígito entra pela direita; vírgula, ponto e letras digitados não mudam nada.
  - Backspace tira o último dígito.
  - Colar um valor escrito troca o valor inteiro: "1.234,56", "1234,56", "R$ 1.234,56" e também
    "1234.56" ou "1,234.56" (o ponto decimal de planilhas e sites).
  - Um valor colado negativo volta negativo; quem chama decide se o campo aceita o sinal.
  - O limite continua `Dinheiro.LIMITE_CENTAVOS` (R$ 999.999.999,99). Um valor colado acima dele, ou
    com 3 casas, é recusado em vez de virar dígitos soltos.
- O `CampoDinheiro` do celular e o `CampoDinheiroPc` usam essa mesma função. Os dois continuam
  entregando o texto formatado ("1.234,56", ou "-1.234,56"), e os formulários continuam lendo com
  `Dinheiro.ler`: nenhum formulário muda.
- O botão "+/−" fica nos mesmos campos dos dois (saldo inicial, saldo real e diferença do ajuste).
  No PC, a tecla "-" também troca o sinal, como atalho de teclado (ADR 0057).

## Consequências

- Os dois aparelhos digitam valores do mesmo jeito, e uma correção na regra vale para os dois.
- No celular, a digitação não muda; ganha só o colar de um valor escrito, que antes juntava os
  dígitos colados aos que já estavam no campo.
- Testes: `DigitacaoDeValorTest` (`:nucleo`: dígitos, apagar, colar, sinal e limite) e
  `CampoDeValorPcTest` (PC, teclado de verdade).
