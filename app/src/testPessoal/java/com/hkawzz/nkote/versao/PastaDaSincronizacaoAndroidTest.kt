package com.hkawzz.nkote.versao

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/**
 * v0.11.2: o app do Google Drive lista uma pasta respondendo NA HORA com a lista guardada (marcada
 * com EXTRA_LOADING) e avisa quando a nova chega. Sem esperar o aviso, a sincronização ficava sempre
 * "um atrás". Este provedor falso imita isso. Nomes fictícios.
 */
@RunWith(AndroidJUnit4::class)
class PastaDaSincronizacaoAndroidTest {

    /** raiz → NKote-Sync → lotes → pc-1 → lote-000001.json (guardado) e lote-000002.json (só depois de buscar). */
    class DriveFalso : ContentProvider() {
        companion object {
            @Volatile var buscou = false
            @Volatile var nuncaTermina = false
            @Volatile var consultas = 0
            /** v0.11.3: o Drive real muitas vezes responde a lista guardada SEM marcar EXTRA_LOADING. */
            @Volatile var semCarregando = false
            /** O que o refresh faz: "false" (recusa), "erro" (lança) ou "busca" (aceita, busca e avisa). */
            @Volatile var refresh = "false"
            val pedidos = java.util.concurrent.CopyOnWriteArrayList<String>()
        }

        override fun refresh(uri: Uri, extras: Bundle?, cancellationSignal: android.os.CancellationSignal?): Boolean {
            pedidos += uri.toString()
            return when (refresh) {
                "erro" -> throw IllegalStateException("provedor sem refresh")
                "busca" -> {
                    val resolver = context!!.contentResolver
                    Thread { Thread.sleep(100); buscou = true; resolver.notifyChange(uri, null) }.start()
                    true
                }
                else -> false
            }
        }

        private val pastas = mapOf("raiz" to listOf("sync" to "NKote-Sync"), "sync" to listOf("lotes" to "lotes"), "lotes" to listOf("pc1" to "pc-1"))

        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
            consultas++
            val id = uri.pathSegments[3]
            val c = MatrixCursor(arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED))
            pastas[id]?.let { filhos ->
                filhos.forEach { (fid, nome) -> c.addRow(arrayOf<Any>(fid, nome, Document.MIME_TYPE_DIR, 0L)) }
                return c
            }
            c.addRow(arrayOf<Any>("l1", "lote-000001.json", "application/json", 1L))
            if (buscou) {
                c.addRow(arrayOf<Any>("l2", "lote-000002.json", "application/json", 2L))
                return c
            }
            if (semCarregando) return c
            // Como o Drive: responde já com a lista guardada e busca a nova em segundo plano.
            c.extras = Bundle().apply { putBoolean(DocumentsContract.EXTRA_LOADING, true) }
            if (!nuncaTermina) {
                val resolver = context!!.contentResolver
                Thread { Thread.sleep(100); buscou = true; resolver.notifyChange(uri, null) }.start()
            }
            return c
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
    }

    private val arvore = DocumentsContract.buildTreeDocumentUri("teste.drive", "raiz").toString()

    private fun montar(nuncaTermina: Boolean = false, semCarregando: Boolean = false, refresh: String = "false") {
        DriveFalso.buscou = false; DriveFalso.nuncaTermina = nuncaTermina; DriveFalso.consultas = 0
        DriveFalso.semCarregando = semCarregando; DriveFalso.refresh = refresh; DriveFalso.pedidos.clear()
        Robolectric.setupContentProvider(DriveFalso::class.java, "teste.drive")
    }

    private fun pasta(esperaMs: Long = 5_000) = PastaDaSincronizacaoAndroid(ApplicationProvider.getApplicationContext(), arvore, esperaMs = esperaMs)

    @Test
    fun `v0113 Drive que so entrega a lista nova quando pedem - o pedido traz o lote novo`() = runBlocking {
        montar(semCarregando = true, refresh = "busca")
        assertEquals(listOf("lote-000001.json", "lote-000002.json"), pasta().listar("lotes/pc-1"))
        assertTrue(DriveFalso.pedidos.isNotEmpty())
    }

    @Test
    fun `v0113 refresh recusado - listagem igual a de antes`() = runBlocking {
        montar(semCarregando = true, refresh = "false")
        assertEquals(listOf("lote-000001.json"), pasta().listar("lotes/pc-1"))
        assertTrue("pediu", DriveFalso.pedidos.isNotEmpty())
    }

    @Test
    fun `v0113 refresh que lanca erro - listagem igual a de antes e sem falhar`() = runBlocking {
        montar(semCarregando = true, refresh = "erro")
        val p = pasta()
        assertEquals(listOf("lote-000001.json"), p.listar("lotes/pc-1"))
        assertEquals(listOf("pc-1"), p.listar("lotes"))
        assertEquals(null, p.pedirListaNova("pc1").aceito)
    }

    @Test
    fun `v0113 um pedido por pasta em cada sincronizacao`() = runBlocking {
        montar(semCarregando = true, refresh = "false")
        val p = pasta()
        p.comecarRodada()
        p.listar("lotes/pc-1"); p.listar("lotes/pc-1")
        val naPrimeira = DriveFalso.pedidos.size
        assertTrue(naPrimeira > 0)
        p.comecarRodada()
        p.listar("lotes/pc-1")
        assertEquals(naPrimeira * 2, DriveFalso.pedidos.size)
    }

    @Test
    fun `v0113 resumo do Testar pasta`() {
        val aceito = PastaDaSincronizacaoAndroid.PedidoDeListaNova(true, avisou = true)
        val recusado = PastaDaSincronizacaoAndroid.PedidoDeListaNova(false, avisou = false)
        val antes = listOf("NKote-Sync/lotes/pc-1/lote-000001.json")
        val depois = antes + "NKote-Sync/lotes/pc-1/lote-000002.json"
        assertEquals(
            "Pedido de lista nova ao Drive (2 pasta(s)): aceito em 1; o Drive avisou que terminou em 1. A lista mudou depois do pedido: apareceu lote-000002.json.",
            PastaDaSincronizacaoAndroid.resumoDosPedidos(listOf(aceito, recusado), antes, depois),
        )
        assertEquals(
            "Pedido de lista nova ao Drive (1 pasta(s)): o Drive não aceitou (respondeu false). A lista não mudou depois do pedido.",
            PastaDaSincronizacaoAndroid.resumoDosPedidos(listOf(recusado), antes, antes),
        )
    }

    @Test
    fun `espera o Drive terminar de buscar e ve o lote novo`() = runBlocking {
        montar()
        val pasta = PastaDaSincronizacaoAndroid(ApplicationProvider.getApplicationContext(), arvore, esperaMs = 5_000)
        assertEquals(listOf("lote-000001.json", "lote-000002.json"), pasta.listar("lotes/pc-1"))
        assertTrue(DriveFalso.buscou)
    }

    @Test
    fun `se o Drive nunca termina, nao trava e usa o que tem`() = runBlocking {
        montar(nuncaTermina = true)
        val pasta = PastaDaSincronizacaoAndroid(ApplicationProvider.getApplicationContext(), arvore, esperaMs = 50)
        assertEquals(listOf("lote-000001.json"), pasta.listar("lotes/pc-1"))
        assertEquals(3 + 1 + PastaDaSincronizacaoAndroid.TENTATIVAS, DriveFalso.consultas)
    }
}
