package com.hkawzz.nkote.dados

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate

/**
 * v0.10 (etapa A, ADR 0039), lado JVM da paridade: abre o `.nkote` que o teste Android
 * (ParidadeAndroidTest, no :app) gerou e confere que as visões dão os MESMOS números.
 * O Gradle roda o teste do :app antes deste (ver nucleo/build.gradle.kts).
 */
class ParidadeJvmTest {
    @get:Rule val tmp = TemporaryFolder()

    private val pasta = File(System.getProperty("paridade.pasta") ?: error("paridade.pasta não configurada"))

    @Test
    fun `o banco do Android aberto na JVM da os mesmos numeros e o arquivo de origem nao muda`() = runBlocking {
        val arquivo = File(pasta, "paridade.nkote")
        assertTrue("rode antes :app:testPessoalDebugUnitTest (gera $arquivo)", arquivo.exists())
        val esperado = Json.decodeFromString<Map<String, String>>(File(pasta, "paridade-esperado.json").readText())
        val antes = MessageDigest.getInstance("SHA-256").digest(arquivo.readBytes()).toList()
        val banco = AberturaDeBackup.abrir(arquivo, tmp.newFolder("trabalho"))
        try {
            val hoje = LocalDate.parse(esperado.getValue("hoje"))
            val obtido = Paridade.numeros(banco.carregarVisoes(RelogioDoSistema), hoje) + ("hoje" to hoje.toString())
            for ((k, v) in esperado) assertEquals("número \"$k\"", v, obtido[k])
            assertEquals(esperado.keys, obtido.keys)
        } finally {
            banco.close()
        }
        assertEquals("o .nkote de origem não pode mudar", antes, MessageDigest.getInstance("SHA-256").digest(arquivo.readBytes()).toList())
    }
}
