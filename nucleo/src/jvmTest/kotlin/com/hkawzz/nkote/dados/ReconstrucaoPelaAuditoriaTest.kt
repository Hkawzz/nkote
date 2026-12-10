package com.hkawzz.nkote.dados

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.11 (fase 2, briefing 5.3.1): a auditoria cobre TODA escrita nas tabelas sincronizadas.
 * Um banco fictício montado pelos serviços é reconstruído do zero SÓ pelo "depois" das linhas
 * da auditoria, na ordem de gravação, e o conteúdo das 14 tabelas tem que ficar idêntico.
 * Se algum serviço gravar sem passar pelo Auditor, este teste falha.
 */
class ReconstrucaoPelaAuditoriaTest {
    private val original = AberturaDeBackup.bancoEmMemoria()
    private val copia = AberturaDeBackup.bancoEmMemoria()
    private val json = Json { ignoreUnknownKeys = true }

    @After fun fechar() { original.close(); copia.close() }

    @Test
    fun `reconstruir so pela auditoria da o mesmo conteudo`() = runBlocking {
        CenarioFicticio.montar(ServicosDoNucleo(original, RelogioDeTeste()))

        val linhas = original.sincronizacaoDao().auditoriaDesde(0, Int.MAX_VALUE).map { it.registro }
        val destino = copia.sincronizacaoDao()
        copia.withTransaction {
            for (a in linhas) {
                val tabela = TabelasSincronizadas.da(a.entidade) ?: continue
                gravar(tabela, a.depois ?: error("Linha sem 'depois' em ${a.entidade}: ${a.resumo}"), destino)
            }
        }

        val origem = original.sincronizacaoDao()
        for (t in TabelasSincronizadas.todas) {
            assertEquals("Tabela ${t.entidade}", conteudo(t, origem), conteudo(t, destino))
        }
        assertTrue("o cenário precisa gravar bastante coisa", linhas.size > 100)
    }

    @Test
    fun `toda edicao aumenta o atualizadoEm`() = runBlocking {
        CenarioFicticio.montar(ServicosDoNucleo(original, RelogioDeTeste()))
        val problemas = mutableListOf<String>()
        for (a in original.sincronizacaoDao().auditoriaDesde(0, Int.MAX_VALUE).map { it.registro }) {
            val t = TabelasSincronizadas.da(a.entidade) ?: continue
            val antes = a.antes ?: continue
            val depois = a.depois ?: continue
            if (atualizadoEm(t, depois) <= atualizadoEm(t, antes)) problemas += "${a.entidade}: ${a.resumo}"
        }
        assertEquals(emptyList<String>(), problemas)
    }

    private suspend fun <T : Any> gravar(t: TabelaSincronizada<T>, depois: String, dao: SincronizacaoDao) =
        t.gravar(dao, json.decodeFromString(t.serializador, depois))

    private fun <T : Any> atualizadoEm(t: TabelaSincronizada<T>, texto: String): Long = t.atualizadoEm(json.decodeFromString(t.serializador, texto))

    private suspend fun <T : Any> conteudo(t: TabelaSincronizada<T>, dao: SincronizacaoDao): List<String> =
        t.listar(dao).sortedBy(t.id).map { Json.encodeToString(t.serializador, it) }
}
