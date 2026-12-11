package com.hkawzz.nkote.dados

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * v0.11 (ADR 0043): a pasta da sincronização no PC (ex.: a `NKote-Sync` dentro da pasta que o
 * Google Drive para computador mantém igual à do celular). Também usada pelos testes.
 *
 * v0.11.1: se os dois aparelhos criarem a mesma subpasta antes de o Drive juntar, o Drive guarda
 * DUAS (no PC a segunda aparece como `lotes (1)`). Por isso cada nível do caminho vale para todas as
 * pastas com aquele nome: listar junta o conteúdo, ler procura em todas e gravar usa uma que já
 * existe. Nada é renomeado, juntado à mão ou apagado.
 */
class PastaNoDisco(private val raiz: File) : PastaDeSincronizacao {
    private fun partes(caminho: String) = caminho.split('/').filter { it.isNotEmpty() }

    /** As subpastas de [pai] que valem como [nome]: a com o nome exato primeiro, depois as "nome (N)". */
    private fun iguais(pai: File, nome: String): List<File> =
        pai.listFiles()?.filter { it.isDirectory && mesmoNomeDePasta(it.name, nome) }
            ?.sortedWith(compareBy({ it.name != nome }, { it.name })).orEmpty()

    /** Todas as pastas que correspondem ao caminho. */
    private fun pastas(partes: List<String>): List<File> =
        partes.fold(listOf(raiz)) { atuais, p -> atuais.flatMap { iguais(it, p) } }

    /** A pasta onde gravar: uma que já existe em cada nível; só cria o que falta. */
    private fun pastaParaGravar(partes: List<String>): File =
        partes.fold(raiz) { atual, p -> iguais(atual, p).firstOrNull() ?: File(atual, p).apply { mkdirs() } }

    override suspend fun listar(caminho: String): List<String> = withContext(Dispatchers.IO) {
        pastas(partes(caminho)).flatMap { it.list()?.toList().orEmpty() }.filterNot { it.endsWith(".tmp") }.distinct().sorted()
    }

    override suspend fun ler(caminho: String): ByteArray? = withContext(Dispatchers.IO) {
        val p = partes(caminho)
        pastas(p.dropLast(1)).map { File(it, p.last()) }.firstOrNull { it.isFile }?.readBytes()
    }

    override suspend fun gravar(caminho: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val p = partes(caminho)
        val candidatas = pastas(p.dropLast(1))
        val pai = candidatas.firstOrNull { File(it, p.last()).exists() } ?: candidatas.firstOrNull() ?: pastaParaGravar(p.dropLast(1))
        val final = File(pai, p.last())
        val tmp = File(final.path + ".tmp")
        tmp.writeBytes(bytes)
        try {
            Files.move(tmp.toPath(), final.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), final.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        Unit
    }
}
