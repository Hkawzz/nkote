package com.hkawzz.nkote.dados

import android.database.sqlite.SQLiteDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File

// =====================================================================================
// Migrações do banco. Cada uma é escrita à mão e testada (MigracaoTest).
// NUNCA usar fallbackToDestructiveMigration: o app tem dados financeiros reais.
//
// O SQL de cada tabela é copiado de app/schemas/.../<versão>.json (gerado pelo Room),
// para o resultado ser idêntico ao de um banco criado do zero na versão nova.
// =====================================================================================

/**
 * 1 → 2 (v0.3): cria as tabelas de contas fixas, obrigações, pagamentos e ajustes.
 * Só ADICIONA tabelas: nenhuma linha das tabelas existentes é lida, alterada ou copiada.
 * O Room roda a migração dentro de uma transação: se algo falhar, nada muda.
 */
val MIGRACAO_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `conta_fixa` (`id` TEXT NOT NULL, `nome` TEXT NOT NULL, `valorPadraoCentavos` INTEGER NOT NULL, " +
                "`diaVencimento` INTEGER, `categoriaId` TEXT, `contaPadraoId` TEXT, `arquivadaEm` INTEGER, `criadoEm` INTEGER NOT NULL, " +
                "`atualizadoEm` INTEGER NOT NULL, `excluidoEm` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`categoriaId`) REFERENCES `categoria`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`contaPadraoId`) REFERENCES `conta`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_conta_fixa_categoriaId` ON `conta_fixa` (`categoriaId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_conta_fixa_contaPadraoId` ON `conta_fixa` (`contaPadraoId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `obrigacao` (`id` TEXT NOT NULL, `origem` TEXT NOT NULL, `descricao` TEXT NOT NULL, " +
                "`valorPrevistoCentavos` INTEGER NOT NULL, `vencimento` TEXT, `mesReferencia` TEXT, `contaFixaId` TEXT, `categoriaId` TEXT, " +
                "`contaCreditoId` TEXT, `compraId` TEXT, `numeroParcela` INTEGER, `totalParcelas` INTEGER, `canceladaEm` INTEGER, " +
                "`criadoEm` INTEGER NOT NULL, `atualizadoEm` INTEGER NOT NULL, `excluidoEm` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`contaFixaId`) REFERENCES `conta_fixa`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`categoriaId`) REFERENCES `categoria`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`contaCreditoId`) REFERENCES `conta`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_obrigacao_contaFixaId_mesReferencia` ON `obrigacao` (`contaFixaId`, `mesReferencia`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_obrigacao_categoriaId` ON `obrigacao` (`categoriaId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_obrigacao_contaCreditoId` ON `obrigacao` (`contaCreditoId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_obrigacao_vencimento` ON `obrigacao` (`vencimento`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_obrigacao_mesReferencia` ON `obrigacao` (`mesReferencia`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pagamento` (`id` TEXT NOT NULL, `obrigacaoId` TEXT NOT NULL, `movimentacaoId` TEXT NOT NULL, " +
                "`valorAplicadoCentavos` INTEGER NOT NULL, `criadoEm` INTEGER NOT NULL, `atualizadoEm` INTEGER NOT NULL, `excluidoEm` INTEGER, " +
                "PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`obrigacaoId`) REFERENCES `obrigacao`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`movimentacaoId`) REFERENCES `movimentacao`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pagamento_obrigacaoId` ON `pagamento` (`obrigacaoId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pagamento_movimentacaoId` ON `pagamento` (`movimentacaoId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `obrigacao_ajuste` (`id` TEXT NOT NULL, `obrigacaoId` TEXT NOT NULL, `pagamentoId` TEXT, " +
                "`natureza` TEXT NOT NULL, `valorCentavos` INTEGER NOT NULL, `movimentacaoId` TEXT, `observacao` TEXT NOT NULL, " +
                "`criadoEm` INTEGER NOT NULL, `atualizadoEm` INTEGER NOT NULL, `excluidoEm` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`obrigacaoId`) REFERENCES `obrigacao`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`pagamentoId`) REFERENCES `pagamento`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`movimentacaoId`) REFERENCES `movimentacao`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_obrigacao_ajuste_obrigacaoId` ON `obrigacao_ajuste` (`obrigacaoId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_obrigacao_ajuste_pagamentoId` ON `obrigacao_ajuste` (`pagamentoId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_obrigacao_ajuste_movimentacaoId` ON `obrigacao_ajuste` (`movimentacaoId`)")
    }
}

/**
 * 2 → 3 (v0.4, ADR 0014): cria `compra` e `pagamento_fatura` e acrescenta `icone` e `cor`
 * (vazias) à tabela `categoria`. É a primeira alteração numa tabela existente: o
 * `ADD COLUMN` do SQLite não reescreve as linhas, então os dados atuais ficam idênticos.
 * A aparência sugerida NÃO é aplicada aqui (é um passo auditado do app, ADR 0018).
 */
