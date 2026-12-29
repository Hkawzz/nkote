# 0057 — Paridade celular × PC

Data: 18/12/2026 · Versão: v1.0.0 (item 10) · Junto com o PC 1.0.0 (ADR 0013 do PC)

## Contexto

Até a v0.13, o PC foi ganhando funções aos poucos, e cada versão do celular deixava algumas de
fora: pagar parcela de empréstimo, rendimento das caixinhas, pagar só algumas compras da fatura,
simulação. A comparação de 18/12 (celular v0.13.0 × PC 0.5.0) achou essas faltas tela por tela. O
dono decidiu que os dois devem ter as mesmas funções; só muda que um é para celular e o outro para
PC.

## Decisão

A regra entra, com o mesmo texto, no `CLAUDE.md` dos dois repositórios:

> **Paridade celular × PC.** Toda função nova ou mudada no celular entra no PC na mesma versão, e
> vice-versa, chamando o mesmo serviço do `:nucleo`, com os mesmos textos, campos, validações e
> "Desfazer". Ficam de fora só as coisas do aparelho: no celular, notificações dos bancos e
> pré-registros, otimização de bateria e gestos de toque; no PC, exportar CSV, bandeja do Windows,
> vigia da pasta e atalhos de teclado. O relato de cada versão traz a tabela "celular × PC" (cada
> função: tem nos dois? sim / não / do aparelho). Se uma função não couber num dos dois nesta
> versão, o relato diz qual e por quê.

## Consequências

- Cada versão custa mais (as telas são feitas duas vezes), mas a regra continua sendo uma só, no
  `:nucleo`.
- O RELATORIO.md do celular e o ESTADO.md do PC passam a trazer a tabela "celular × PC".
- A v1.0.0 é a primeira com a regra: leva ao PC o que faltava (itens 1 a 8 do briefing).
