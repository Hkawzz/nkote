# 0039 — Módulo compartilhado `:nucleo` (Android + JVM)

**Estado:** aceita (briefing do NKote para PC, etapa A) · v0.10

## Contexto
O app de PC precisa calcular e mostrar exatamente o que o celular calcula. As regras não estão só em `dominio/`: boa parte está nos serviços de `dados/` (compras, pagamentos, caixinhas, empréstimos, backup).

## Decisão
- **Módulo `:nucleo`**, Kotlin Multiplatform com dois alvos: `android` (plugin de biblioteca KMP do AGP 9) e `jvm`. O app Android e o app de PC usam o mesmo código; nada é copiado.
- **Arquivos movidos, mesmos pacotes:** `dominio/` inteiro e `dados/` (entidades, DAOs, a declaração do `NkPayBanco`, `Auditor`, `Relogio`, repositórios, serviços, `Backup`, `BackupAutomaticoServico`, `PastaDeBackup`) foram para `nucleo/src/compartilhado`, que é compilado para os dois alvos (os dois são JVM, então `java.time`, `java.io` e `java.util.zip` funcionam igual). Não foi preciso reescrever regras.
- **Só no Android (`androidMain`):** as migrações (usam a API SQLite do Android; o PC não migra bancos antigos), a criação do banco com `Context` e a cópia antes de migrar, e `withTransaction` (a do room-ktx, como sempre).
- **Só na JVM (`jvmMain`):** `withTransaction` pela transação imediata do Room multiplataforma (driver SQLite embutido) e `AberturaDeBackup`: abre um `.nkote` copiando-o para uma pasta de trabalho (o original nunca muda), confere manifesto e SHA-256 pelo mesmo `BackupServico`, recusa versão diferente com "Atualize o NKote do PC/do celular" e monta um banco só na memória.
- **`Visoes` e `carregarVisoes`:** as mesmas consultas que o app observa, lidas de uma vez; é o que o PC mostra.
- **Esquema:** continua em `app/schemas`. O identityHash gerado nos dois alvos é o mesmo de antes (`b030620e…`), então o banco do celular não muda.
- **Testes:** os de domínio foram para `nucleo/src/jvmTest` e rodam na JVM; os de banco e de tela continuam no `:app` (Robolectric). Novos: `ServicosNaJvmTest` (regras na JVM) e a **paridade**: `ParidadeAndroidTest` monta um banco fictício pelos serviços no Android e exporta um `.nkote`; `ParidadeJvmTest` abre o arquivo na JVM e confere os mesmos números (saldos, resumo, faturas, A pagar, empréstimos, caixinhas com partes e Análises) e que o arquivo não mudou. O CI e a Release rodam `:nucleo:jvmTest` depois dos testes do app.

## Pendência conhecida
O plugin do Room no módulo KMP não está regravando o JSON do esquema em `app/schemas` (a tarefa de cópia fica sem arquivos). Os arquivos existentes não mudaram e o identityHash confere. Antes da próxima mudança de esquema (fase 2, banco 11), isso precisa ser resolvido para o `11.json` ser gerado.