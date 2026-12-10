# 0042 — Pré-requisitos da sincronização com o PC (fase 2)

**Estado:** aceita · antes da v0.11

## 1. Esquema do Room no `:nucleo`
A ADR 0039 registrou que o plugin do Room não regravava o JSON do esquema em `app/schemas`. A investigação mostrou que **a geração funciona**: o processador do Room não regrava um esquema que já existe igual (a tarefa de cópia fica sem arquivos). Com o `10.json` retirado, `:nucleo:kspKotlinJvm` gerou um `10.json` **idêntico byte a byte** ao do Git (mesmo `identityHash` `b030620e…`). Quando a versão mudar para 11, o `11.json` novo é gerado e copiado para `app/schemas`. Nada precisou mudar no build.

## 2. A auditoria cobre toda escrita nas tabelas sincronizadas
- **Tabelas que sincronizam (14):** conta, categoria, movimentacao, conta_fixa, obrigacao, pagamento, obrigacao_ajuste, compra, pagamento_fatura, emprestimo, pendencia_levada, objetivo, movimento_reserva, parte_caixinha. Todas têm `id`, `atualizadoEm` e exclusão lógica.
- **Não sincronizam (são de cada aparelho):** auditoria, configuração do backup automático, pré-registros e notificações dos bancos, configuração da sincronização.
- `TabelasSincronizadas` e `SincronizacaoDao`: leitura e gravação genéricas dessas 14 tabelas (sem mudar o esquema).
- **Teste `ReconstrucaoPelaAuditoriaTest` (JVM):** um banco fictício montado só pelos serviços (criar, editar, arquivar, reordenar, excluir, desfazer; compras com juros, faturas, parcelas, contas fixas, Preparar mês, empréstimos, caixinhas com partes) é reconstruído do zero **só pelo "depois" da auditoria**, na ordem de gravação, e as 14 tabelas ficam idênticas. Um segundo teste confere que **toda edição aumenta o `atualizadoEm`** (necessário para "o mais recente vence").
- Resultado: nenhuma escrita sem auditoria nos serviços. As únicas gravações fora do `Auditor` são a migração 8→9 (partes das caixinhas) e a restauração de backup; as duas só criam linhas que já estarão na base inicial da sincronização, então não precisam ir em lote.
- Cuidado registrado: as rotinas de abertura do celular (`garantirCategoriasIniciais`, `garantirJurosRecebidos`, `converterObjetivosAntigos`) **não rodam no PC**. Se rodassem nos dois aparelhos, criariam categorias repetidas com ids diferentes.

## 3. Banco próprio do PC
`AberturaDeBackup.importarParaArquivo` cria o banco do PC num arquivo (`%LOCALAPPDATA%\NKote\…`) a partir de um `.nkote` (a base). Monta num arquivo temporário e só no fim dá o nome final; recusa se já existir um banco (o PC nunca mistura uma base com dados que já tem); a origem nunca é alterada. `ServicosDoNucleo` reúne os mesmos serviços do `AppContainer` do celular, sem Android, para o PC lançar sem reescrever regras. Teste: `BancoDoPcTest`.

## 4. Teste de transporte (PC → celular)
Na fase 1 só o sentido celular → PC foi provado. Antes de escrever a sincronização, falta provar que **um arquivo criado pelo PC na pasta do Drive aparece no seletor do Android e pode ser lido**. Não há celular nem emulador com o Google Drive neste ambiente (entrar na conta Google é com o dono), então o teste é feito pelo dono; o resultado fica registrado aqui antes de a sincronização começar.

**Resultado (10/12/2026): passou.** O PC criou um arquivo de texto de 110 bytes na pasta NKote-PC do Google Drive para computador. Cerca de 15 minutos depois, o seletor de arquivos do Android (Drive, na pasta NKote-PC) mostrava o arquivo com o tamanho e a hora certos, e a miniatura exibia o conteúdo, então o celular conseguiu ler. O transporte pela pasta do Drive vale nos dois sentidos; não é preciso a API do Drive. Atraso observado: de alguns minutos, conforme o Drive do celular atualiza. Por isso a sincronização tolera arquivos que chegam depois (lotes em sequência, temporários `.tmp` ignorados, arquivo incompleto lido de novo na próxima vez).