val MIGRACAO_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `categoria` ADD COLUMN `icone` TEXT")
        db.execSQL("ALTER TABLE `categoria` ADD COLUMN `cor` INTEGER")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `compra` (`id` TEXT NOT NULL, `contaCreditoId` TEXT NOT NULL, `descricao` TEXT NOT NULL, " +
                "`categoriaId` TEXT, `dataCompra` TEXT NOT NULL, `valorTotalCentavos` INTEGER NOT NULL, `totalParcelas` INTEGER NOT NULL, " +
                "`movimentacaoId` TEXT NOT NULL, `anteriorAoApp` INTEGER NOT NULL, `criadoEm` INTEGER NOT NULL, `atualizadoEm` INTEGER NOT NULL, " +
                "`excluidoEm` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`contaCreditoId`) REFERENCES `conta`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`categoriaId`) REFERENCES `categoria`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`movimentacaoId`) REFERENCES `movimentacao`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_compra_contaCreditoId` ON `compra` (`contaCreditoId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_compra_categoriaId` ON `compra` (`categoriaId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_compra_movimentacaoId` ON `compra` (`movimentacaoId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pagamento_fatura` (`id` TEXT NOT NULL, `contaCreditoId` TEXT NOT NULL, `mesReferencia` TEXT NOT NULL, " +
                "`movimentacaoId` TEXT NOT NULL, `valorCentavos` INTEGER NOT NULL, `criadoEm` INTEGER NOT NULL, `atualizadoEm` INTEGER NOT NULL, " +
                "`excluidoEm` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`contaCreditoId`) REFERENCES `conta`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`movimentacaoId`) REFERENCES `movimentacao`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pagamento_fatura_contaCreditoId_mesReferencia` ON `pagamento_fatura` (`contaCreditoId`, `mesReferencia`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pagamento_fatura_movimentacaoId` ON `pagamento_fatura` (`movimentacaoId`)")
    }
}

/**
 * 3 → 4 (v0.5, ADR 0020): cria emprestimo e acrescenta emprestimoId (vazia, com
 * índice) à tabela obrigacao. Nenhuma linha existente é reescrita. A categoria
 * "Juros recebidos" NÃO é criada aqui (é um passo auditado do app).
 */
val MIGRACAO_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `obrigacao` ADD COLUMN `emprestimoId` TEXT")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_obrigacao_emprestimoId` ON `obrigacao` (`emprestimoId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `emprestimo` (`id` TEXT NOT NULL, `contaId` TEXT NOT NULL, `descricao` TEXT NOT NULL, `categoriaId` TEXT, " +
                "`valorOriginalCentavos` INTEGER NOT NULL, `dataContratacao` TEXT NOT NULL, `contaPropriaId` TEXT, `anteriorAoApp` INTEGER NOT NULL, " +
                "`jurosInformadosCentavos` INTEGER, `movimentacaoContratacaoId` TEXT, `movimentacaoJurosId` TEXT, `criadoEm` INTEGER NOT NULL, " +
                "`atualizadoEm` INTEGER NOT NULL, `excluidoEm` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`contaId`) REFERENCES `conta`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`categoriaId`) REFERENCES `categoria`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`contaPropriaId`) REFERENCES `conta`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`movimentacaoContratacaoId`) REFERENCES `movimentacao`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`movimentacaoJurosId`) REFERENCES `movimentacao`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_emprestimo_contaId` ON `emprestimo` (`contaId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_emprestimo_categoriaId` ON `emprestimo` (`categoriaId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_emprestimo_contaPropriaId` ON `emprestimo` (`contaPropriaId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_emprestimo_movimentacaoContratacaoId` ON `emprestimo` (`movimentacaoContratacaoId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_emprestimo_movimentacaoJurosId` ON `emprestimo` (`movimentacaoJurosId`)")
    }
}

/**
 * 4 → 5 (v0.6, ADR 0024): acrescenta `compra.valorOriginalCentavos` (VAZIA: vazia = igual
 * ao total, então as compras existentes continuam sem juros e nenhuma linha é reescrita)
 * e cria `pendencia_levada` (Preparar próximo mês).
 */
val MIGRACAO_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `compra` ADD COLUMN `valorOriginalCentavos` INTEGER")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pendencia_levada` (`id` TEXT NOT NULL, `obrigacaoId` TEXT NOT NULL, `mes` TEXT NOT NULL, " +
                "`criadoEm` INTEGER NOT NULL, `atualizadoEm` INTEGER NOT NULL, `excluidoEm` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`obrigacaoId`) REFERENCES `obrigacao`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pendencia_levada_obrigacaoId` ON `pendencia_levada` (`obrigacaoId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pendencia_levada_mes` ON `pendencia_levada` (`mes`)")
    }
}

