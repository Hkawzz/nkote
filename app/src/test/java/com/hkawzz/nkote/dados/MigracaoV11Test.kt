package com.hkawzz.nkote.dados

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Migração 10 → 11 (v0.11, ADR 0043): a auditoria ganha `origemDispositivoId` (vazia nas linhas
 * que já existem) e nascem as tabelas vazias da sincronização. Nenhum dado muda. Também confere
 * a ida e volta do backup v11 e a restauração de um backup v10. Valores fictícios.
 */
@RunWith(AndroidJUnit4::class)
class MigracaoV11Test {
    @get:Rule val pasta = TemporaryFolder()
    private val nome = "migracao-v11-teste.db"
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

    private val colunasAuditoriaV10 = "id, grupoId, quando, operacao, entidade, entidadeId, resumo, antes, depois"

    @Test
    fun `migrar de 10 para 11 nao muda nenhum dado e cria as tabelas vazias`() {
        val e = esquema(10)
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
            db.execSQL("INSERT INTO categoria (id, nome, codigoSistema, arquivadaEm, criadoEm, atualizadoEm, excluidoEm, icone, cor) VALUES ('ali', 'Alimentação', NULL, NULL, 1, 1, NULL, 'mercado', 4280000000)")
            db.execSQL("INSERT INTO movimentacao (id, tipo, data, valorCentavos, contaId, contaDestinoId, categoriaId, descricao, criadoEm, atualizadoEm, excluidoEm) VALUES ('m1', 'DESPESA', '2026-11-02', 250, 'pix', NULL, 'ali', 'Pão', 2, 2, NULL)")
            db.execSQL("INSERT INTO auditoria (id, grupoId, quando, operacao, entidade, entidadeId, resumo, antes, depois) VALUES ('a1', 'g1', 1, 'CRIACAO', 'conta', 'pix', 'Conta criada', NULL, '{\"id\":\"pix\"}')")
            db.execSQL("INSERT INTO auditoria (id, grupoId, quando, operacao, entidade, entidadeId, resumo, antes, depois) VALUES ('a2', 'g2', 2, 'CRIACAO', 'movimentacao', 'm1', 'Despesa', NULL, '{\"id\":\"m1\"}')")
            db.version = 10
        }
        val antes = SQLiteDatabase.openDatabase(arquivo.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            tabelas.associateWith { t ->
                val colunas = if (t == "auditoria") colunasAuditoriaV10 else "*"
                foto(db.rawQuery("SELECT $colunas FROM $t ORDER BY 1", null))
            }
        }
        val banco = Room.databaseBuilder(context, NkPayBanco::class.java, nome).addMigrations(*MIGRACOES).allowMainThreadQueries().build()
        try {
            val db = banco.openHelper.writableDatabase
            assertEquals(NkPayBanco.VERSAO, db.version) // v0.12: a cadeia segue até a 12
            for (t in tabelas) {
                val colunas = if (t == "auditoria") colunasAuditoriaV10 else "*"
                assertEquals("tabela $t mudou", antes.getValue(t), foto(db.query("SELECT $colunas FROM $t ORDER BY 1")).map { it.removeSuffix("|hora=NULL") })
            }
            db.query("SELECT COUNT(*) FROM auditoria WHERE origemDispositivoId IS NOT NULL").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
            for (t in listOf("sincronizacao", "sinc_dispositivo")) {
                db.query("SELECT COUNT(*) FROM $t").use { c -> c.moveToFirst(); assertEquals("$t vazia", 0, c.getInt(0)) }
            }
        } finally {
            banco.close()
        }
    }

    @Test
    fun `backup v11 vai e volta com a origem e desliga a sincronizacao, e backup v10 restaura`() = runBlocking {
        val banco = Room.inMemoryDatabaseBuilder(context, NkPayBanco::class.java).allowMainThreadQueries().build()
        try {
            val r = RelogioFalso()
            val a = Auditor(banco.auditoriaDao(), r)
            CategoriaRepositorio(banco, a, r).garantirCategoriasIniciais()
            ContaRepositorio(banco, a, r).criar(com.hkawzz.nkote.dominio.Conta("", "Pix", com.hkawzz.nkote.dominio.Natureza.PROPRIO, null, 1_000, java.time.LocalDate.of(2026, 11, 1)))
            banco.auditoriaDao().inserir(AuditoriaEntidade("vinda", "g", 5, "EDICAO", "conta", "x", "Veio do PC", null, null, origemDispositivoId = "pc-1234"))
            banco.estadoDaSincronizacaoDao().salvar(SincronizacaoEntidade(dispositivoId = "celular-1", baseId = "b", ligadaEm = 1, ultimoSeqEnviado = 0, ultimaPosicaoEnviada = 0, lotePendente = null, ultimaSincronizacaoEm = null, ultimoResultado = null, ultimaMensagem = null, avisos = null, atualizadoEm = 1))
            banco.estadoDaSincronizacaoDao().salvarDispositivo(SincDispositivoEntidade("pc-1234", 3, 1))
            val backup = BackupServico(banco, r, "teste", pasta.newFolder("copias"), RegistroDeBackupEmMemoria())
            val bytes = ByteArrayOutputStream().also { backup.exportar(it) }.toByteArray()
            val contas = banco.backupDao().contas()

            // v11: a origem volta igual, e a sincronização fica desligada (o histórico mudou).
            backup.restaurar(backup.ler(ByteArrayInputStream(bytes)))
            assertEquals("pc-1234", banco.auditoriaDao().buscar("vinda")!!.origemDispositivoId)
            assertNull(banco.estadoDaSincronizacaoDao().buscar())
            assertEquals(0, banco.estadoDaSincronizacaoDao().dispositivos().size)
            assertEquals(contas, banco.backupDao().contas())

            // v10: o mesmo backup como a v0.10 gravava (sem a coluna nova) restaura com a origem vazia.
            backup.restaurar(backup.ler(ByteArrayInputStream(comoV10(bytes))))
            assertNull(banco.auditoriaDao().buscar("vinda")!!.origemDispositivoId)
            assertEquals(contas, banco.backupDao().contas())
        } finally {
            banco.close()
        }
    }

    /** Reescreve um backup v11 como um da v0.10: manifesto com banco 10 e auditoria sem a origem. */
    private fun comoV10(v11: ByteArray): ByteArray {
        val partes = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(v11)).use { z -> while (true) { val e = z.nextEntry ?: break; partes[e.name] = z.readBytes() } }
        val dados = Json.parseToJsonElement(partes.getValue("dados.json").toString(Charsets.UTF_8)).jsonObject
        val auditoria = JsonArray(dados.getValue("auditoria").jsonArray.map { JsonObject(it.jsonObject - "origemDispositivoId") })
        val bytesDados = Json.encodeToString(JsonObject.serializer(), JsonObject(dados + ("auditoria" to auditoria))).toByteArray()
        val sha = MessageDigest.getInstance("SHA-256").digest(bytesDados).joinToString("") { "%02x".format(it) }
        val manifesto = Json.parseToJsonElement(partes.getValue("manifest.json").toString(Charsets.UTF_8)).jsonObject
        val novo = JsonObject(manifesto + mapOf("versaoBanco" to JsonPrimitive(10), "sha256Dados" to JsonPrimitive(sha)))
        return ByteArrayOutputStream().also { saida ->
            ZipOutputStream(saida).use { z ->
                z.putNextEntry(ZipEntry("manifest.json")); z.write(Json.encodeToString(JsonObject.serializer(), novo).toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("dados.json")); z.write(bytesDados); z.closeEntry()
            }
        }.toByteArray()
    }
}
