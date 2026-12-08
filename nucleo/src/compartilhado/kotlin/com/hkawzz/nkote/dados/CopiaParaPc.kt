package com.hkawzz.nkote.dados

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =====================================================================================
// v0.10 (etapa B do PC, ADR 0040): o celular deixa uma cópia fresca para o app de PC.
// Sem Android aqui: grava um .nkote "nkote-pc-…" numa PastaDeBackup quando houve alteração
// desde a última cópia, mantém só as 3 mais recentes dessa série e nunca apaga outro arquivo.
// A configuração e o registro ficam no celular (fora do banco: o esquema não muda).
// =====================================================================================

/** Onde o celular guarda a configuração e o resultado da cópia para o PC. */
interface RegistroDaCopiaParaPc {
    var ligada: Boolean
    var pastaUri: String?
    /** Última linha da auditoria já copiada ("quando|id"); null = nunca copiou. */
    var marca: String?
    var ultimaEm: Long?
    /** true = deu certo, false = falhou, null = nunca rodou. */
    var ultimoOk: Boolean?
    var ultimaMensagem: String?
}

class RegistroDaCopiaEmMemoria : RegistroDaCopiaParaPc {
    override var ligada = false
    override var pastaUri: String? = null
    override var marca: String? = null
    override var ultimaEm: Long? = null
    override var ultimoOk: Boolean? = null
    override var ultimaMensagem: String? = null
}

/** O que aconteceu numa tentativa. */
enum class ResultadoCopiaParaPc { DESLIGADA, SEM_ALTERACAO, COPIADA, FALHOU }

class CopiaParaPcServico(
    private val banco: NkPayBanco,
    private val relogio: Relogio,
    private val backup: BackupServico,
    private val registro: RegistroDaCopiaParaPc,
) {
    companion object {
        const val PREFIXO = "nkote-pc-"
        const val MANTER = 3
        /** Subpasta sugerida dentro da pasta do backup automático. */
        const val SUBPASTA = "NKote-PC"
    }

    /** A última linha da auditoria: se não mudou desde a última cópia, não há o que copiar. */
    private suspend fun marcaAtual(): String? = banco.auditoriaDao().listarTodas().firstOrNull()?.let { "${it.quando}|${it.id}" }

    fun nomeDoArquivo(): String =
        PREFIXO + SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.ROOT).format(Date(relogio.agora())) + BackupServico.EXTENSAO

    /**
     * Grava a cópia se a função estiver ligada e houve alteração (ou se [forcar], o "Fazer agora").
     * Nunca lança: falhas ficam registradas e não travam nada.
     */
    suspend fun executar(pasta: PastaDeBackup?, forcar: Boolean = false): ResultadoCopiaParaPc {
        if (!registro.ligada && !forcar) return ResultadoCopiaParaPc.DESLIGADA
        val marca = marcaAtual()
        if (!forcar && marca != null && marca == registro.marca) return ResultadoCopiaParaPc.SEM_ALTERACAO
        if (pasta == null) return falha("Escolha a pasta da cópia para o PC em Mais → Backup.")
        return try {
            pasta.criar(nomeDoArquivo()).use { backup.exportar(it, marcarComoUltimo = false) }
            pasta.listar().filter { it.nome.startsWith(PREFIXO) }.sortedByDescending { it.nome }.drop(MANTER).forEach { pasta.apagar(it) }
            registro.marca = marca
            registro.ultimaEm = relogio.agora()
            registro.ultimoOk = true
            registro.ultimaMensagem = null
            ResultadoCopiaParaPc.COPIADA
        } catch (e: Exception) {
            falha("Não foi possível gravar a cópia para o PC (${e.message ?: e.javaClass.simpleName}).")
        }
    }

    private fun falha(mensagem: String): ResultadoCopiaParaPc {
        registro.ultimaEm = relogio.agora()
        registro.ultimoOk = false
        registro.ultimaMensagem = mensagem
        return ResultadoCopiaParaPc.FALHOU
    }
}