/** Todas as migrações, em ordem. */
/**
 * 5 → 6 (v0.7, ADR 0028): só tabelas novas, `objetivo` e `movimento_reserva`. Nenhuma
 * tabela existente muda. SQL copiado do esquema 6 exportado pelo Room.
 */
val MIGRACAO_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `objetivo` (`id` TEXT NOT NULL, `nome` TEXT NOT NULL, `icone` TEXT, `cor` INTEGER, `metaCentavos` INTEGER, " +
                "`prazo` TEXT, `concluidoEm` INTEGER, `arquivado` INTEGER NOT NULL, `criadoEm` INTEGER NOT NULL, `atualizadoEm` INTEGER NOT NULL, " +
                "`excluidoEm` INTEGER, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `movimento_reserva` (`id` TEXT NOT NULL, `objetivoId` TEXT NOT NULL, `data` TEXT NOT NULL, " +
                "`valorCentavos` INTEGER NOT NULL, `tipo` TEXT NOT NULL, `grupoId` TEXT NOT NULL, `criadoEm` INTEGER NOT NULL, " +
                "`atualizadoEm` INTEGER NOT NULL, `excluidoEm` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`objetivoId`) REFERENCES `objetivo`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_movimento_reserva_objetivoId` ON `movimento_reserva` (`objetivoId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_movimento_reserva_grupoId` ON `movimento_reserva` (`grupoId`)")
    }
}

/**
 * 6 → 7 (v0.8, ADR 0033): `objetivo.contaCaixinhaId` vazia (os objetivos da v0.7 ganham a
 * caixinha na conversão V3, fora da migração) e a tabela `configuracao_backup`. Nenhuma
 * linha existente é reescrita. SQL copiado do esquema 7 exportado pelo Room.
 */
val MIGRACAO_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `objetivo` ADD COLUMN `contaCaixinhaId` TEXT")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `configuracao_backup` (`id` TEXT NOT NULL, `pastaUri` TEXT, `frequencia` TEXT NOT NULL, " +
                "`ultimoEm` INTEGER, `ultimoResultado` TEXT, `ultimaMensagem` TEXT, `atualizadoEm` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
    }
}

/**
 * 7 → 8 (v0.9, item 5, ADR 0035): `conta.ordem`, vazia (0) em todas as contas. Ordem 0 =
 * "ainda não reordenada": a lista desempata pelo nome, então cada conta fica exatamente na
 * posição em que aparece hoje. Nenhuma linha é reescrita.
 */
val MIGRACAO_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `conta` ADD COLUMN `ordem` INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * 8 → 9 (v0.9, item 7, ADR 0036): a tabela `parte_caixinha` e as partes de cada caixinha
 * recalculadas pelo histórico (guardar de X → parte X; retirada sai primeiro da parte da
 * conta de destino; rendimentos → "Sem origem definida"). Nenhuma linha existente muda, e o
 * total de cada caixinha continua o mesmo (ele é o saldo da conta, que não é tocado).
 */
val MIGRACAO_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `parte_caixinha` (`id` TEXT NOT NULL, `caixinhaId` TEXT NOT NULL, `parteContaId` TEXT, `valorCentavos` INTEGER NOT NULL, " +
                "`movimentacaoId` TEXT, `grupoId` TEXT NOT NULL, `data` TEXT NOT NULL, `criadoEm` INTEGER NOT NULL, `atualizadoEm` INTEGER NOT NULL, `excluidoEm` INTEGER, " +
                "PRIMARY KEY(`id`), FOREIGN KEY(`caixinhaId`) REFERENCES `conta`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`movimentacaoId`) REFERENCES `movimentacao`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_parte_caixinha_caixinhaId` ON `parte_caixinha` (`caixinhaId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_parte_caixinha_movimentacaoId` ON `parte_caixinha` (`movimentacaoId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_parte_caixinha_grupoId` ON `parte_caixinha` (`grupoId`)")
        recalcularPartesNoBanco(db)
    }
}

/**
 * 9 → 10 (v0.9, item 10, ADR 0037): só tabelas novas e vazias para os pré-registros das
 * notificações dos bancos (existem nas versões pessoal e play). Nenhuma tabela existente muda.
 * SQL copiado do esquema 10 exportado pelo Room.
 */
