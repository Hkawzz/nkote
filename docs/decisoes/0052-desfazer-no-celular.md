# 0052. "Desfazer" no celular (v0.13)

Data: 17/12/2026 · Situação: aceita

## Contexto
O PC (0.4/0.5) mostra, depois de salvar, uma barra com o que foi feito e "Desfazer" por 8 segundos. No celular, desfazer exigia achar o registro e excluir ou editar de volta. Item 7 do briefing da v1.0.

## Decisão
- `Desfazedor`, no `AppContainer`, guarda a última ação que pode ser desfeita. A barra (`BarraDeDesfazer`) fica no Scaffold de fora do app, então continua aparecendo depois que o formulário fecha. É uma snackbar do Material com "Desfazer" e o X, por 8 segundos. Uma ação nova substitui a anterior.
- **As mesmas ações do PC, pelos mesmos serviços** (passam pelas regras e ficam na auditoria):

  | O que foi feito | O que "Desfazer" faz |
  |---|---|
  | Movimentação lançada | exclui |
  | Movimentação editada | volta o que era |
  | Movimentação excluída | traz de volta |
  | Conta, cartão ou crediário criado | exclui (ou arquiva, se já tem algo) |
  | Conta editada | volta o que era |
  | Ordem das contas | volta a ordem |
  | Categoria criada | arquiva |
  | Categoria editada | volta nome e aparência |
  | Conta a pagar avulsa criada | exclui |
  | Conta a pagar editada | volta o que era |
  | Conta fixa criada (sem vencida lançada) | arquiva |
  | Pagamento | exclui o pagamento |
  | Parcela, fatura, compras da fatura, parcela de empréstimo paga ou recebida | desfaz o pagamento |
  | Compra registrada | exclui |
  | Empréstimo registrado | exclui |
  | Caixinha criada | exclui |
  | Caixinha editada | volta o que era |
  | Guardar e retirar | desfaz |

- **Sem "Desfazer", como no PC:** excluir conta a pagar, e criar conta fixa junto com uma vencida (são dois registros).
- **Um erro corrigido no caminho:** o efeito da barra não pode reiniciar quando a oferta é limpa. Senão, tocar "Desfazer" cancelava o próprio desfazer, como o teste mostrou. Ele roda num efeito só e não pode ser cancelado.
- **PC:** os formulários novos da 0.5.0 já tinham a barra de 8 segundos com as mesmas ações. Nada mudou lá.

## Consequências
- Testes em `DesfazerTest` (4): lançar e desfazer pelo formulário; editar e desfazer volta o valor; a barra, o toque e "Desfeito"; a oferta some em 8 s. A captura é `v13-desfazer.png`.
