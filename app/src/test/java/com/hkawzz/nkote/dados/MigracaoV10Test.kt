package com.hkawzz.nkote.dados

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hkawzz.nkote.dominio.BancoNotificacao
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/** Migração 9 → 10 (v0.9, item 10, ADR 0037): só tabelas novas e vazias; o backup leva os pré-registros e a configuração. */
@RunWith(AndroidJUnit4::class)
class MigracaoV10Test {
    @get:Rule val pasta = TemporaryFolder()
    private val nome = "migracao-v10-teste.db"
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val arquivo get() = context.getDatabasePath(nome)

    @Before fun limpar() { context.deleteDatabase(nome) }
    @After fun apagar() { context.deleteDatabase(nome) }

    private fun esquema(v: Int): JsonObject =
        Json.parseToJsonElement(File("schemas/com.hkawzz.nkote.dados.NkPayBanco/$v.json").readText()).jsonObject.getValue("database").jsonObject

    private fun foto(c: Cursor): List<String> {
        val l = mutableListOf<String>()
        c.use { while (it.moveToNext()) l += (0 until it.columnCount).joinToString("|") { i -> "${it.getColumnName(i)}=${if (it.isNull(i)) "NULL" else it.getString(i)}" } }
        return l
    }

    @Test
    fun `migrar de 9 para 10 so cria tabelas vazias e o backup leva os pre-registros`() {
        val e = esquema(9)
        arquivo.parentFile!!.mkdirs()
        val tabelas = e.getValue("entities").jsonArray.map { it.jsonObject.getValue("tableName").jsonPrimitive.content }
        SQLiteDatabase.openOrCreateDatabase(arquivo, null).use { db ->
            for (ent in e.getValue("entities").jsonArray) {
                val o = ent.jsonObject
                val t = o.getValue("tableName").jsonPrimitive.content
                db.execSQL(o.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", t))
                for (i in (o["indices"] as? JsonArray).orEmpty()) db.execSQL(i.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", t))
            }
            for (q in e.getValue("setupQueries").jsonArray) db.execSQL(q.jsonPrimitive.content)
            db.execSQL("INSERT INTO conta (id, nome, natureza, tipoBeneficio, saldoInicialCentavos, dataSaldoInicial, icone, cor, instituicao, limiteCentavos, diaFechamento, diaVencimento, arquivadaEm, criadoEm, atualizadoEm, excluidoEm, ordem) VALUES ('pix', 'Pix', 'PROPRIO', NULL, 1000, '2026-11-01', NULL, NULL, NULL, NULL, NULL, NULL, NULL, 1, 1, NULL, 0)")
            db.version = 9
        }
        val antes = SQLiteDatabase.openDatabase(arquivo.path, null, SQLiteDatabase.OPEN_READONLY).use { db -> tabelas.associateWith { t -> foto(db.rawQuery("SELECT * FROM $t ORDER BY 1", null)) } }
        val banco = Room.databaseBuilder(context, NkPayBanco::class.java, nome).addMigrations(*MIGRACOES).allowMainThreadQueries().build()
        try {
            val db = banco.openHelper.writableDatabase
            assertEquals(NkPayBanco.VERSAO, db.version)
            for (t in tabelas) assertEquals("tabela $t mudou", antes.getValue(t), foto(db.query("SELECT * FROM $t ORDER BY 1")).map { it.removeSuffix("|origemDispositivoId=NULL").removeSuffix("|hora=NULL") })
            for (t in listOf("pre_registro", "configuracao_notificacoes", "banco_notificacoes", "notificacao_nao_reconhecida")) {
                db.query("SELECT COUNT(*) FROM $t").use { c -> c.moveToFirst(); assertEquals("$t vazia", 0, c.getInt(0)) }
            }
            // Ida e volta do backup com um pré-registro e a configuração (as não reconhecidas ficam fora).
            val r = RelogioFalso()
            val a = Auditor(banco.auditoriaDao(), r)
            val s = NotificacoesServico(banco, a, r, MovimentacaoRepositorio(banco, a, r))
            runBlocking {
                s.salvarTitular("Maria da Silva")
                s.salvarBanco(BancoNotificacao.BRADESCO, true, "pix", null, null)
                s.receber("com.bradesco", "1", "Pix recebido", "Você recebeu um Pix de R$ 3,56 de Fulano de Tal", 1_000)
                s.receber("com.bradesco", "2", "Aviso", "Texto qualquer", 2_000)
            }
            val backup = BackupServico(banco, r, "teste", pasta.newFolder("copias"), RegistroDeBackupEmMemoria())
            val bytes = ByteArrayOutputStream().also { runBlocking { backup.exportar(it) } }.toByteArray()
            runBlocking { banco.backupDao().apagarPreRegistros() }
            runBlocking { backup.restaurar(backup.ler(ByteArrayInputStream(bytes))) }
            assertEquals(1, runBlocking { banco.preRegistroDao().pendentes() }.size)
            assertEquals("Maria da Silva", runBlocking { banco.configuracaoNotificacoesDao().buscar() }!!.titular)
            assertEquals(1, runBlocking { banco.configuracaoNotificacoesDao().bancos() }.size)
        } finally {
            banco.close()
        }
    }
}
