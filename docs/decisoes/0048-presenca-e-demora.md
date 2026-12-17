# 0048. A demora do celular para o PC e a presença de cada aparelho (v0.13, PC 0.5.0)

Data: 17/12/2026 · Situação: aceita

## O que foi medido (17/12, só leitura do `registro.log` do PC e dos horários dos lotes)
- **Com os dois abertos, chega rápido:** de 3 a 60 segundos entre o celular gravar o lote e o PC aplicar.
- **A demora real foi o PC fechado:** o NKote do PC ficou fechado de 14/12 21:30 a 17/12 19:09; os lotes 47 a 60 só entraram quando ele abriu.
- **17/12, 19:24 a 19:38:** o dono tocou em atualizar umas 25 vezes e nada chegou porque o celular não gravou nenhum lote nesse intervalo (era a troca para o pessoal assinado: restaurar desliga a sincronização). A base nova só saiu às 19:40.
- Defeito pequeno: as atualizações pelo botão apareciam no registro como "(a cada minuto)".

## Decisão
1. **PC** (repositório do PC, ADR 0009 de lá): vigia a pasta dos lotes e sincroniza assim que um arquivo do outro aparelho aparece, com o minuto como reserva; opção "Abrir com o Windows (minimizado na bandeja)"; o rótulo certo para cada origem no registro.
2. **Presença** (`:nucleo`, os dois aparelhos): cada aparelho grava, na **própria** pasta de lotes, `lotes/<aparelho>/presenca.json`:
   - último contato, último lote enviado, até que lote de cada outro aparelho já aplicou, versão do esquema e a base;
   - gravada depois dos lotes, só com a sincronização OK; se só ela falhar, a sincronização valeu;
   - regravada quando algo muda (lote enviado ou aplicado) ou, sem nada novo, **no máximo a cada 10 minutos**, para não ocupar o Drive a cada minuto. O "último contato" tem essa precisão;
   - no PC, `.tmp` e renomeado (como os lotes). No celular, o seletor do Android não renomeia por cima de um arquivo que existe, então o arquivo é **regravado no lugar** (é do próprio aparelho, como o lote pendente da ADR 0043). Quem lê ignora uma presença ilegível ou de outra base;
   - o nome não é `lote-N.json`, então nunca é lido como lote (teste).
3. Quem lê guarda as presenças dos outros num arquivo do aparelho (`ArquivoDePresencas`; não vai para a pasta comum nem para o backup). O selo dos dois lê dali, mesmo depois de reabrir o app.
4. **Celular:** gravar o lote na hora, ao lançar, continua como está; o erro de gravação aparece no selo da Início.

## O selo
- **Celular (pessoal), Início:** "Sincronizado · 19:40"; "Enviado · o PC ainda não buscou" (o lote foi gravado, mas a presença do PC mostra que ele não o aplicou); "PC sem buscar desde 14/12 21:30" (amarelo, presença com mais de 24 h); "Pausado: atualize o NKote do PC"; "Não sincronizou · última vez HH:MM" (amarelo).
- **PC:** "Celular sem enviar desde …" quando a presença do celular tem mais de 24 h, e na dica "Último recebido do celular: lote N, dd/MM HH:mm".
- Na versão do GitHub e na Play nada disso existe (`verificarClassesPlay`).

## Consequências
- O esquema do banco não muda.
- Testes: `LigarEmQualquerOrdemTest` (presença gravada na própria pasta, lida pelo outro, não regravada sem mudança, nunca tratada como lote) e os testes do selo nos dois aparelhos.
