package com.hkawzz.nkote.dados

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * v0.12 (ADR 0045), lado do PC: o banco do PC (nascido na 11) migra para a 12 com o mesmo SQL do
 * celular, depois de uma cópia em `antes-de-migrar`. Nenhuma linha muda e a hora fica vazia.
 * Valores fictícios.
 */
class MigracaoPcV12Test {
    @get:Rule val tmp = TemporaryFolder()

    private fun criarBanco11(arquivo: File) {
        val e = Json.parseToJsonElement(File("../app/schemas/com.hkawzz.nkote.dados.NkPayBanco/11.json").readText()).jsonObject.getValue("database").jsonObject
        BundledSQLiteDriver().open(arquivo.absolutePath).use { db ->
            for (ent in e.getValue("entities").jsonArray) {
                val o = ent.jsonObject
                val t = o.getValue("tableName").jsonPrimitive.content
                db.execSQL(o.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", t))
                for (i in (o["indices"] as? JsonArray).orEmpty()) db.execSQL(i.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", t))
            }
            for (q in e.getValue("setupQueries").jsonArray) db.execSQL(q.jsonPrimitive.content)
            db.execSQL("INSERT INTO conta (id, nome, natureza, tipoBeneficio, saldoInicialCentavos, dataSaldoInicial, icone, cor, instituicao, limiteCentavos, diaFechamento, diaVencimento, arquivadaEm, criadoEm, atualizadoEm, excluidoEm, ordem) VALUES ('pix', 'Pix', 'PROPRIO', NULL, 100000, '2026-11-01', NULL, NULL, NULL, NULL, NULL, NULL, NULL, 1, 1, NULL, 0)")
            db.execSQL("INSERT INTO movimentacao (id, tipo, data, valorCentavos, contaId, contaDestinoId, categoriaId, descricao, criadoEm, atualizadoEm, excluidoEm) VALUES ('m1', 'DESPESA', '2026-11-02', 2500, 'pix', NULL, NULL, 'Pão', 2, 2, NULL)")
            db.execSQL("INSERT INTO movimentacao (id, tipo, data, valorCentavos, contaId, contaDestinoId, categoriaId, descricao, criadoEm, atualizadoEm, excluidoEm) VALUES ('m2', 'ENTRADA', '2026-11-03', 50000, 'pix', NULL, NULL, 'Salário', 3, 3, NULL)")
            db.execSQL("PRAGMA user_version = 11")
        }
    }

    @Test
    fun `banco 11 do PC migra para 12 com copia antes e os mesmos numeros`() = runBlocking {
        val arquivo = File(tmp.newFolder("pc"), "nkote.db")
        criarBanco11(arquivo)
        assertEquals(11, versaoDoBancoNoArquivo(arquivo))
        val banco = AberturaDeBackup.bancoNoArquivo(arquivo, agora = 1_000)
        try {
            val movs = banco.sincronizacaoDao().movimentacoes().sortedBy { it.id }
            assertEquals(listOf("m1" to 2_500L, "m2" to 50_000L), movs.map { it.id to it.valorCentavos })
            assertTrue(movs.all { it.hora == null })
            val saldo = banco.carregarVisoes(RelogioDeTeste()).financeira.saldo("pix")
            assertEquals(100_000L - 2_500 + 50_000, saldo)
        } finally {
            banco.close()
        }
        assertEquals(12, versaoDoBancoNoArquivo(arquivo))
        val copia = File(arquivo.parentFile, "antes-de-migrar/banco-v11-antes-da-v12-1000/nkote.db")
        assertTrue("cópia antes de migrar", copia.isFile)
        assertEquals(11, versaoDoBancoNoArquivo(copia))
        // Abrir de novo (já na 12) não faz outra cópia.
        AberturaDeBackup.bancoNoArquivo(arquivo, agora = 2_000).also { it.sincronizacaoDao().movimentacoes(); it.close() }
        assertEquals(1, File(arquivo.parentFile, "antes-de-migrar").list()!!.size)
    }

    @Test
    fun `banco novo nao faz copia`() {
        val arquivo = File(tmp.newFolder("novo"), "nkote.db")
        assertNull(copiarAntesDeMigrarNoPc(arquivo, File(arquivo.parentFile, "antes-de-migrar"), NkPayBanco.VERSAO, 1))
    }
}
