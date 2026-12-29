# 0026 — Preparar próximo mês

**Estado:** aceita (briefing da v0.6, requisitos do planejamento inicial) · v0.6 · **revista na v1.0.0** (ver o fim)

## Decisão
- Um assistente em 4 passos (contas fixas, parcelas previstas, pendências atrasadas, revisão). Nada é gravado antes da confirmação; a confirmação grava tudo numa transação, num grupo do Registro de alterações.
- **Contas fixas:** reusa o lançamento da v0.3 (`lancarFixas`), que já impede duplicar, agora com o valor de cada uma editável. Valor sugerido: o da obrigação do mês anterior daquela conta fixa; sem ela, o valor padrão.
- **"Levar" uma pendência** não muda a regra da ADR 0013 (a pendência continua no mês original): é uma **marcação** (`pendencia_levada`) que faz ela aparecer **também** na lista do mês novo, com o mesmo vencimento, valor e mês de referência, e continuar "atrasada". As faturas de cartão nunca entram nessa lista (regra 6B.4).
- **Sugestão na virada:** em A pagar, um card "Preparar [mês]" aparece quando o mês escolhido ainda tem contas fixas a lançar ou pendências de meses anteriores.
- Rodar de novo não duplica: contas fixas já lançadas e pendências já levadas não aparecem.

## Revisão na v1.0.0
**Contexto.** Vendo fevereiro em dezembro, uma conta de janeiro ainda não vencida aparecia como pendência atrasada no Preparar ("venceu 10/01/2027") e, depois de levada, em "Deste mês". Havia também dois botões para lançar contas fixas.

**Decisão.** Substitui, acima, "Levar uma pendência" e "Sugestão na virada".
- **Um botão só, "Preparar [mês]".** "Lançar contas fixas" saiu: o passo 1 já deixa escolher e mudar o valor. O card de sugestão virou o destaque do próprio botão na virada do mês.
- **Ninguém leva mais nada.** O que falta de antes já aparece sozinho, em seções pela situação real: atrasadas, vencem antes do mês e sem vencimento. O passo 3 só confere.
- **As marcações antigas ficam.** `pendencia_levada` não é apagada nem alterada (o banco continua na versão 12, e backups antigos restauram igual). Ela só deixou de mudar a seção da conta.
- **Uma lista só no `:nucleo`** (`montarAPagar`, `faltaDeAntes` e `revisao`), usada pela tela A pagar e pelo Preparar, no celular e no PC. Por isso o total da revisão é sempre o "Falta pagar".
- **O mês da conta decide a seção, e a data de hoje decide se atrasou.** Uma conta de janeiro com vencimento em fevereiro fica em "De meses anteriores, a vencer", com a data dela à vista. O título não cita o mês visto justamente porque a conta pode vencer nele.

**Consequências.**
- Faturas e parcelas de meses anteriores ainda não vencidas também vão para "De meses anteriores, a vencer", com o mês delas.
- Uma conta levada e depois paga aparece como paga só no mês dela.
- `PrepararMesServico` ainda aceita pendências, para os testes e backups antigos; as telas mandam a lista vazia.
