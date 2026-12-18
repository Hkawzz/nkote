package com.hkawzz.nkote.atualizador

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate

/** v0.13 (item 11, ADR 0041): o atualizador das versões pessoal e do GitHub (sem rede e sem pasta). */
@RunWith(AndroidJUnit4::class)
class AtualizadorTest {
    private val sha = "a".repeat(64)

    @Test fun `versionCode igual ao do build`() {
        assertEquals(1300, Versoes.codigoDe("0.13.0"))
        assertEquals(10000, Versoes.codigoDe("v1.0.0"))
        assertEquals(10203, Versoes.codigoDe("1.2.3"))
        assertNull(Versoes.codigoDe("0.13"))
        assertNull(Versoes.codigoDe("0.100.0"))
        assertNull(Versoes.codigoDe("0.13.0-debug"))
    }

    private fun release(tag: String, vararg arquivos: String, extra: String = "") = """
        {"tag_name":"$tag","draft":false,"prerelease":false$extra,"assets":[${arquivos.joinToString(",")}]}
    """.trimIndent()

    private fun arquivo(nome: String, digest: String? = "sha256:${"B".repeat(64)}", url: String = "https://github.com/Hkawzz/nkote/releases/download/v0.13.0/$nome") =
        """{"name":"$nome","size":12345678,"browser_download_url":"$url"${digest?.let { ",\"digest\":\"$it\"" } ?: ""}}"""

    @Test fun `Release do GitHub escolhe o APK da versao e nunca o pessoal`() {
        val r = Leituras.daRelease(release("v0.13.0", arquivo("nkote-v0.13.0.aab"), arquivo("NKote-v0.13.0-pessoal.apk"), arquivo("NKote-v0.13.0.apk")))
        assertNotNull(r)
        assertEquals("0.13.0", r!!.oferta.versao)
        assertEquals(1300, r.oferta.versionCode)
        assertEquals("NKote-v0.13.0.apk", r.oferta.nomeDoArquivo)
        assertEquals("b".repeat(64), r.oferta.sha256)
        assertEquals(12345678L, r.oferta.tamanho)
        assertTrue(r.endereco.endsWith("/NKote-v0.13.0.apk"))
    }

    @Test fun `Release sem o APK, de outro lugar, rascunho ou previa nao vale`() {
        assertNull(Leituras.daRelease(release("v0.13.0", arquivo("NKote-v0.13.0-pessoal.apk"))))
        assertNull(Leituras.daRelease(release("v0.13.0", arquivo("NKote-v0.13.0.apk", url = "https://exemplo.invalid/NKote-v0.13.0.apk"))))
        assertNull(Leituras.daRelease(release("v0.13.0", arquivo("NKote-v0.13.0.apk")).replace("\"draft\":false", "\"draft\":true")))
        assertNull(Leituras.daRelease(release("v0.13.0", arquivo("NKote-v0.13.0.apk")).replace("\"prerelease\":false", "\"prerelease\":true")))
        assertNull(Leituras.daRelease(release("teste", arquivo("NKote-vteste.apk"))))
        // Sem digest: vale, e a conferência fica com o pacote, a versão e a assinatura.
        assertNull(Leituras.daRelease(release("v0.13.0", arquivo("NKote-v0.13.0.apk", digest = null)))!!.oferta.sha256)
    }

    @Test fun `versao json da pasta do Drive`() {
        val o = Leituras.doVersaoJson("""{"versao":"0.13.0","versionCode":1300,"apk":"NKote-v0.13.0-pessoal.apk","sha256":"${sha.uppercase()}","tamanho":99}""")
        assertEquals(Oferta("0.13.0", 1300, "NKote-v0.13.0-pessoal.apk", sha, 99), o)
        fun erro(json: String) = runCatching { Leituras.doVersaoJson(json) }.exceptionOrNull()?.message.orEmpty()
        assertTrue(erro("não é json").contains("JSON"))
        assertTrue(erro("""{"versao":"0.13.0","apk":"a.apk"}""").contains("SHA-256"))
        assertTrue(erro("""{"versao":"0.13.0","versionCode":1301,"apk":"a.apk","sha256":"$sha"}""").contains("versionCode"))
        assertTrue(erro("""{"versao":"0.13.0","apk":"../a.apk","sha256":"$sha"}""").contains("nome do APK"))
        assertTrue(erro("""{"versao":"0.13.0","apk":"a.txt","sha256":"$sha"}""").contains("nome do APK"))
        assertTrue(erro("""{"versao":"0.13","apk":"a.apk","sha256":"$sha"}""").contains("formato"))
    }

    @Test fun `so instala o NKote mais novo, com a mesma assinatura e o arquivo certo`() {
        val oferta = Oferta("0.13.0", 1300, "NKote-v0.13.0.apk", sha)
        val certificado = setOf("c1")
        fun conferir(apk: InfoDoApk?, shaDoArquivo: String = sha, atual: Long = 1200) = conferirApk(oferta, apk, shaDoArquivo, "com.hkawzz.nkote", atual, certificado)
        assertNull(conferir(InfoDoApk("com.hkawzz.nkote", 1300, certificado)))
        assertTrue(conferir(InfoDoApk("com.hkawzz.nkote", 1300, certificado), shaDoArquivo = "b".repeat(64))!!.contains("SHA-256"))
        assertTrue(conferir(null)!!.contains("não é um APK"))
        assertTrue(conferir(InfoDoApk("com.outro.app", 1300, certificado))!!.contains("outro app"))
        assertTrue(conferir(InfoDoApk("com.hkawzz.nkote", 1300, certificado), atual = 1300)!!.contains("não é mais novo"))
        assertTrue(conferir(InfoDoApk("com.hkawzz.nkote", 1301, certificado))!!.contains("não é a anunciada"))
        assertTrue(conferir(InfoDoApk("com.hkawzz.nkote", 1300, setOf("outra")))!!.contains("assinatura"))
        // Sem SHA-256 na oferta (Release antiga sem digest): as outras conferências continuam.
        assertNull(conferirApk(oferta.copy(sha256 = null), InfoDoApk("com.hkawzz.nkote", 1300, certificado), "c".repeat(64), "com.hkawzz.nkote", 1200, certificado))
    }

    @Test fun `procura sozinho no maximo uma vez por dia e so se ligado`() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.getSharedPreferences("atualizacao", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val desligado = PreferenciasDaAtualizacao(ctx, automaticoPorPadrao = false)
        assertEquals(false, desligado.deveProcurarHoje(LocalDate.of(2026, 12, 18)))
        val p = PreferenciasDaAtualizacao(ctx, automaticoPorPadrao = true)
        assertEquals(true, p.deveProcurarHoje(LocalDate.of(2026, 12, 18)))
        p.ultimaProcura = LocalDate.of(2026, 12, 18).toEpochDay()
        assertEquals(false, p.deveProcurarHoje(LocalDate.of(2026, 12, 18)))
        assertEquals(true, p.deveProcurarHoje(LocalDate.of(2026, 12, 19)))
        p.automatico = false
        assertEquals(false, p.deveProcurarHoje(LocalDate.of(2026, 12, 20)))
    }
}
