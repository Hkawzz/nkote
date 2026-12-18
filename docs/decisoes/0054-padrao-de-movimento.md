# 0054 — Um padrão de movimento

Data: 18/12/2026 · Versão: v0.13.0 (item 9)

## Contexto

As animações do app foram entrando aos poucos, cada uma com a sua duração: 150 ms para trocar de aba,
220 ms para abrir uma tela, algumas seções abriam sem animação (ex.: "Pagas (N)" no cartão). O
Android 14 em diante tem o "voltar preditivo" (a tela de trás aparece enquanto o dedo arrasta), e
quem liga "Remover animações" nas configurações de acessibilidade espera que nada se mexa.

## Decisão

- **`Movimento`** (`ui/theme/Movimento.kt`): três durações, todas entre 150 e 300 ms.
  - `CURTA` (150 ms): trocar de aba, sair de uma tela, fechar uma seção.
  - `MEDIA` (220 ms): abrir uma tela, abrir uma seção.
  - `LONGA` (300 ms): o que ocupa a tela toda (as boas-vindas).
- Curvas do Material 3: entrar desacelera (`ENTRADA`), sair acelera (`SAIDA`), mudar de lugar usa `PADRAO`.
  `Movimento.spec` recusa uma duração fora de 150–300 ms (teste `o padrao de movimento fica entre 150 e 300 ms`).
- **Telas:** abrir = a nova entra da direita (1/5 da largura) e a de trás recua um pouco para a esquerda
  e some em 150 ms. Voltar = o caminho inverso, que é o que o voltar preditivo desenha enquanto o dedo
  arrasta. `android:enableOnBackInvokedCallback="true"` no manifesto liga o voltar preditivo.
- **"Remover animações":** o tema lê `Settings.Global.ANIMATOR_DURATION_SCALE` (e de novo ao voltar
  para o app) e expõe `LocalAnimacoesReduzidas`. Com 0, as transições viram `None` e as animações, `snap`.
- **Seções:** "Pagas (N)" nos cartões abre e fecha com `Movimento.expandir/recolher`; as caixinhas
  encerradas entram com `animateItem`; a grade de contas do Início usa a duração média.

## Antes e depois

`0054-movimento-antes-depois.png`: abrir "Contas e carteiras" a partir de Mais, quadro a quadro
(0, 50, 100, 150, 200 e 300 ms; `AnimacoesTest`). Antes, aos 100 ms a tela nova ainda deslizava;
depois, ela está no lugar aos 100 ms e a de trás já saiu. Com "Remover animações", a tela nova está
inteira no primeiro quadro (`AberturaUiTest`).

## Consequências

- Animação nova usa `Movimento` (ou `movimento(ms)` dentro de um composable), nunca um número solto.
- O voltar preditivo só aparece no Android 14+ com a opção de desenvolvedor ou no Android 15+; nos
  outros, o voltar continua igual.