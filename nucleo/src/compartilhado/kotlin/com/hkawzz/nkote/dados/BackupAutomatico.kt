package com.hkawzz.nkote.dados

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =====================================================================================
// Backup automático (v0.8, V2, regra 6G.6, ADR 0034). Esta parte não conhece o Android:
// ela grava o backup numa [PastaDeBackup], guarda só os últimos 7 da série automática
// (nunca apaga os manuais) e registra o resultado. O WorkManager e a pasta do seletor do
// Android ficam no pacote `backup`.
// =====================================================================================

enum class FrequenciaBackup(val rotulo: String, val dias: Long) {
    DIARIO("Diário", 1),
    SEMANAL("Semanal", 7),
    MENSAL("Mensal", 30),
}

data class ConfiguracaoBackup(
    val pastaUri: String?,
    val frequencia: FrequenciaBackup,
    val ultimoEm: Long?,
    /** true = deu certo, false = falhou, null = nunca rodou. */
    val ultimoOk: Boolean?,
    val ultimaMensagem: String?,
) {
    val falhou: Boolean get() = ultimoOk == false
}

/** Um arquivo numa pasta de backup. */
data class ArquivoDeBackup(val nome: String, val id: String)

/** A pasta escolhida pelo usuário (no Android, uma pasta do seletor; nos testes, uma pasta temporária). */
interface PastaDeBackup {
    fun listar(): List<ArquivoDeBackup>
    fun criar(nome: String): OutputStream
    fun apagar(arquivo: ArquivoDeBackup)

    /** v0.13 (item 6): lê um arquivo da pasta (a conferência do backup). */
    fun ler(arquivo: ArquivoDeBackup): ByteArray = throw UnsupportedOperationException("Esta pasta não sabe ler arquivos.")
}

class BackupAutomaticoServico(
    private val banco: NkPayBanco,
    private val relogio: Relogio,
    private val backup: BackupServico,
) {
    private val dao = banco.configuracaoBackupDao()

    companion object {
        /** Prefixo da série automática: só esses arquivos entram na contagem dos 7. */
        const val PREFIXO = "nkote-auto-"
        const val MANTER = 7
    }

    private fun ConfiguracaoBackupEntidade.paraDominio() = ConfiguracaoBackup(
        pastaUri, runCatching { FrequenciaBackup.valueOf(frequencia) }.getOrDefault(FrequenciaBackup.DIARIO),
        ultimoEm, ultimoResultado?.let { it == "OK" }, ultimaMensagem,
    )

    private fun padrao() = ConfiguracaoBackupEntidade(ConfiguracaoBackupEntidade.UNICA, null, FrequenciaBackup.DIARIO.name, null, null, null, relogio.agora())

    fun observar(): Flow<ConfiguracaoBackup> = dao.observar().map { (it ?: padrao()).paraDominio() }
    suspend fun atual(): ConfiguracaoBackup = (dao.buscar() ?: padrao()).paraDominio()

    suspend fun escolherPasta(uri: String) {
        val c = dao.buscar() ?: padrao()
        dao.salvar(c.copy(pastaUri = uri, atualizadoEm = relogio.agora()))
    }

    suspend fun mudarFrequencia(f: FrequenciaBackup) {
        val c = dao.buscar() ?: padrao()
        dao.salvar(c.copy(frequencia = f.name, atualizadoEm = relogio.agora()))
    }

    private suspend fun registrar(ok: Boolean, mensagem: String?) {
        val c = dao.buscar() ?: padrao()
        val agora = relogio.agora()
        dao.salvar(c.copy(ultimoEm = agora, ultimoResultado = if (ok) "OK" else "FALHA", ultimaMensagem = mensagem, atualizadoEm = agora))
    }

    fun nomeDoArquivo(): String =
        PREFIXO + SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.ROOT).format(Date(relogio.agora())) + BackupServico.EXTENSAO

    /**
     * Grava um backup na [pasta] e apaga os mais antigos da série automática além dos 7.
     * Nunca lança: o resultado (e a mensagem, se falhar) fica registrado para a Início avisar.
     * @return true se deu certo.
     */
    suspend fun executar(pasta: PastaDeBackup?): Boolean {
        if (pasta == null) {
            registrar(false, "Escolha a pasta do backup automático em Mais → Backup.")
            return false
        }
        return try {
            val nome = nomeDoArquivo()
            pasta.criar(nome).use { backup.exportar(it, incluirRascunhos = true) }
            // v0.13 (item 6, ADR 0051): a ficha com os números do app, para a conferência. Se não
            // gravar, o backup continua valendo (a conferência dele sai "parcial").
            runCatching {
                val ficha = fichaDoBanco(banco, relogio, nome)
                pasta.criar(FichaDoBackup.nomeDaFicha(nome)).use { it.write(FichaDoBackup.json.encodeToString(FichaDoBackup.serializer(), ficha).encodeToByteArray()) }
            }
            // Só os .nkote contam nos 7; a ficha de um backup apagado vai junto.
            val todos = pasta.listar()
            val fichas = todos.filter { it.nome.startsWith(PREFIXO) && it.nome.endsWith(".json") }.associateBy { it.nome }
            todos.filter { it.nome.startsWith(PREFIXO) && it.nome.endsWith(BackupServico.EXTENSAO) }.sortedByDescending { it.nome }.drop(MANTER).forEach {
                pasta.apagar(it)
                fichas[FichaDoBackup.nomeDaFicha(it.nome)]?.let { f -> runCatching { pasta.apagar(f) } }
            }
            registrar(true, null)
            true
        } catch (e: Exception) {
            registrar(false, "Não foi possível gravar na pasta escolhida (${e.message ?: e.javaClass.simpleName}). Confira a pasta e o espaço livre.")
            false
        }
    }
}
