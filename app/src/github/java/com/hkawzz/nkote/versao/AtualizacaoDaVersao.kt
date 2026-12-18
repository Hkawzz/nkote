package com.hkawzz.nkote.versao

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.hkawzz.nkote.atualizador.ArquivoDaRelease
import com.hkawzz.nkote.atualizador.Atualizador
import com.hkawzz.nkote.atualizador.AvisoDeAtualizacao
import com.hkawzz.nkote.atualizador.FonteDeAtualizacao
import com.hkawzz.nkote.atualizador.Leituras
import com.hkawzz.nkote.atualizador.Oferta
import com.hkawzz.nkote.atualizador.PreferenciasDaAtualizacao
import com.hkawzz.nkote.atualizador.SecaoDeAtualizacao
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * v0.13 (item 11, ADR 0041): versão do GITHUB (a dos amigos). Procura a versão nova nas Releases do
 * Hkawzz/nkote. A internet só é usada para isso: quando a pessoa toca "Procurar atualização", ou uma vez
 * por dia se ela ligar "Procurar sozinho" (desligado de fábrica). Nada dos dados sai do celular.
 */
object AtualizacaoDaVersao {
    const val TEM_ATUALIZADOR = true
    val TEXTO_DA_INTERNET: String? =
        "Finanças pessoais. Seus dados ficam só neste aparelho: o app não tem login e não envia nada para lugar nenhum. " +
            "A internet só é usada para procurar e baixar versões novas do NKote no GitHub, quando você pede."

    @Volatile private var atualizador: Atualizador? = null
    private fun atualizador(app: android.content.Context) = atualizador ?: synchronized(this) {
        atualizador ?: Atualizador(app.applicationContext, FonteDoGithub()).also { atualizador = it }
    }

    @Composable
    fun Secao() {
        val c = LocalContext.current
        SecaoDeAtualizacao(
            atualizador(c), PreferenciasDaAtualizacao(c, automaticoPorPadrao = false),
            comoFunciona = "As versões novas saem nas Releases do NKote no GitHub. Para procurar, o app usa a internet só neste momento.",
            textoDoAutomatico = "Procurar sozinho uma vez por dia",
        )
    }

    @Composable
    fun Aviso() {
        val c = LocalContext.current
        AvisoDeAtualizacao(atualizador(c), PreferenciasDaAtualizacao(c, automaticoPorPadrao = false))
    }

    fun aoIniciarApp(app: Application) = Unit
}

/** As Releases do Hkawzz/nkote (API pública do GitHub, sem login). */
class FonteDoGithub(private val endereco: String = "https://api.github.com/repos/Hkawzz/nkote/releases/latest") : FonteDeAtualizacao {
    override val onde = "no GitHub"
    private var ultimo: ArquivoDaRelease? = null

    private fun abrir(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = true
        setRequestProperty("Accept", if (url == endereco) "application/vnd.github+json" else "application/octet-stream")
        setRequestProperty("User-Agent", "NKote-Android")
    }

    override suspend fun procurar(): Oferta? {
        val con = abrir(endereco)
        try {
            when (con.responseCode) {
                200 -> {}
                404 -> return null
                403, 429 -> error("O GitHub pediu para esperar um pouco. Tente de novo mais tarde.")
                else -> error("O GitHub respondeu ${con.responseCode}. Tente de novo mais tarde.")
            }
            val r = Leituras.daRelease(con.inputStream.use { it.readBytes().decodeToString() })
            ultimo = r
            return r?.oferta
        } catch (e: java.io.IOException) {
            error("Sem conexão com o GitHub. Confira a internet e tente de novo.")
        } finally {
            con.disconnect()
        }
    }

    override suspend fun baixar(oferta: Oferta, destino: File, progresso: (Long, Long?) -> Unit) {
        val r = ultimo?.takeIf { it.oferta == oferta } ?: error("Procure a atualização de novo.")
        val con = abrir(r.endereco)
        try {
            if (con.responseCode != 200) error("O GitHub respondeu ${con.responseCode} ao baixar. Tente de novo.")
            val total = con.contentLengthLong.takeIf { it > 0 } ?: oferta.tamanho
            con.inputStream.use { entrada ->
                destino.outputStream().use { saida ->
                    val buf = ByteArray(64 * 1024)
                    var feito = 0L
                    while (true) {
                        val n = entrada.read(buf)
                        if (n < 0) break
                        saida.write(buf, 0, n)
                        feito += n
                        progresso(feito, total)
                    }
                }
            }
        } catch (e: java.io.IOException) {
            destino.delete()
            error("A conexão caiu durante o download. Tente de novo.")
        } finally {
            con.disconnect()
        }
    }
}
