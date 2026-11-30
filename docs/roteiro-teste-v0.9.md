# Roteiro de teste da v0.9 no celular (com uma cópia dos seus dados)

**Objetivo:** testar a v0.9 com os seus dados de verdade **sem tocar no app principal**, no **app de debug** ("NKote debug", `com.hkawzz.nkote.debug`, versão pessoal). Os problemas vão para [`registro-de-problemas-v0.9.md`](registro-de-problemas-v0.9.md).

> ⚠️ O backup tem os seus dados financeiros. Ele **não sai do celular**. Não mande prints com valores reais.

## O que você precisa
Na pasta local de APKs do computador: `nkote-v0.8.0-debug.apk` e `nkote-v0.9.0-debug.apk` (mesma chave de debug: um atualiza o outro).

## 1. Backup, restaurar no debug e atualizar
1. No **app principal**: Mais → Backup → **Fazer backup agora**.
2. Instale `nkote-v0.8.0-debug.apk` (Mais → Sobre: `0.8.0-debug`). Restaure o backup. Confira contas e saldos.
3. Instale `nkote-v0.9.0-debug.apk` **por cima** (o banco migra até a versão 10, com os seus dados). Mais → Sobre: `0.9.0-debug`.
4. Confira: saldos de todas as contas, cartões, empréstimos e A pagar **iguais**; o total de **cada caixinha igual**. Anote quantas caixinhas mostram "Sem origem definida".

## 2. Início
- [ ] Sem os blocos Cartões e Caixinhas.
- [ ] Com 1 conta: largura toda; 2: metade cada; 3: 2 + 1 inteira; 5 (em "Ver todas"): 2 + 2 + 1 inteira.
- [ ] Benefícios: 1 inteiro; 2 meio a meio; 3 um terço; 4 = 3 + 1 inteiro; 5 = 3 + 2.
- [ ] **Editar ordem** (em Minhas contas): arraste ou use as setas, **Salvar ordem** → a nova ordem vale na Início e nas listas de contas.

## 3. Atrasos (vire o mês na data do celular)
- [ ] Ajuste a data do celular para depois do vencimento de algumas contas. A pagar → seção **Atrasadas** no topo, da mais antiga para a mais nova, com "Atrasada" em vermelho e "venceu há X dias" ("venceu ontem").
- [ ] Uma conta que vence **hoje** continua "Pendente".
- [ ] Volte a data do celular ao normal depois.

## 4. Conta fixa já vencida
- [ ] Mais → Contas fixas → nova (ou edite uma) → "Já tenho uma conta deste tipo vencida e não paga", data no passado → ela aparece na hora em A pagar → Atrasadas.
- [ ] Lançar ou preparar aquele mês **não** duplica.

## 5. Compra anterior com parcela paga com juros
- [ ] Nova compra anterior ao app (valores pequenos), com parcelas já pagas; em "Parcelas pagas com valor maior", informe uma com valor maior, a data do pagamento e "Juros".
- [ ] Análises do mês do pagamento → **Encargos financeiros** com a diferença; o devido do cartão é o mesmo.
- [ ] Na parcela paga: **Corrigir valor pago** → troca o encargo (não soma).

## 6. Filtros (Movimentações)
- [ ] **Data** (um dia e um intervalo) e **Categorias** (duas) juntas, com tipo e conta → aparece o total do resultado (entradas e despesas); **Limpar** volta tudo.

## 7. Caixinha com partes
- [ ] Guarde de duas contas → a caixinha mostra as duas partes.
- [ ] **Entre partes** (ex.: do Dinheiro para o Banco) → o total e as contas não mudam.
- [ ] **Retirar** parcial de uma parte → o destino sugerido é a conta da parte.

## 8. Notificações dos bancos (só nesta versão)
- [ ] Mais → **Notificações dos bancos** → "Abrir Acesso a notificações" → libere o **NKote debug**. Libere também da economia de bateria (Samsung).
- [ ] Ligue o Mercado Pago e o Bradesco, escolha a conta de cada um e escreva o seu nome como aparece nos bancos.
- [ ] Mande um **Pix de R$ 0,01 do Bradesco para o Mercado Pago** → o sino mostra **uma** transferência Bradesco → Mercado Pago. Aprove → os saldos mudam só agora; entradas e despesas não mudam.
- [ ] Receba um Pix de alguém → pré-registro de entrada; aprove ou ignore.
- [ ] Depois de alguns dias de uso: Mais → Notificações dos bancos → **Não reconhecidas** → copie os textos e mande ao analista (sem valores reais, se preferir).

## Quando estiver tudo certo
1. No app principal: backup novo, guardado fora do celular.
2. Instale `nkote-v0.9.0.apk` (da Release) por cima do NKote principal.
