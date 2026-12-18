package com.hkawzz.nkote.ui

import com.hkawzz.nkote.novidades.Abertura
import com.hkawzz.nkote.novidades.LeitorDeNovidades
import com.hkawzz.nkote.novidades.decidirAbertura
import com.hkawzz.nkote.ui.theme.Movimento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v0.13 (itens 9 e 10, ADRs 0054 e 0055): Novidades do CHANGELOG por versão do app, abertura e padrão de movimento. */
class NovidadesTest {
    private val changelog: String = (File("../CHANGELOG.md").takeIf { it.exists() } ?: File("CHANGELOG.md")).readText()

    private fun secao(versao: String): String {
        val i = changelog.indexOf("## [$versao]")
        val fim = changelog.indexOf("\n## [", i + 1).let { if (it < 0) changelog.length else it }
        return changelog.substring(i, fim)
    }

    private fun tudo(n: com.hkawzz.nkote.novidades.Novidades) =
        (n.avisos + n.secoes.flatMap { s -> listOf(s.titulo) + s.itens.flatMap { listOf(it.texto) + it.subitens } }).joinToString("\n")

    @Test fun `a versao do GitHub e a da Play nao mostram o que e so da pessoal`() {
        for (flavor in listOf("play", "github")) {
            val n = LeitorDeNovidades.ler(secao("0.13.0"), flavor)
            assertNotNull(n)
            n!!
            assertEquals("0.13.0", n.versao)
            val texto = tudo(n)
            assertFalse(flavor, texto.contains("Só na versão pessoal"))
            assertFalse(flavor, texto.contains("sincronização", ignoreCase = true))
            assertFalse(flavor, texto.contains("NKote para PC"))
            assertTrue(texto.contains("Rascunhos"))
            assertTrue(n.avisos.any { it.contains("faça um backup") })
            // v0.13 (item 11): a da Play não tem atualizador; a do GitHub anuncia o dela.
            assertEquals(flavor == "github", texto.contains("atualizar pelo app"))
            assertFalse(texto.contains("NKote/atualizacoes"))
        }
    }

    @Test fun `a versao pessoal mostra tudo, com os subitens`() {
        val n = LeitorDeNovidades.ler(secao("0.13.0"), "pessoal")!!
        val sinc = n.secoes.first { it.titulo == "Novo" }.itens.first { it.texto.startsWith("Só na versão pessoal (sincronização com o PC)") }
        assertEquals(3, sinc.subitens.size)
        assertTrue(n.avisos.any { it.contains("NKote para PC") })
        assertFalse(tudo(n).contains("**"))
    }

    @Test fun `marcas de cada versao e o Markdown limpo`() {
        val md = """
            ## [9.9.9] - 2027-01-02
            > Aviso para todos com [link](https://exemplo.invalid) e **negrito**.
            ### Novo
            - Para todos.
            - Atualizador (versão do GitHub).
              - Detalhe do atualizador.
            - Só na versão da Play: algo da loja.
            - Item com subitem marcado.
              - Sub de todos.
              - Sub (versão pessoal).
            ### Corrigido
            - Só na versão pessoal: some na play.
        """.trimIndent()
        val play = LeitorDeNovidades.ler(md, "play")!!
        assertEquals(listOf("Aviso para todos com link e negrito."), play.avisos)
        assertEquals(listOf("Novo"), play.secoes.map { it.titulo })
        assertEquals(listOf("Para todos.", "Só na versão da Play: algo da loja.", "Item com subitem marcado."), play.secoes[0].itens.map { it.texto })
        assertEquals(listOf("Sub de todos."), play.secoes[0].itens.last().subitens)
        val github = LeitorDeNovidades.ler(md, "github")!!
        assertEquals(listOf("Detalhe do atualizador."), github.secoes[0].itens.first { it.texto.startsWith("Atualizador") }.subitens)
        assertEquals("2027-01-02", github.data)
        // O NKote Demo do PC: "Só na versão pessoal" some; "Só na versão da demonstração" fica.
        val demo = LeitorDeNovidades.ler(md + "\n### Mudou\n- Só na versão da demonstração: dados de exemplo novos.", "demo")!!
        assertEquals(listOf("Para todos.", "Item com subitem marcado."), demo.secoes[0].itens.map { it.texto })
        assertEquals(listOf("Só na versão da demonstração: dados de exemplo novos."), demo.secoes.last().itens.map { it.texto })
        assertEquals(null, LeitorDeNovidades.ler("sem versão", "play"))
    }

    @Test fun `primeiro uso so sem dados, novidades uma vez por versao`() {
        assertEquals(Abertura.PRIMEIRO_USO, decidirAbertura(false, null, "0.13.0", temDados = false, temNovidades = true))
        // Quem atualiza (já tem dados) não vê as boas-vindas: vê as Novidades.
        assertEquals(Abertura.NOVIDADES, decidirAbertura(false, null, "0.13.0", temDados = true, temNovidades = true))
        assertEquals(Abertura.NADA, decidirAbertura(true, "0.13.0", "0.13.0", temDados = true, temNovidades = true))
        assertEquals(Abertura.NOVIDADES, decidirAbertura(true, "0.12.0", "0.13.0", temDados = true, temNovidades = true))
        assertEquals(Abertura.NADA, decidirAbertura(true, "0.12.0", "0.13.0", temDados = true, temNovidades = false))
    }

    @Test fun `o padrao de movimento fica entre 150 e 300 ms`() {
        assertEquals(150..300, Movimento.FAIXA)
        for (ms in listOf(Movimento.CURTA, Movimento.MEDIA, Movimento.LONGA)) Movimento.spec<Float>(ms, reduzidas = false)
        assertTrue(runCatching { Movimento.spec<Float>(400, reduzidas = false) }.isFailure)
        assertTrue(runCatching { Movimento.spec<Float>(100, reduzidas = false) }.isFailure)
        assertTrue(Movimento.spec<Float>(220, reduzidas = true) is androidx.compose.animation.core.SnapSpec)
    }
}
