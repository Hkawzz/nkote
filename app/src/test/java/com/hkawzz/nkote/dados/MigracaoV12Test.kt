package com.hkawzz.nkote.dados

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.ContaFixa
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.Objetivo
import com.hkawzz.nkote.dominio.Obrigacao
import com.hkawzz.nkote.dominio.OrigemObrigacao
import com.hkawzz.nkote.dominio.TipoBeneficio
import com.hkawzz.nkote.dominio.TipoEmprestimo
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * v0.12 (banco 12, ADR 0045): a movimentação ganha a hora.
 * - Migração 11 → 12 com um banco fictício fiel (todas as áreas do app): nenhuma linha muda, a
 *   hora fica vazia em todas e os números (Paridade) são idênticos antes e depois.
 * - Matriz de backup: v12 vai e volta com a hora; v11, v10, v9 e v8 (também com a extensão
 *   antiga .nkpay) restauram com a hora vazia e os mesmos números. Valores fictícios.
 */
@RunWith(AndroidJUnit4::class)
class MigracaoV12Test {
    @get:Rule val pasta = TemporaryFolder()
    private val nome = "migracao-v12-teste.db"
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val arquivo get() = context.getDatabasePath(nome)
    private val relogio = RelogioFalso()
    private lateinit var banco: NkPayBanco
    private lateinit var c: AppContainer

    @Before fun abrir() {
        context.deleteDatabase(nome)
        banco = Room.inMemoryDatabaseBuilder(context, NkPayBanco::class.java).allowMainThreadQueries().build()
        c = AppContainer(banco, relogio)
    }

    @After fun fechar() { banco.close(); context.deleteDatabase(nome) }

    private fun <T> ok(r: Resultado<T>): T = when (r) { is Resultado.Sucesso -> r.valor; is Resultado.Falha -> error(r.mensagem) }

