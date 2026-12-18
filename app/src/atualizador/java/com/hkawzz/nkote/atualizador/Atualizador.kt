package com.hkawzz.nkote.atualizador

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

// v0.13 (item 11, ADR 0041 atualizada): o atualizador das versões pessoal e do GitHub. A versão da Play
// não tem nada disto (nem a permissão de instalar): o CI confere as classes e o manifesto.

/** Uma versão que a fonte oferece. */
data class Oferta(
    val versao: String,
    val versionCode: Int,
    val nomeDoArquivo: String,
    /** SHA-256 do APK em hexadecimal minúsculo, quando a fonte informa. */
    val sha256: String? = null,
    val tamanho: Long? = null,
)

/** De onde vem a versão nova: a Release do GitHub ou a pasta "atualizacoes" do Drive. */
interface FonteDeAtualizacao {
    /** "no GitHub", "na pasta do Drive"… para as mensagens. */
    val onde: String

    /** A versão publicada (null = nada publicado). Lança com uma mensagem clara se não conseguir ler. */
    suspend fun procurar(): Oferta?

    /** Copia o APK da [oferta] para [destino]. [progresso]: (copiados, total ou null). */
    suspend fun baixar(oferta: Oferta, destino: File, progresso: (Long, Long?) -> Unit)
}

object Versoes {
    /** O versionCode de "X.Y.Z", como no build (MAIOR * 10000 + MENOR * 100 + CORREÇÃO). null se não segue o formato. */
    fun codigoDe(versao: String): Int? {
        val m = Regex("""^v?(\d+)\.(\d+)\.(\d+)$""").find(versao.trim()) ?: return null
        val (a, b, c) = m.destructured
        if (b.toInt() >= 100 || c.toInt() >= 100) return null
        return a.toInt() * 10000 + b.toInt() * 100 + c.toInt()
    }
}

sealed interface EstadoDaAtualizacao {
    data object Parado : EstadoDaAtualizacao
    data object Procurando : EstadoDaAtualizacao
    data class EmDia(val versao: String) : EstadoDaAtualizacao
    data class Disponivel(val oferta: Oferta) : EstadoDaAtualizacao
    data class Baixando(val oferta: Oferta, val copiados: Long, val total: Long?) : EstadoDaAtualizacao
    /** Falta a pessoa permitir "Instalar apps desconhecidos" para o NKote. */
    data class FaltaPermissao(val oferta: Oferta) : EstadoDaAtualizacao
    /** O Android está mostrando a confirmação (ou instalando). */
    data class Instalando(val oferta: Oferta) : EstadoDaAtualizacao
    data class Erro(val mensagem: String) : EstadoDaAtualizacao
}

/** O que o APK baixado diz de si (lido pelo Android antes de instalar). */
data class InfoDoApk(val pacote: String, val versionCode: Long, val certificados: Set<String>)

/**
 * As conferências antes de instalar. Nada é instalado se uma falhar:
 * o pacote é o deste app, a versão é mais nova, a assinatura é a mesma e o SHA-256 bate (se a fonte informou).
 * Retorna null se está tudo certo, ou a mensagem do problema.
 */
fun conferirApk(oferta: Oferta, apk: InfoDoApk?, sha256DoArquivo: String, pacoteAtual: String, codigoAtual: Long, certificadosAtuais: Set<String>): String? = when {
    oferta.sha256 != null && !oferta.sha256.equals(sha256DoArquivo, ignoreCase = true) -> "O arquivo baixado está diferente do publicado (SHA-256 não confere). Nada foi instalado."
    apk == null -> "O arquivo baixado não é um APK válido. Nada foi instalado."
    apk.pacote != pacoteAtual -> "O arquivo é de outro app (${apk.pacote}). Nada foi instalado."
    apk.versionCode <= codigoAtual -> "O arquivo não é mais novo que a versão instalada. Nada foi instalado."
    apk.versionCode != oferta.versionCode.toLong() -> "A versão do arquivo não é a anunciada. Nada foi instalado."
    certificadosAtuais.isEmpty() || apk.certificados != certificadosAtuais -> "O arquivo não tem a mesma assinatura do NKote instalado. Nada foi instalado."
    else -> null
}