val MIGRACAO_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pre_registro` (`id` TEXT NOT NULL, `banco` TEXT NOT NULL, `modelo` TEXT NOT NULL, `sentido` TEXT NOT NULL, " +
                "`tipoSugerido` TEXT NOT NULL, `valorCentavos` INTEGER NOT NULL, `contraparte` TEXT, `quando` INTEGER NOT NULL, `contaOrigemId` TEXT, " +
                "`contaDestinoId` TEXT, `categoriaId` TEXT, `descricao` TEXT NOT NULL, `status` TEXT NOT NULL, `chave` TEXT NOT NULL, `chavePar` TEXT, " +
                "`bancoPar` TEXT, `movimentacaoId` TEXT, `criadoEm` INTEGER NOT NULL, `atualizadoEm` INTEGER NOT NULL, `excluidoEm` INTEGER, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pre_registro_status` ON `pre_registro` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pre_registro_chave` ON `pre_registro` (`chave`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `configuracao_notificacoes` (`id` TEXT NOT NULL, `titular` TEXT, `atualizadoEm` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `banco_notificacoes` (`banco` TEXT NOT NULL, `ativo` INTEGER NOT NULL, `contaId` TEXT, `cartaoId` TEXT, " +
                "`pacotes` TEXT, `atualizadoEm` INTEGER NOT NULL, PRIMARY KEY(`banco`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `notificacao_nao_reconhecida` (`id` TEXT NOT NULL, `pacote` TEXT NOT NULL, `titulo` TEXT NOT NULL, " +
                "`texto` TEXT NOT NULL, `quando` INTEGER NOT NULL, `chave` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notificacao_nao_reconhecida_chave` ON `notificacao_nao_reconhecida` (`chave`)")
    }
}

/**
 * 10 → 11 (v0.11, ADR 0043): sincronização com o PC. A auditoria ganha a coluna
 * `origemDispositivoId` (vazia em todas as linhas que já existem: foram feitas neste aparelho) e
 * nascem duas tabelas vazias com o estado da sincronização deste aparelho. Nenhum dado muda.
 * SQL copiado do esquema 11 exportado pelo Room.
 */
val MIGRACAO_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `auditoria` ADD COLUMN `origemDispositivoId` TEXT")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sincronizacao` (`id` TEXT NOT NULL, `dispositivoId` TEXT NOT NULL, `baseId` TEXT NOT NULL, `ligadaEm` INTEGER NOT NULL, " +
                "`ultimoSeqEnviado` INTEGER NOT NULL, `ultimaPosicaoEnviada` INTEGER NOT NULL, `lotePendente` TEXT, `ultimaSincronizacaoEm` INTEGER, " +
                "`ultimoResultado` TEXT, `ultimaMensagem` TEXT, `avisos` TEXT, `atualizadoEm` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sinc_dispositivo` (`dispositivoId` TEXT NOT NULL, `ultimoSeqAplicado` INTEGER NOT NULL, " +
                "`atualizadoEm` INTEGER NOT NULL, PRIMARY KEY(`dispositivoId`))",
        )
    }
}

/** 11 → 12 (v0.12, ADR 0045): a hora da movimentação. O SQL é o mesmo do PC (Migracao12.kt). */
val MIGRACAO_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        for (sql in Migracao11Para12.SQL) db.execSQL(sql)
    }
}

val MIGRACOES = arrayOf(MIGRACAO_1_2, MIGRACAO_2_3, MIGRACAO_3_4, MIGRACAO_4_5, MIGRACAO_5_6, MIGRACAO_6_7, MIGRACAO_7_8, MIGRACAO_8_9, MIGRACAO_9_10, MIGRACAO_10_11, MIGRACAO_11_12)

/**
 * Rede de segurança: ANTES de o Room migrar, copia o arquivo do banco (e os arquivos
 * de diário WAL/SHM) para uma pasta à parte. Se a migração falhar no celular, os dados
 * originais continuam intactos nessa cópia e podem ser recuperados.
 *
 * Só age quando o banco existe e está numa versão mais antiga que [versaoAtual].
 * Mantém as 3 cópias mais recentes.
 * @return a pasta da cópia feita, ou null se não precisou copiar.
 */
fun copiarAntesDeMigrar(arquivoBanco: File, pastaCopias: File, versaoAtual: Int, agora: Long): File? {
    if (!arquivoBanco.exists()) return null
    val versaoNoArquivo = try {
        SQLiteDatabase.openDatabase(arquivoBanco.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
    } catch (_: Exception) {
        return null
    }
    if (versaoNoArquivo <= 0 || versaoNoArquivo >= versaoAtual) return null

    val destino = File(pastaCopias, "banco-v$versaoNoArquivo-antes-da-v$versaoAtual-$agora")
    destino.mkdirs()
    for (sufixo in listOf("", "-wal", "-shm")) {
        val origem = File(arquivoBanco.path + sufixo)
        if (origem.exists()) origem.copyTo(File(destino, origem.name), overwrite = true)
    }
    pastaCopias.listFiles { f -> f.isDirectory && f.name.startsWith("banco-v") }
        ?.sortedByDescending { it.name.substringAfterLast('-').toLongOrNull() ?: 0 }
        ?.drop(3)
        ?.forEach { it.deleteRecursively() }
    return destino
}
