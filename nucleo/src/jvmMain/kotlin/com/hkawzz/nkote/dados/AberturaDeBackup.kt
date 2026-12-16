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
 * - [abrir] monta um banco SÓ na memória (modo só leitura da fase 1). v0.11: [importarParaArquivo]
 *   cria o banco próprio do PC (fase 2), que nasce só dessa importação.
 */
object AberturaDeBackup {
    class Recusado(mensagem: String) : Exception(mensagem)

    /** O banco mais antigo que o PC abre (o da v0.10). */
    const val VERSAO_MINIMA = 10

    /** Um banco JVM vazio, só na memória (também usado pelos testes de regra na JVM). */
    fun bancoEmMemoria(): NkPayBanco =
        Room.inMemoryDatabaseBuilder<NkPayBanco>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()

    /**
     * Abre (ou cria vazio) um banco num arquivo do PC. v0.12 (ADR 0045): um banco de versão
     * mais antiga é copiado para `antes-de-migrar` (ao lado do arquivo) e migrado pelo mesmo SQL
     * do celular. Nunca há migração destrutiva.
     */
    fun bancoNoArquivo(arquivo: File, agora: Long = System.currentTimeMillis()): NkPayBanco {
        copiarAntesDeMigrarNoPc(arquivo, File(arquivo.parentFile, "antes-de-migrar"), NkPayBanco.VERSAO, agora)
        return Room.databaseBuilder<NkPayBanco>(arquivo.absolutePath).setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO)
            .addMigrations(*MIGRACOES_JVM).build()
    }

    /** Lê e confere o arquivo; devolve o banco aberto (o chamador fecha). @throws Recusado */
    suspend fun abrir(origem: File, pastaDeTrabalho: File, relogio: Relogio = RelogioDoSistema): NkPayBanco {
        val banco = bancoEmMemoria()
        try {
            restaurarConferindo(banco, origem, pastaDeTrabalho, relogio)
            return banco
        } catch (e: Throwable) {
            banco.close()
            throw e
        }
    }

    /**
     * v0.11 (fase 2, briefing 5.3.8): cria o banco próprio do PC em [destino] a partir de [origem]
     * (a base que o celular deixou). Recusa se [destino] já existir: o PC nunca mistura uma base
     * nova com dados que já tem. Monta primeiro num arquivo temporário e só no fim dá o nome final,
     * para uma falha no meio não deixar um banco pela metade. Devolve o banco aberto.
     */
    suspend fun importarParaArquivo(origem: File, destino: File, pastaDeTrabalho: File, relogio: Relogio = RelogioDoSistema): NkPayBanco {
        if (destino.exists()) throw Recusado("O PC já tem um banco em ${destino.path}. Ele não é substituído por outra base.")
        destino.parentFile?.mkdirs()
        val temporario = File(destino.parentFile, destino.name + ".importando")
        apagarBanco(temporario)
        val banco = bancoNoArquivo(temporario)
        try {
            restaurarConferindo(banco, origem, pastaDeTrabalho, relogio)
        } catch (e: Throwable) {
            banco.close()
            apagarBanco(temporario)
            throw e
        }
        banco.close()
        if (!temporario.renameTo(destino)) {
            apagarBanco(temporario)
            throw Recusado("Não foi possível criar o banco do PC em ${destino.path}.")
        }
        return bancoNoArquivo(destino)
    }

    /** O arquivo do banco e os auxiliares do SQLite (-wal, -shm, -journal). */
    fun apagarBanco(arquivo: File) {
        for (sufixo in listOf("", "-wal", "-shm", "-journal")) File(arquivo.path + sufixo).delete()
    }

    private suspend fun restaurarConferindo(banco: NkPayBanco, origem: File, pastaDeTrabalho: File, relogio: Relogio) {
        pastaDeTrabalho.mkdirs()
        val copia = File(pastaDeTrabalho, "aberto-" + origem.name)
        origem.copyTo(copia, overwrite = true)
        try {
            val servico = BackupServico(banco, relogio, "pc", File(pastaDeTrabalho, "copias"), RegistroDeBackupEmMemoria())
            val lido = try {
                copia.inputStream().use { servico.ler(it) }
            } catch (e: BackupServico.BackupInvalido) {
                val msg = e.message.orEmpty()
                throw Recusado(if (msg.contains("mais nova")) "Este arquivo é de um NKote mais novo. Atualize o NKote do PC." else msg)
            }
            // v0.11: o banco 10 (v0.10) ainda abre: de 10 para 11 só a auditoria ganha a origem (vazia).
            // v0.12: o banco 11 também abre: a hora das movimentações fica vazia.
            if (lido.manifesto.versaoBanco < VERSAO_MINIMA) {
                throw Recusado("Este arquivo é de um NKote mais antigo (banco ${lido.manifesto.versaoBanco}). Atualize o NKote do celular.")
            }
            servico.restaurar(lido)
        } finally {
            File(pastaDeTrabalho, "copias").deleteRecursively()
            copia.delete()
        }
    }
}
