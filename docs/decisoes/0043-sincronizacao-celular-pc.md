# 0043. Sincronização entre o celular e o PC por uma pasta (v0.11, PC 0.2)

Data: 10/12/2026 · Situação: aceita

## Contexto
A fase 1 do PC (ADR 0040) só lia uma cópia que o celular deixava na pasta NKote-PC. A fase 2 deixa o PC lançar, pagar e editar. Os dois aparelhos ficam com os mesmos dados, sem servidor, sem login e sem a API do Drive. O transporte pela pasta do Google Drive foi provado nos dois sentidos (ADR 0042 §4).

## Decisão

### Pasta
```
NKote-Sync/
  base/   nkote-base-<dispositivo>-<data>.nkote  +  .json (ficha: baseId, sha256, versão do banco)
  lotes/<dispositivoId>/lote-000001.json, lote-000002.json, ...
```
- Cada aparelho grava só os seus arquivos e nunca edita nem apaga o de outro. Assim o Drive nunca cria "cópias em conflito".
- Toda gravação é feita primeiro num `.tmp` e depois renomeada; quem lê ignora `.tmp`. A ficha da base é gravada depois do `.nkote`.
- Um arquivo incompleto, corrompido ou de outra base é ignorado com aviso e lido de novo na próxima vez. Nunca é "consertado" nem apagado.

### Lotes
- Saem da auditoria, que é gravada na mesma transação de cada alteração (ADR 0042 §2). Cada alteração leva o registro inteiro depois dela, além de grupo, operação e resumo.
- O cursor é a posição (`rowid`) da auditoria. O que veio de outro aparelho (`origemDispositivoId` preenchido) não é reenviado.
- O lote montado é guardado em `lotePendente` antes de ir para a pasta. Se a pasta falhar, o **mesmo** lote, com o mesmo número, é gravado na próxima vez.
- Os lotes de cada aparelho são aplicados em sequência. Cada lote é aplicado numa transação junto com a marca "aplicado até N". Aplicar de novo não muda nada: um registro idêntico é pulado.

### Conflito
- Vence o `atualizadoEm` maior; no empate, vence o `dispositivoId` maior. A exclusão é lógica, então nenhuma linha é apagada.
- A origem da versão local vem da auditoria (`origemDaUltimaAlteracao`); vazia significa "este aparelho".
- Relógio: `max(agora, maior atualizadoEm visto + 1)` (`RelogioDaSincronizacao`). Ele vale para o app todo, para um relógio atrasado não perder conflitos.

### Esquema 11 (migração 10→11)
- `auditoria.origemDispositivoId` (vazia nas linhas que já existem).
- Tabelas `sincronizacao` (o estado deste aparelho) e `sinc_dispositivo` (até onde cada outro aparelho foi aplicado). Elas não vão no backup.
- Restaurar um backup **desliga** a sincronização, porque o histórico mudou. Para ligar de novo, o celular faz uma base nova.
- Um lote de esquema mais novo **pausa** a sincronização: nada é aplicado e nada é descartado. Selo: "Pausado: atualize o NKote do PC". Atualizado o aparelho, o mesmo lote é aplicado.

### Segurança dos dados
- Antes do primeiro lote aplicado em cada sessão: uma cópia do banco local (`antes-de-sincronizar-*.nkote`, mantém 5).
- Saldo negativo depois de sincronizar vira aviso (contas próprias, benefícios e caixinhas). A alteração que veio de fora nunca é recusada. A regra R1 continua valendo para lançamentos novos.
- Ligar no celular exige um backup manual feito na hora.
- O PC nasce só da base: `importarParaArquivo` monta num arquivo temporário e recusa um banco que já existe. A base da pasta nunca é alterada. Se o celular começar uma base nova, o PC avisa e só recomeça se o dono pedir; o banco antigo é **renomeado**, nunca apagado.

### Quando sincroniza
- **Celular (só a versão pessoal):** ao abrir, ao ir para segundo plano e a cada 15 minutos (WorkManager), além de "Sincronizar agora". Mais → Backup → "Sincronizar com o PC" substitui "Computador": os `nkote-pc-*` que já existem ficam, mas nenhum novo é criado.
- **PC:** ao abrir, a cada minuto e ao fechar ("Sincronizando…", com fechamento forçado em 10 segundos), além do botão de atualizar.
- A versão **play** recebe a migração 10→11, mas nenhuma tela, serviço ou tarefa de sincronização (`verificarClassesPlay` confere).

### O que o PC faz
Entrada, despesa e transferência (lançar, editar, excluir, desfazer); pagar conta, fatura e parcela de crediário; guardar e retirar de caixinha; compra no cartão e no crediário, parcelada e com juros. Tudo pelos serviços do `:nucleo` (`ServicosDoNucleo`); nenhuma regra é reescrita no PC. O resto, como ajuste de saldo, empréstimos, cadastros e compra anterior ao app, continua só no celular.

## Consequências
- Só dois aparelhos (um celular e um PC). A ordem pai→filho das tabelas basta para as chaves estrangeiras.
- As rotinas de abertura do celular não rodam no PC (ADR 0042 §2).
- Quando o esquema passar de 11, o banco do PC vai precisar das migrações também na JVM. Hoje elas estão só no `androidMain`.
- Testes (`:nucleo:jvmTest`, `SincronizacaoTest`): convergência com alterações intercaladas e conflitantes, trocadas em ordens diferentes e repetidas; lote aplicado duas vezes; lote truncado; esquema mais novo; saldo negativo; pasta fora do ar; o que veio de fora não é reenviado. `MigracaoV11Test` cobre a migração 10→11 e o backup v10/v11. `PontaAPontaTest` simula um celular e um PC fictícios lançando e sincronizando pela pasta.

## Adendo (v0.11.1): pastas com o mesmo nome
- **O que falhou:** "cada aparelho só grava os seus arquivos" não impede o Drive de duplicar uma **pasta** que os dois criam antes de ele juntar. No primeiro teste real, os dois criaram `lotes`. O Drive guardou as duas, e no PC a segunda aparece como `lotes (1)`. Cada aparelho só lia a sua.
- **Decisão:**
  - Em cada nível do caminho, as pastas `nome`, `nome (1)`, `nome (2)`… valem como a mesma pasta (`mesmoNomeDePasta`). No celular, as duas têm o mesmo nome no seletor.
  - `listar` junta o conteúdo de todas, `ler` procura em todas e `gravar` usa a que já tem o arquivo ou a pasta do aparelho.
  - Nada é renomeado nem apagado.
- **Prevenção:** `ligar` cria `lotes/LEIA-ME.txt` junto com a base. Como o PC só entra depois de baixar a base, ele encontra a pasta pronta. Os nomes com ponto em `lotes/` não são tratados como aparelhos.
