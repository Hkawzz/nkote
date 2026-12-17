# 0047. Ligar a sincronização em qualquer ordem, com conflito de 3 escolhas (v0.13, PC 0.5.0)

Data: 17/12/2026 · Situação: aceita

## Contexto
Até a v0.12, o PC **nascia da base do celular**: só o celular publicava `base/`, o PC sem base era só leitura e não cadastrava nada. O dono quer o contrário: o PC funciona sozinho desde o começo, o celular também, e ele liga os dois quando quiser, em qualquer ordem. Se os dois já tiverem dados, o app mostra o conflito e ele escolhe, como a nuvem da Steam. **Não existe "juntar os dois"** (decisão do dono, 17/12).

## Decisão

### A tabela de ligar (`Sincronizador.avaliarAoLigar`, no `:nucleo`)
| Este aparelho | Pasta | O que faz |
|---|---|---|
| qualquer | vazia | publica a base deste aparelho (`ligar`, motivo `ligar`) |
| sem dados | tem base | importa a base e os lotes, sem perguntar (`AoLigar.Importar`) |
| com dados iguais aos da pasta | tem base | só entra, sem importar (`AoLigar.JaIguais`; ex.: desligou e ligou de novo) |
| com dados diferentes | tem base | tela de conflito (`AoLigar.Conflito`) |

- **"Sem dados"** (`ConteudoDoBanco.temDados`): nenhuma linha, nem excluída, nas 13 tabelas sincronizadas que não são categoria, e nenhuma categoria além das que o próprio app cria ao abrir (as sugeridas e as do sistema). Uma categoria criada pelo dono já conta. Na dúvida conta como "com dados": o pior caso vira uma pergunta, nunca uma perda.
- **O outro lado** é montado numa **cópia temporária** (banco na memória): a base mais nova da pasta restaurada e os lotes dela aplicados, por uma `PastaSomenteLeitura` (gravar lança erro). Assim o quadro do conflito mostra o que o outro aparelho tem *agora*, não só a base. Avaliar não grava nada, nem aqui nem na pasta (teste).
- **Base chegando:** se `base/` tem uma ficha ou um `.nkote`, mas nenhuma base inteira, avaliar recusa com "A base da pasta ainda não chegou inteira" (`BaseIncompleta`). Tratar isso como pasta vazia criaria duas bases concorrentes.
- Base de um NKote mais novo: recusa com a mensagem de atualizar.

### Tela de conflito (nos dois aparelhos)
- Dois quadros, este aparelho e o outro, cada um com a última alteração (maior `atualizadoEm`), o número de movimentações, o saldo total da Início e o aparelho (o autor do lote mais novo da base, ou o autor da base).
- Três escolhas e "Cancelar" (não liga nada):
  - **Ficar com os deste aparelho:** este publica uma base nova (motivo `escolha`). O outro vê a faixa e recomeça quando o dono confirmar.
  - **Ficar com os do outro:** este importa a base e os lotes da pasta.
  - **Começar do zero nos dois:** este zera (`BackupServico.zerar`), recria o padrão e publica uma base vazia (motivo `zero`). O outro mostra "O outro aparelho começou do zero" e só recomeça quando o dono confirmar ali também.
- **Antes de qualquer escolha,** o aparelho que vai perder os dados guarda um `.nkote` completo deles (`antes-da-escolha-<data>.nkote`, ao lado dos backups automáticos) e o banco antigo é guardado:
  - **PC:** renomeado para `nkote-antigo-<data>.db`, como já era ao recomeçar com uma base nova.
  - **Celular:** o banco do Room não pode ser renomeado com o app aberto, então o arquivo é **copiado** (depois de um checkpoint do WAL) para `bancos-antigos/nkote-antigo-<data>.db`, e os dados são trocados no lugar (`importarNoLugar`). Fica também a cópia "antes de restaurar" de sempre.
  - O texto da confirmação diz onde a cópia ficou.

### O motivo da base
`InfoDaBase.motivo` (`ligar`, `escolha`, `zero`; fichas antigas valem como `ligar`). O outro aparelho usa para o texto da faixa. `baseNovaNaPasta()` saiu do PC para o `:nucleo` e lê **só as fichas** (pequenas), então roda a cada sincronização nos dois aparelhos.

### Importar no lugar mantendo o que é do aparelho
`BackupServico.restaurar(…, manterTabelasDoAparelho = true)` não toca nos pré-registros nem na configuração das notificações dos bancos (só existem no celular e não sincronizam). A base que vem do PC não apaga a configuração das notificações do celular.

### Desligar
Nos dois. Cada um continua com os seus dados e segue sozinho. Ligar de novo cai na tabela acima.

### Segurança (sem mudança de regra)
- Nenhum arquivo da pasta é apagado ou editado por quem não o gravou (ADR 0043). Os testes conferem byte a byte que nada do que existia mudou, nas três escolhas.
- O PC importa num arquivo novo e recusa sobrescrever um banco existente; o banco antigo é renomeado antes.
- **O esquema do banco não muda (continua 12).** Nada desta rodada precisa de migração.

## Consequências
- O caminho de hoje (celular com base, PC sem dados) continua funcionando sem perguntar nada (teste).
- Um aparelho que não confirma a base nova continua na anterior, sozinho: os lotes dele são de outra base e o outro os ignora.
- Testes (`LigarEmQualquerOrdemTest`, `:nucleo:jvmTest`): critério de "sem dados"; PC publica e celular importa; o caminho de hoje; conflito com os resumos certos e nada mudado; as três escolhas (cópia guardada antes, nada apagado na pasta, o outro só recomeça quando confirma); desligar e ligar com os mesmos dados; base chegando; presença (ADR 0048); importar mantém as notificações.
