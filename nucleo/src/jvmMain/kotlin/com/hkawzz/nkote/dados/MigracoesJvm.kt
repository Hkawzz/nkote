package com.hkawzz.nkote.dados

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File

// =====================================================================================
// v0.12 (ADR 0045): migrações do banco do PC. O PC nasce da base do celular (banco 11 em
// diante, ADR 0043); a partir do banco 12 ele migra o próprio banco, com o MESMO SQL do
// celular (Migracao11Para12). NUNCA fallbackToDestructiveMigration: o banco do PC também
// tem os dados reais do dono.
// =====================================================================================

/** 11 → 12: a hora da movimentação. */
val MIGRACAO_JVM_11_12 = object : Migration(11, 12) {
    override fun migrate(connection: SQLiteConnection) {
        for (sql in Migracao11Para12.SQL) connection.execSQL(sql)
    }
}

val MIGRACOES_JVM: Array<Migration> = arrayOf(MIGRACAO_JVM_11_12)

/** A versão (`user_version`) de um banco no disco, sem abrir pelo Room. 0 = vazio ou ilegível. */
fun versaoDoBancoNoArquivo(arquivo: File): Int {
    if (!arquivo.exists()) return 0
    return try {
        BundledSQLiteDriver().open(arquivo.absolutePath).use { c ->
            c.prepare("PRAGMA user_version").use { s -> if (s.step()) s.getLong(0).toInt() else 0 }
        }
    } catch (_: Exception) {
        0
    }
}

/**
 * Rede de segurança do PC (como a do celular): ANTES de o Room migrar, copia o banco e os
 * arquivos de diário (-wal, -shm) para [pastaCopias]. Só age quando o banco existe e está numa
 * versão mais antiga que [versaoAtual]. Mantém as 3 cópias mais recentes.
 * @return a pasta da cópia feita, ou null se não precisou copiar.
 */
fun copiarAntesDeMigrarNoPc(arquivoBanco: File, pastaCopias: File, versaoAtual: Int, agora: Long): File? {
    val versao = versaoDoBancoNoArquivo(arquivoBanco)
    if (versao <= 0 || versao >= versaoAtual) return null
    val destino = File(pastaCopias, "banco-v$versao-antes-da-v$versaoAtual-$agora")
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
