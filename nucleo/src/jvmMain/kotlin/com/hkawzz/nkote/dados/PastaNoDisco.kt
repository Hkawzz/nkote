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
 */
class PastaNoDisco(private val raiz: File) : PastaDeSincronizacao {
    private fun arquivo(caminho: String) = File(raiz, caminho.replace('/', File.separatorChar))

    override suspend fun listar(caminho: String): List<String> = withContext(Dispatchers.IO) {
        arquivo(caminho).list()?.filterNot { it.endsWith(".tmp") }?.sorted().orEmpty()
    }

    override suspend fun ler(caminho: String): ByteArray? = withContext(Dispatchers.IO) {
        arquivo(caminho).takeIf { it.isFile }?.readBytes()
    }

    override suspend fun gravar(caminho: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val final = arquivo(caminho)
        final.parentFile.mkdirs()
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
