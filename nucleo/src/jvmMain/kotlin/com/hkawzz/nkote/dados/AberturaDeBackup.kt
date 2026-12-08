package com.hkawzz.nkote.dados

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import java.io.File

/**
 * v0.10 (etapa A.8, ADR 0039): abrir no PC um banco a partir de um `.nkote` do celular.
 *
 * - O arquivo de origem NUNCA é alterado: ele é copiado para [pastaDeTrabalho] e só a cópia é lida.
 * - O manifesto e o SHA-256 são conferidos pelo mesmo BackupServico do celular.
 * - Versão diferente de [NkPayBanco.VERSAO] é recusada com uma mensagem clara: o PC não migra
 *   bancos antigos.
 * - O resultado é um banco SÓ na memória, montado a partir da cópia: o app de PC lê e nunca grava
 *   de volta em nada que veio do celular.
 */
object AberturaDeBackup {
    class Recusado(mensagem: String) : Exception(mensagem)

    /** Um banco JVM vazio, só na memória (também usado pelos testes de regra na JVM). */
    fun bancoEmMemoria(): NkPayBanco =
        Room.inMemoryDatabaseBuilder<NkPayBanco>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()

    /** Lê e confere o arquivo; devolve o banco aberto (o chamador fecha). @throws Recusado */
    suspend fun abrir(origem: File, pastaDeTrabalho: File, relogio: Relogio = RelogioDoSistema): NkPayBanco {
        pastaDeTrabalho.mkdirs()
        val copia = File(pastaDeTrabalho, "aberto-" + origem.name)
        origem.copyTo(copia, overwrite = true)
        val banco = bancoEmMemoria()
        try {
            val servico = BackupServico(banco, relogio, "pc", File(pastaDeTrabalho, "copias"), RegistroDeBackupEmMemoria())
            val lido = try {
                copia.inputStream().use { servico.ler(it) }
            } catch (e: BackupServico.BackupInvalido) {
                val msg = e.message.orEmpty()
                throw Recusado(if (msg.contains("mais nova")) "Este arquivo é de um NKote mais novo. Atualize o NKote do PC." else msg)
            }
            if (lido.manifesto.versaoBanco < NkPayBanco.VERSAO) {
                throw Recusado("Este arquivo é de um NKote mais antigo (banco ${lido.manifesto.versaoBanco}). Atualize o NKote do celular.")
            }
            servico.restaurar(lido)
            return banco
        } catch (e: Throwable) {
            banco.close()
            throw e
        } finally {
            File(pastaDeTrabalho, "copias").deleteRecursively()
            copia.delete()
        }
    }
}
