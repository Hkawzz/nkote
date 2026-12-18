# 0053 — Rascunhos no celular

Data: 17/12/2026 · Versão: v0.13.0 (item 8) · Junto com o PC 0.5.0

## Contexto

Os Rascunhos existiam só no PC (ADR 0006 do PC, 0.3.0): uma folha para desenhar, escrever, pôr
números do app e fazer contas nas caixas de texto. O dono quer o mesmo no celular, no mesmo formato,
e quer que os rascunhos do celular não se percam (backup).

## Decisão

1. **O formato, a calculadora e os "números do app" foram para o `:nucleo`**
   (`com.hkawzz.nkote.rascunhos` e `com.hkawzz.nkote.apagar`). O PC passou a usar os do núcleo; o
   formato do arquivo não mudou (`versao = 1`), então os rascunhos que já existem no PC abrem iguais.
   - `NumerosDoApp.lista(visoes, hoje)` devolve só dados (chave, grupo, rótulo, valor, um símbolo e um
     tom). Cada app escolhe o ícone e a cor (no PC, `NumerosNaTela.kt`; no celular, em
     `RascunhosTelas.kt`). As chaves são as mesmas do PC 0.3/0.4.
   - `montarAPagar` (os quadros de A pagar) foi junto, porque os números de "A pagar do mês" saem dele.
2. **No celular**: Mais → Rascunhos (lista) e o rascunho aberto.
   - **Toque**: um dedo usa a ferramenta escolhida (caneta, marca-texto, borracha, texto, seta, selecionar);
     **dois dedos** movem a folha e dão zoom de **25% a 400%** (o traço que tinha começado é deixado de lado).
   - **Caneta (stylus)**: desenha como o dedo; a ponta de borracha apaga; durante um traço da caneta, os outros
     toques (a mão apoiada) são ignorados. Se a mão encosta antes da caneta, vale como um dedo.
   - As posições da folha são em dp: o mesmo rascunho tem o mesmo tamanho no PC (1 px = 1 dp) e no celular.
   - Texto: um toque cria a caixa; uma linha com conta ganha o botão "= resultado" (a mesma
     `Calculadora` do PC, em BigDecimal). "Inserir número" (Σ) põe um cartão que se atualiza, ou o valor
     como texto se uma caixa está aberta. Cartão selecionado: "Fixar este valor" / "Voltar a atualizar sozinho".
   - Desfazer e refazer de cada gesto, como no PC (`EditorDeRascunho`, copiado do PC: depende do estado do Compose).
   - **Salvamento automático** 1 s depois de parar, ao sair da tela e ao ir para segundo plano, com as
     3 versões anteriores (`.bak1` a `.bak3`). Excluir manda para `excluidos/` e oferece "Desfazer" na barra padrão (ADR 0052).
   - Pasta: `files/rascunhos` (interna do app).
3. **Backup**: o backup do dono (automático, "Fazer backup" e o backup antes de ligar a sincronização)
   leva os rascunhos em `rascunhos/<id>.json` dentro do `.nkote`, e o manifesto ganha `rascunhos` (quantos).
   O formato do arquivo e o banco **não mudam** (banco continua na 12): um NKote antigo ignora essas
   entradas. Restaurar grava cada rascunho como uma edição (o daqui com o mesmo id fica em `.bak1`);
   nomes com pastas ou `..` e formatos mais novos são deixados de fora.
   - As cópias de segurança automáticas, a base da sincronização e a cópia para o PC **não** levam rascunhos.
4. **Simulação**: os rascunhos ficam fora (a tela avisa); a simulação mexe só nos números.
5. **Nada daqui toca no dinheiro**: sem banco, sem auditoria, sem sincronização. Os rascunhos do PC e
   os do celular são separados (não se sincronizam nesta versão).

## Consequências

- O APK não ganhou o pacote de ícones "extended": os 11 desenhos das ferramentas estão em
  `IconesDosRascunhos.kt` (como em IconesNk, ADR 0018).
- O menu Mais passou a rolar (com Rascunhos e Simular ele passa da altura de um celular pequeno).
- Testes: `RascunhosNoBackupTest` (núcleo: backup, restaurar, nomes estranhos, números com as chaves
  do PC) e `RascunhosUiTest` (um dedo desenha, pinça dá zoom, conta "10 + 5 = 15,00", cartão de
  número, salvamento, excluir e desfazer). Os testes do PC (`RascunhosTest`, `CalculadoraTest`,
  `NumerosDoAppTest`, `DemonstracaoTest`, `DemoNaTelaTest`) passam com o código vindo do núcleo.
- Sincronizar rascunhos entre o PC e o celular fica para depois (precisa de regra de conflito própria).
