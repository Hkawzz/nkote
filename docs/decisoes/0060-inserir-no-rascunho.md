# 0060. Inserir no rascunho onde a tela está (v1.0.0)

Data: 29/12/2026 · Situação: aceita

## Contexto
Ao inserir um número do app num rascunho, ele aparecia longe ou cortado, e era preciso tirar o zoom e arrastar. Os testes escritos antes do conserto mostraram duas causas:
- **PC:** rolar a lista de números com a roda do mouse movia também a folha que estava atrás.
- **Celular e PC:** cada número novo entrava um pouco deslocado do anterior, e esse deslocamento crescia com o zoom. A 150%, o quinto número já saía da tela do celular.

## Decisão
- **Uma regra só, no `:nucleo`** (`lugarParaInserir`), usada pelos dois. O item novo entra sempre dentro do que está à vista:
  1. logo abaixo do item selecionado, se ele está à vista (ou ao lado, se embaixo não cabe);
  2. senão, no lugar livre mais perto do meio;
  3. com a vista cheia, no meio, um pouco deslocado.
- Inserir nunca muda a posição nem o zoom da folha.
- No PC, com a lista aberta, o mouse é só dela. Também dá para **arrastar** um número da lista para o lugar.

## Consequências
- Com zoom muito alto, em que o cartão é maior que a tela, ele entra com o começo à vista.
- O formato do rascunho não mudou.
- Testes: `LugarParaInserirTest` (`:nucleo`) e `InserirNoRascunhoTest` (um em cada aparelho).
