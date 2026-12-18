package com.hkawzz.nkote.versao

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.hkawzz.nkote.atualizador.Atualizador
import com.hkawzz.nkote.atualizador.AvisoDeAtualizacao
import com.hkawzz.nkote.atualizador.FonteDeAtualizacao
import com.hkawzz.nkote.atualizador.Leituras
import com.hkawzz.nkote.atualizador.Oferta
import com.hkawzz.nkote.atualizador.PreferenciasDaAtualizacao
import com.hkawzz.nkote.atualizador.SecaoDeAtualizacao
import com.hkawzz.nkote.ui.theme.TextoSecundario
import java.io.File

/**
 * v0.13 (item 11, ADR 0041): versão PESSOAL. Procura a versão nova na pasta "atualizacoes" do Drive
 * (no PC, `G:\Meu Drive\NKote\atualizacoes\`), com o `versao.json` e o APK assinado com a chave oficial.
 * Sem internet: lê pelo app do Google Drive, como a sincronização. A pasta é a mesma "NKote" escolhida
 * para a sincronização; sem ela, a pessoa escolhe a pasta NKote aqui.
 */
object AtualizacaoDaVersao {
    const val TEM_ATUALIZADOR = true
    val TEXTO_DA_INTERNET: String? = null

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("atualizacao", Context.MODE_PRIVATE)
    /** A pasta NKote: a da sincronização, ou a escolhida só para as atualizações. */
    fun pasta(c: Context): String? = SincronizacaoPessoal.pastaUri(c) ?: prefs(c).getString("pasta", null)

    @Volatile private var atualizador: Atualizador? = null
    private fun atualizador(c: Context) = atualizador ?: synchronized(this) {
        atualizador ?: Atualizador(c.applicationContext, FonteDaPasta(c.applicationContext.contentResolver) { pasta(c.applicationContext) }).also { atualizador = it }
    }

    @Composable
    fun Secao() {
        val c = LocalContext.current
        var pasta by remember { mutableStateOf(pasta(c)) }
        val escolher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                prefs(c).edit().putString("pasta", uri.toString()).apply()
                pasta = pasta(c)
            }
        }
        SecaoDeAtualizacao(
            atualizador(c), PreferenciasDaAtualizacao(c, automaticoPorPadrao = true),
            comoFunciona = "As versões novas da versão pessoal ficam na pasta NKote/atualizacoes do seu Drive. O app lê pelo app do Google Drive, sem internet própria.",
            textoDoAutomatico = "Procurar sozinho uma vez por dia",
            podeProcurar = pasta != null,
            antes = {
                if (pasta == null) {
                    Text("Escolha a pasta NKote do Drive (a que tem a pasta atualizacoes).", style = MaterialTheme.typography.bodySmall, color = TextoSecundario)
                    TextButton(onClick = { escolher.launch(null) }) { Text("Escolher a pasta NKote") }
                } else if (SincronizacaoPessoal.pastaUri(c) == null) {
                    TextButton(onClick = { escolher.launch(null) }) { Text("Trocar a pasta NKote") }
                }
            },
        )
    }

    @Composable
    fun Aviso() {
        val c = LocalContext.current
        AvisoDeAtualizacao(atualizador(c), PreferenciasDaAtualizacao(c, automaticoPorPadrao = true)) { pasta(c) != null }
    }

    fun aoIniciarApp(app: Application) = Unit
}

/** A pasta "atualizacoes" dentro da pasta NKote do Drive (só lê). */
class FonteDaPasta(private val cr: ContentResolver, private val arvore: () -> String?) : FonteDeAtualizacao {
    override val onde = "na pasta NKote/atualizacoes do Drive"

    private data class Doc(val id: String, val nome: String, val pasta: Boolean)

    private fun filhos(raiz: Uri, id: String): List<Doc> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(raiz, id)
        // Pede ao Drive a lista nova antes de ler (ADR 0044); se ele recusar, segue com a que tem.
        runCatching { cr.refresh(uri, null, null) }
        val colunas = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
        return cr.query(uri, colunas, null, null, null)?.use { c ->
            buildList { while (c.moveToNext()) add(Doc(c.getString(0), c.getString(1) ?: "", c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR)) }
        } ?: error("A pasta do Drive não respondeu.")
    }

    private fun pastaDeAtualizacoes(): Pair<Uri, String> {
        val raiz = Uri.parse(arvore() ?: error("Escolha a pasta NKote do Drive."))
        val p = filhos(raiz, DocumentsContract.getTreeDocumentId(raiz)).firstOrNull { it.pasta && it.nome.equals("atualizacoes", ignoreCase = true) }
            ?: error("A pasta NKote do Drive não tem a pasta \"atualizacoes\".")
        return raiz to p.id
    }

    private fun abrir(raiz: Uri, pastaId: String, nome: String) =
        filhos(raiz, pastaId).firstOrNull { !it.pasta && it.nome == nome }?.let { cr.openInputStream(DocumentsContract.buildDocumentUriUsingTree(raiz, it.id)) }

    override suspend fun procurar(): Oferta? {
        val (raiz, id) = pastaDeAtualizacoes()
        val texto = abrir(raiz, id, "versao.json")?.use { it.readBytes().decodeToString() } ?: return null
        return Leituras.doVersaoJson(texto)
    }

    override suspend fun baixar(oferta: Oferta, destino: File, progresso: (Long, Long?) -> Unit) {
        val (raiz, id) = pastaDeAtualizacoes()
        val entrada = abrir(raiz, id, oferta.nomeDoArquivo) ?: error("O arquivo ${oferta.nomeDoArquivo} não está na pasta atualizacoes.")
        entrada.use { e ->
            destino.outputStream().use { s ->
                val buf = ByteArray(64 * 1024)
                var feito = 0L
                while (true) {
                    val n = e.read(buf)
                    if (n < 0) break
                    s.write(buf, 0, n)
                    feito += n
                    progresso(feito, oferta.tamanho)
                }
            }
        }
    }
}
