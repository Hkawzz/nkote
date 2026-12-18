# 0055 — Boas-vindas e "Novidades da versão"

Data: 18/12/2026 · Versão: v0.13.0 (item 10) · Junto com o PC 0.5.0 (ADR 0011 do PC)

## Contexto

Quem instala o NKote cai direto no Início vazio, sem saber por onde começar. Quem atualiza não fica
sabendo o que mudou, a não ser que abra o "Registro de alterações" (que é outra coisa: o histórico
do que foi lançado). O CHANGELOG.md já tem, a cada versão, o que mudou em português simples, mas
mistura o que é só da versão pessoal.

## Decisão

- **Boas-vindas** (`PrimeiroUsoTela`): 4 telas (o que é o NKote, comece pelas contas, contas/cartões/
  caixinhas, guarde um backup), com "Pular", "Próximo", "Começar" e "Já tenho um backup" (abre Mais →
  Backup). Aparecem só num app **sem contas** que nunca as mostrou. Quem atualiza nunca vê.
- **Novidades** (`NovidadesFolha`): uma folha com a seção da versão instalada do CHANGELOG.md.
  Aparece uma vez por versão ao abrir o app (não depois das boas-vindas) e fica em Mais → Sobre →
  "Novidades desta versão". Nada aparece durante uma simulação.
- **De onde vem o texto:** a tarefa `gerarNovidades` do build copia só a seção `## [versão]` do
  CHANGELOG.md para `assets/novidades.md` (num build de desenvolvimento, a primeira seção). O app lê
  com `LeitorDeNovidades` (no `:nucleo`, o PC usa o mesmo).
- **Cada versão vê só o que é dela:** item, subitem ou aviso que começa com "Só na versão pessoal",
  "Só na versão do GitHub", "Só na versão da Play" (ou "Só na versão da demonstração", no PC) aparece só
  nessa versão. Sem marca, aparece em todas. A versão do GitHub e a da Play nunca mostram o que é da
  sincronização ou do PC (teste com o CHANGELOG de verdade).
- **O que foi visto** fica nas preferências do aparelho (`abertura`): não é dado financeiro, não vai
  no backup e não sincroniza. A decisão é a função pura `decidirAbertura` (testada).

## Consequências

- Cada versão nova precisa da sua seção no CHANGELOG.md antes da tag, com as marcas certas.
  Esquecer a marca mostra aos amigos um item da versão pessoal: o teste da 0.13.0 cobre esta versão,
  e a revisão do CHANGELOG cobre as próximas.
- As boas-vindas são texto fixo; mudar o app pode pedir revisar as 4 telas.