fun sha256De(arquivo: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    arquivo.inputStream().use { entrada ->
        val buf = ByteArray(64 * 1024)
        while (true) { val n = entrada.read(buf); if (n < 0) break; md.update(buf, 0, n) }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

class Atualizador(private val context: Context, private val fonte: FonteDeAtualizacao) {
    private val app = context.applicationContext
    private val _estado = MutableStateFlow<EstadoDaAtualizacao>(EstadoDaAtualizacao.Parado)
    val estado: StateFlow<EstadoDaAtualizacao> = _estado

    private val codigoAtual: Long = app.packageManager.getPackageInfo(app.packageName, 0).let {
        if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else @Suppress("DEPRECATION") it.versionCode.toLong()
    }

    private val arquivo: File get() = File(app.cacheDir, "atualizacao/nkote-novo.apk")

    suspend fun procurar(): EstadoDaAtualizacao {
        _estado.value = EstadoDaAtualizacao.Procurando
        val novo = try {
            val oferta = withContext(Dispatchers.IO) { fonte.procurar() }
            when {
                oferta == null -> EstadoDaAtualizacao.Erro("Nenhuma versão publicada ${fonte.onde}.")
                oferta.versionCode > codigoAtual -> EstadoDaAtualizacao.Disponivel(oferta)
                else -> EstadoDaAtualizacao.EmDia(oferta.versao)
            }
        } catch (e: Exception) {
            EstadoDaAtualizacao.Erro(e.message ?: "Não deu para procurar ${fonte.onde}.")
        }
        _estado.value = novo
        return novo
    }

    /** Baixa, confere e pede ao Android para instalar. */
    suspend fun baixarEInstalar(oferta: Oferta) {
        if (!Instalador.podeInstalar(app)) { _estado.value = EstadoDaAtualizacao.FaltaPermissao(oferta); return }
        try {
            _estado.value = EstadoDaAtualizacao.Baixando(oferta, 0, oferta.tamanho)
            val destino = arquivo
            withContext(Dispatchers.IO) {
                destino.parentFile?.mkdirs()
                destino.delete()
                fonte.baixar(oferta, destino) { feito, total -> _estado.value = EstadoDaAtualizacao.Baixando(oferta, feito, total ?: oferta.tamanho) }
            }
            val problema = withContext(Dispatchers.IO) {
                conferirApk(oferta, infoDoApk(destino), sha256De(destino), app.packageName, codigoAtual, certificadosInstalados())
            }
            if (problema != null) { destino.delete(); _estado.value = EstadoDaAtualizacao.Erro(problema); return }
            _estado.value = EstadoDaAtualizacao.Instalando(oferta)
            withContext(Dispatchers.IO) { Instalador.instalar(app, destino) }
        } catch (e: Exception) {
            _estado.value = EstadoDaAtualizacao.Erro(e.message ?: "Não deu para baixar a versão nova.")
        }
    }

    /** Volta ao estado anterior depois que a pessoa sai da tela de permissão ou cancela. */
    fun mostrar(e: EstadoDaAtualizacao) { _estado.value = e }

    private fun infoDoApk(apk: File): InfoDoApk? {
        val pm = app.packageManager
        val info = if (Build.VERSION.SDK_INT >= 33) pm.getPackageArchiveInfo(apk.path, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
        else @Suppress("DEPRECATION") pm.getPackageArchiveInfo(apk.path, if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
        info ?: return null
        val versao = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        return InfoDoApk(info.packageName, versao, certificadosDe(info))
    }

    private fun certificadosInstalados(): Set<String> {
        val pm = app.packageManager
        val info = if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
        else @Suppress("DEPRECATION") pm.getPackageInfo(app.packageName, if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
        return certificadosDe(info)
    }

    private fun certificadosDe(info: android.content.pm.PackageInfo): Set<String> {
        val assinaturas = if (Build.VERSION.SDK_INT >= 28) {
            val s = info.signingInfo ?: return emptySet()
            if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory
        } else @Suppress("DEPRECATION") info.signatures
        return assinaturas.orEmpty().map { a -> MessageDigest.getInstance("SHA-256").digest(a.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }
}
