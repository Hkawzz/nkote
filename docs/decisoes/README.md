# Registros de decisão

Cada arquivo registra **uma** decisão: o contexto (o problema), a decisão tomada e as consequências (o que ganhamos e o que perdemos). Os arquivos são numerados em ordem e nunca são reescritos: se uma decisão mudar, cria-se um arquivo novo que *substitui* o antigo.

| # | Decisão | Estado |
|---|---|---|
| [0001](0001-stack.md) | Kotlin + Jetpack Compose + Room, um módulo, sem Hilt | Aceita |
| [0002](0002-dinheiro-em-centavos.md) | Dinheiro em centavos inteiros (`Long`) | Aceita |
| [0003](0003-assinatura-e-releases.md) | Uma keystore de release, guardada nos GitHub Secrets | Aceita |
| [0004](0004-versao-derivada-da-tag.md) | Versão e `versionCode` derivados da tag | Aceita |
| [0005](0005-sdk-e-ferramentas.md) | compileSdk 37.2, JDK 21 e Gradle 9.9 | Aceita |
| [0006](0006-sem-backup-automatico-do-android.md) | Backup automático do Android desligado | Aceita (provisória) |
| [0007](0007-app-de-debug-separado.md) | App de debug com outro identificador | Aceita |
| [0008](0008-banco-de-dados.md) | Estrutura do banco de dados (esquema v1) | Aceita |
| [0009](0009-saldo-inicial-e-contas-arquivadas.md) | Saldo inicial, contas arquivadas e transferências com benefícios | Aceita |
| [0010](0010-backup.md) | Backup e restauração (`.nkpay`, cópia antes de restaurar, sem senha por ora) | Aceita |
| [0011](0011-aba-mais-volta-ao-menu.md) | A aba Mais sempre reabre no menu principal | Aceita |
| [0012](0012-banco-v2-obrigacoes.md) | Banco versão 2: contas fixas, obrigações, pagamentos e ajustes | Aceita |
| [0013](0013-regras-de-pagamento.md) | Regras de pagamento de contas fixas e avulsas | Aceita |
| [0014](0014-banco-v3.md) | Banco versão 3: compras, abatimentos de fatura e aparência das categorias | Aceita |
| [0015](0015-fatura-e-pagamento-de-credito.md) | Fatura calculada e pagamento das contas de crédito | Aceita |
| [0016](0016-compra-anterior-ao-app.md) | Compra feita antes de usar o app | Aceita |
| [0017](0017-integridade-das-contas-de-credito.md) | Integridade das contas de crédito | Aceita |
| [0018](0018-categorias-com-aparencia.md) | Categorias com ícone e cor | Aceita |
| [0019](0019-design-system-v2.md) | Design system v2 e a regra dos 2 destaques | Aceita |
| [0020](0020-banco-v4.md) | Banco versão 4: empréstimos | Aceita |
| [0021](0021-emprestimos.md) | Empréstimos recebidos (J1) e concedidos (K2) | Aceita |
| [0022](0022-contas-de-terceiros.md) | Conta de terceiros: um ponto único de verdade | Aceita |
| [0023](0023-inicio-saldo-e-ajuda.md) | Início: Saldo disponível, Resumo pelo fluxo e ajuda | Aceita |
| [0024](0024-banco-v5.md) | Banco versão 5: juros do parcelamento e pendências levadas | Aceita |
| [0025](0025-juros-do-parcelamento.md) | Juros do parcelamento no cartão e no crediário (D-A1 c), com a limitação conhecida | Aceita |
| [0026](0026-preparar-mes.md) | Preparar próximo mês (revista na v1.0.0: um botão só, nada é "levado") | Aceita |
| [0027](0027-excluir-e-arquivar-terceiros.md) | Excluir e arquivar cartões, crediários e pessoas | Aceita |
| [0028](0028-banco-v6.md) | Banco versão 6: objetivos e movimentos de reserva | Aceita |
| [0029](0029-objetivos.md) | Objetivos: reservas virtuais sobre o dinheiro próprio (O1 b, O2 a, O3 a) | Substituída em parte pela 0032 |
| [0030](0030-renomeacao-nkote.md) | Renomeação para NKote | Aceita |
| [0031](0031-saida-sem-saldo.md) | Saída sem saldo é recusada (R1) | Aceita |
| [0032](0032-caixinhas.md) | Objetivos como caixinhas de verdade (R2 e V3) | Aceita |
| [0033](0033-banco-v7.md) | Banco versão 7: caixinhas e backup automático | Aceita |
| [0034](0034-backup-automatico-e-inicio.md) | Backup automático, Início completa e preparação para a Play | Aceita |
| [0035](0035-inicio-v09-e-ordem-das-contas.md) | Início da v0.9 e ordem das contas | Aceita |
| [0036](0036-partes-das-caixinhas.md) | Caixinhas com partes por origem (banco 9) | Aceita |
| [0037](0037-versoes-e-notificacoes.md) | Versões pessoal e Play, e pré-registros pelas notificações | Aceita |
| [0038](0038-pacotes-dos-bancos.md) | Pacotes dos apps dos bancos | Aceita |
| [0039](0039-modulo-nucleo.md) | Módulo compartilhado `:nucleo` (Android + JVM) | Aceita |
| [0040](0040-copia-para-pc.md) | Cópia para o PC e transporte pela pasta do Drive | Aceita |
| [0041](0041-tres-versoes-do-apk.md) | As três versões do APK (play, GitHub, pessoal) | Aceita |
| [0042](0042-pre-requisitos-da-sincronizacao.md) | Pré-requisitos da sincronização com o PC (esquema, auditoria, banco do PC) | Aceita |
| [0043](0043-sincronizacao-celular-pc.md) | Sincronização entre o celular e o PC por uma pasta (banco 11) | Aceita |
| [0044](0044-drive-entregar-a-lista-nova.md) | Pedir ao Drive a lista nova antes de ler, e avisar quando faltam lotes | Aceita (esperando o teste no celular) |
| [0045](0045-hora-da-movimentacao.md) | Hora da movimentação (v0.12, banco 12; PC 0.4.0) | Aceita |
| [0046](0046-notificacao-paga-conta-e-historico.md) | Notificação que pagou uma conta, e o histórico do sino (v0.12, só a versão pessoal) | Aceita |
| [0047](0047-ligar-em-qualquer-ordem.md) | Ligar a sincronização em qualquer ordem, com conflito de 3 escolhas (v0.13, PC 0.5.0) | Aceita |
| [0048](0048-presenca-e-demora.md) | A demora do celular para o PC e a presença de cada aparelho (v0.13, PC 0.5.0) | Aceita |
| [0049](0049-selo-e-conflito-no-celular.md) | Selo da sincronização na Início e conflito ao ligar no celular (v0.13) | Aceita |
| [0050](0050-modo-simulacao.md) | Modo simulação (v0.13) | Aceita |
| [0051](0051-conferencia-do-backup.md) | Conferência do backup (v0.13 · PC 0.5.0) | Aceita |
| [0052](0052-desfazer-no-celular.md) | "Desfazer" no celular (v0.13) | Aceita |
| [0053](0053-rascunhos-no-celular.md) | Rascunhos no celular | Aceita |
| [0054](0054-padrao-de-movimento.md) | Um padrão de movimento | Aceita |
| [0055](0055-boas-vindas-e-novidades.md) | Boas-vindas e "Novidades da versão" | Aceita |
| [0056](0056-campo-de-valor-no-nucleo.md) | Campo de valor "igual aos bancos", com a regra no `:nucleo` (v1.0.0 · PC 1.0.0) | Aceita |
| [0057](0057-paridade-celular-pc.md) | Paridade celular × PC | Aceita |
| [0058](0058-pagamento-no-cartao.md) | Pagamento no cartão: compras de várias faturas e valor diferente do esperado (v1.0.0) | Aceita |
| [0059](0059-desfazer-em-qualquer-ordem.md) | Desfazer pagamentos em qualquer ordem: os juros passam para o pagamento que ficou (v1.0.0) | Aceita |
| [0060](0060-inserir-no-rascunho.md) | Inserir no rascunho onde a tela está, com uma regra só no `:nucleo` (v1.0.0) | Aceita |
| [0061](0061-buscar-ao-voltar.md) | O celular busca logo que o app volta para a tela, e o selo mostra "Buscando…" (v1.0.0, pessoal) | Aceita |