    /** O mesmo cenário fiel da paridade (contas, cartão com juros, crediário, A pagar, empréstimos, caixinhas). */
    private fun montarCenario() = runBlocking {
        c.categorias.garantirCategoriasIniciais()
        val ali = c.categorias.observar().first().first { it.nome == "Alimentação" }.id
        val pix = ok(c.contas.criar(Conta("", "Pix", Natureza.PROPRIO, null, 300_000, LocalDate.of(2026, 9, 1))))
        val din = ok(c.contas.criar(Conta("", "Dinheiro", Natureza.PROPRIO, null, 40_000, LocalDate.of(2026, 9, 1), icone = "dinheiro")))
        ok(c.contas.criar(Conta("", "VA", Natureza.BENEFICIO, TipoBeneficio.VA, 60_000, LocalDate.of(2026, 9, 1))))
        val cartao = ok(c.contas.criar(Conta("", "Cartão", Natureza.CARTAO, null, 0, LocalDate.of(2026, 9, 1), limite = 500_000, diaFechamento = 5, diaVencimento = 12)))
        val loja = ok(c.contas.criar(Conta("", "Loja", Natureza.CREDIARIO, null, 0, LocalDate.of(2026, 9, 1), diaVencimento = 20)))
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.ENTRADA, LocalDate.of(2026, 11, 5), 250_000, pix, null, null, "Salário", hora = LocalTime.of(8, 15))))
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, LocalDate.of(2026, 11, 8), 12_345, pix, null, ali, "Mercado", hora = LocalTime.of(19, 40))))
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.TRANSFERENCIA, LocalDate.of(2026, 11, 9), 10_000, pix, din, null, "Saque")))
        ok(c.compras.registrar(NovaCompra(cartao, "Fone", ali, LocalDate.of(2026, 10, 3), 30_000, 12, LocalDate.of(2026, 10, 12), valorParcela = 4_550)))
        ok(c.pagamentosCredito.pagarFatura(cartao, YearMonth.of(2026, 10), pix, LocalDate.of(2026, 10, 12), 4_550, null))
        ok(c.compras.registrar(NovaCompra(loja, "Sofá", null, LocalDate.of(2026, 10, 1), 20_000, 2, LocalDate.of(2026, 11, 20))))
        val fixa = ok(c.contasFixas.criar(ContaFixa("", "Luz", 10_000, 10)))
        ok(c.obrigacoes.lancarFixas(YearMonth.of(2026, 12), listOf(fixa)))
        ok(c.obrigacoes.criarAvulsa(Obrigacao("", OrigemObrigacao.AVULSA, "Conserto", 25_000, LocalDate.of(2026, 11, 15), YearMonth.of(2026, 11))))
        ok(c.emprestimos.registrar(NovoEmprestimo(TipoEmprestimo.RECEBIDO, null, "Banco Exemplo", "Pessoal", null, 100_000, LocalDate.of(2026, 10, 1), pix, listOf(LocalDate.of(2026, 11, 10) to 55_000, LocalDate.of(2026, 12, 10) to 55_000))))
        ok(c.emprestimos.registrar(NovoEmprestimo(TipoEmprestimo.CONCEDIDO, null, "Fulano", "Ajuda", null, 20_000, LocalDate.of(2026, 11, 2), pix, listOf(LocalDate.of(2026, 12, 2) to 22_000))))
        val viagem = ok(c.objetivos.criar(Objetivo("", "Viagem", meta = 100_000)))
        ok(c.objetivos.guardar(viagem, din, 20_000, LocalDate.of(2026, 11, 20)))
        ok(c.objetivos.guardar(viagem, pix, 30_000, LocalDate.of(2026, 11, 21)))
        ok(c.objetivos.rendimento(viagem, 300, LocalDate.of(2026, 11, 30)))
    }

    private fun numeros(b: NkPayBanco) = runBlocking { Paridade.numeros(b.carregarVisoes(relogio), relogio.hoje()) }

    private fun esquema(v: Int): JsonObject =
        Json.parseToJsonElement(File("schemas/com.hkawzz.nkote.dados.NkPayBanco/$v.json").readText()).jsonObject.getValue("database").jsonObject

    private fun foto(c: Cursor): List<String> {
        val l = mutableListOf<String>()
        c.use { while (it.moveToNext()) l += (0 until it.columnCount).joinToString("|") { i -> "${it.getColumnName(i)}=${if (it.isNull(i)) "NULL" else it.getString(i)}" } }
        return l
    }

    @Test
    fun `migrar de 11 para 12 nao muda nenhum dado e os numeros ficam iguais`() {
        montarCenario()
        val esperado = numeros(banco)
        assertTrue(esperado.size > 20)

        // Monta um banco 11 de verdade (SQL do esquema 11) com as MESMAS linhas, sem a coluna nova.
        val e = esquema(11)
        arquivo.parentFile!!.mkdirs()
        val origem = banco.openHelper.readableDatabase
        val tabelas = mutableListOf<String>()
        SQLiteDatabase.openOrCreateDatabase(arquivo, null).use { db ->
            for (ent in e.getValue("entities").jsonArray) {
                val o = ent.jsonObject
                val t = o.getValue("tableName").jsonPrimitive.content
                tabelas += t
                db.execSQL(o.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", t))
                for (i in (o["indices"] as? JsonArray).orEmpty()) db.execSQL(i.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", t))
            }
            for (q in e.getValue("setupQueries").jsonArray) db.execSQL(q.jsonPrimitive.content)
            for (ent in e.getValue("entities").jsonArray) {
                val o = ent.jsonObject
                val t = o.getValue("tableName").jsonPrimitive.content
                val colunas = o.getValue("fields").jsonArray.map { it.jsonObject.getValue("columnName").jsonPrimitive.content }
                origem.query("SELECT ${colunas.joinToString { "`$it`" }} FROM `$t`").use { cur ->
                    while (cur.moveToNext()) {
                        val cv = ContentValues()
                        for ((i, col) in colunas.withIndex()) when (cur.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> cv.putNull(col)
                            Cursor.FIELD_TYPE_INTEGER -> cv.put(col, cur.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> cv.put(col, cur.getDouble(i))
                            Cursor.FIELD_TYPE_BLOB -> cv.put(col, cur.getBlob(i))
                            else -> cv.put(col, cur.getString(i))
                        }
                        db.insertOrThrow(t, null, cv)
                    }
                }
            }
            db.version = 11
        }
        val antes = SQLiteDatabase.openDatabase(arquivo.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            tabelas.associateWith { t -> foto(db.rawQuery("SELECT * FROM `$t` ORDER BY 1", null)) }
        }
        assertTrue("o cenário tem movimentações", antes.getValue("movimentacao").size > 10)

        val migrado = Room.databaseBuilder(context, NkPayBanco::class.java, nome).addMigrations(*MIGRACOES).allowMainThreadQueries().build()
        try {
            val db = migrado.openHelper.writableDatabase
            assertEquals(12, db.version)
            val colunasV11 = e.getValue("entities").jsonArray.first { it.jsonObject.getValue("tableName").jsonPrimitive.content == "movimentacao" }
                .jsonObject.getValue("fields").jsonArray.joinToString { "`" + it.jsonObject.getValue("columnName").jsonPrimitive.content + "`" }
            for (t in tabelas) {
                val colunas = if (t == "movimentacao") colunasV11 else "*"
                assertEquals("tabela $t mudou", antes.getValue(t), foto(db.query("SELECT $colunas FROM `$t` ORDER BY 1")))
            }
            db.query("SELECT COUNT(*) FROM movimentacao WHERE hora IS NOT NULL").use { c -> c.moveToFirst(); assertEquals("as que já existiam ficam sem hora", 0, c.getInt(0)) }
            assertEquals("números iguais antes e depois", esperado, numeros(migrado))
        } finally {
            migrado.close()
        }
    }

    @Test
    fun `matriz de backup - v12 vai e volta com a hora e v8 a v11 restauram sem hora com os mesmos numeros`() = runBlocking {
        montarCenario()
        val esperado = numeros(banco)
        val horas = banco.backupDao().movimentacoes().associate { it.id to it.hora }
        assertEquals(8 * 60 + 15, banco.backupDao().movimentacoes().first { it.descricao == "Salário" }.hora)
        // Os pagamentos, compras e caixinhas também ganham a hora de agora (o relógio de teste: 09:00 em Brasília).
        assertTrue(banco.backupDao().movimentacoes().filter { it.descricao != "Saque" }.all { it.hora != null })

        val backup = BackupServico(banco, relogio, "teste", pasta.newFolder("copias"), RegistroDeBackupEmMemoria())
        val v12 = ByteArrayOutputStream().also { backup.exportar(it) }.toByteArray()

        // v12: ida e volta com a hora.
        backup.restaurar(backup.ler(ByteArrayInputStream(v12)))
        assertEquals(horas, banco.backupDao().movimentacoes().associate { it.id to it.hora })
        assertEquals(esperado, numeros(banco))

        // v11 a v8: como cada versão gravava; a hora fica vazia e os números são os mesmos.
        for (versao in 11 downTo 8) {
            val antigo = comoVersao(v12, versao)
            // A v8 ainda pode vir com a extensão antiga (.nkpay): o conteúdo é o mesmo.
            val lido = if (versao == 8) {
                val f = File(pasta.root, "antigo.nkpay").apply { writeBytes(antigo) }
                f.inputStream().use { backup.ler(it) }
            } else backup.ler(ByteArrayInputStream(antigo))
            assertEquals(versao, lido.manifesto.versaoBanco)
            backup.restaurar(lido)
            assertTrue("v$versao: sem hora", banco.backupDao().movimentacoes().all { it.hora == null })
            // Antes do banco 9 não havia partes: elas são recalculadas pelo histórico (ADR 0036) e o
            // rendimento vai para "Sem origem definida". O total de cada caixinha continua igual.
            fun semPartes(m: Map<String, String>) = if (versao < 9) m.filterKeys { !it.startsWith("partes:") } else m
            assertEquals("v$versao: números", semPartes(esperado), semPartes(numeros(banco)))
        }
    }

    /** Reescreve um backup v12 como uma versão antiga gravava: sem os campos que ela ainda não tinha. */
    private fun comoVersao(v12: ByteArray, versao: Int): ByteArray {
        val partes = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(v12)).use { z -> while (true) { val e = z.nextEntry ?: break; partes[e.name] = z.readBytes() } }
        var dados: Map<String, JsonElement> = Json.parseToJsonElement(partes.getValue("dados.json").toString(Charsets.UTF_8)).jsonObject
        fun semCampo(lista: String, campo: String) {
            dados = dados + (lista to JsonArray(dados.getValue(lista).jsonArray.map { JsonObject(it.jsonObject - campo) }))
        }
        semCampo("movimentacoes", "hora")
        if (versao < 11) semCampo("auditoria", "origemDispositivoId")
        if (versao < 10) dados = dados - listOf("preRegistros", "configuracoesNotificacoes", "bancosNotificacoes")
        if (versao < 9) dados = dados - "partesCaixinha"
        val bytesDados = Json.encodeToString(JsonObject.serializer(), JsonObject(dados)).toByteArray()
        val sha = MessageDigest.getInstance("SHA-256").digest(bytesDados).joinToString("") { "%02x".format(it) }
        var manifesto: Map<String, JsonElement> = Json.parseToJsonElement(partes.getValue("manifest.json").toString(Charsets.UTF_8)).jsonObject
        manifesto = manifesto + mapOf("versaoBanco" to JsonPrimitive(versao), "sha256Dados" to JsonPrimitive(sha), "formato" to JsonPrimitive(if (versao < 9) 1 else 2))
        if (versao < 9) manifesto = manifesto - "partesCaixinha"
        return ByteArrayOutputStream().also { saida ->
            ZipOutputStream(saida).use { z ->
                z.putNextEntry(ZipEntry("manifest.json")); z.write(Json.encodeToString(JsonObject.serializer(), JsonObject(manifesto)).toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("dados.json")); z.write(bytesDados); z.closeEntry()
            }
        }.toByteArray()
    }
}
