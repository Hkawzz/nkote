package com.hkawzz.nkote.rascunhos

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

// Rascunhos (PC 0.3.0, ADR 0006 do PC; no :nucleo desde a v0.13, ADR 0053 do celular). Um JSON por rascunho,
// no PC em %LOCALAPPDATA%\NKote\rascunhos\ e no celular na pasta interna do app. Nunca vai para a pasta da
// sincronização, para o banco nem para a auditoria. No celular, vai dentro do backup (.nkote).

/** Paleta da caneta: as cores do NKote (branco, lilás, verde de entrada, rosa de despesa, amarelo, cinza). */
object CoresDoRascunho {
    const val BRANCO = 0xFFFAFAFAL
    const val LILAS = 0xFFA78BFAL
    const val VERDE = 0xFF4ADE80L
    const val ROSA = 0xFFFB7185L
    const val AMARELO = 0xFFFACC15L
    const val CINZA = 0xFFA1A1AAL
    val todas = listOf(BRANCO to "Branco", LILAS to "Lilás", VERDE to "Verde", ROSA to "Rosa", AMARELO to "Amarelo", CINZA to "Cinza")
}

/** Um item da folha. As posições são da folha (não da tela): mudam com o zoom só na hora de desenhar. */
@Serializable
sealed interface ItemDoRascunho {
    val id: String
    fun movido(dx: Float, dy: Float): ItemDoRascunho
}

/** Traço livre da caneta ou do marca-texto: [pontos] = x0, y0, x1, y1… */
@Serializable
@SerialName("traco")
data class Traco(
    override val id: String,
    val pontos: List<Float>,
    val cor: Long,
    val espessura: Float,
    val marcaTexto: Boolean = false,
) : ItemDoRascunho {
    override fun movido(dx: Float, dy: Float) = copy(pontos = pontos.mapIndexed { i, v -> if (i % 2 == 0) v + dx else v + dy })
}

@Serializable
@SerialName("texto")
data class CaixaDeTexto(
    override val id: String,
    val x: Float,
    val y: Float,
    val texto: String,
    val cor: Long = CoresDoRascunho.BRANCO,
) : ItemDoRascunho {
    override fun movido(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
}

/** Seta (com [ponta]) ou linha (sem). */
@Serializable
@SerialName("seta")
data class Seta(
    override val id: String,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val cor: Long,
    val espessura: Float,
    val ponta: Boolean = true,
) : ItemDoRascunho {
    override fun movido(dx: Float, dy: Float) = copy(x1 = x1 + dx, y1 = y1 + dy, x2 = x2 + dx, y2 = y2 + dy)
}

/**
 * Cartão com um número do app ([chave], ver [NumerosDoApp]). Sem [valorFixado], mostra o valor de agora
 * (muda com a sincronização); fixado, mostra o valor congelado e a data [fixadoEm].
 * [valorNaInsercao] é mostrado se o número sumiu do app (ex.: a conta foi arquivada).
 */
@Serializable
@SerialName("numero")
data class CartaoDeNumero(
    override val id: String,
    val x: Float,
    val y: Float,
    val chave: String,
    val rotulo: String,
    val valorNaInsercao: Long,
    val valorFixado: Long? = null,
    val fixadoEm: Long? = null,
) : ItemDoRascunho {
    override fun movido(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
}

/** Onde a folha estava (rolagem e zoom), para abrir de novo no mesmo lugar. */
@Serializable
data class VisaoDaFolha(val x: Float = 0f, val y: Float = 0f, val zoom: Float = 1f)

@Serializable
data class Rascunho(
    /** Versão do FORMATO do arquivo (para mudanças futuras). */
    val versao: Int = FORMATO_DO_RASCUNHO,
    val id: String,
    val nome: String,
    val criadoEm: Long,
    val editadoEm: Long,
    val itens: List<ItemDoRascunho> = emptyList(),
    val grade: Boolean = true,
    val visao: VisaoDaFolha = VisaoDaFolha(),
)

const val FORMATO_DO_RASCUNHO = 1

/** Uma linha da lista à esquerda. [problema] != null: o arquivo não abre (e nunca é sobrescrito). */
data class EntradaDeRascunho(val id: String, val nome: String, val editadoEm: Long, val problema: String? = null)

sealed interface LeituraDeRascunho {
    data class Ok(val rascunho: Rascunho) : LeituraDeRascunho
    data class Problema(val mensagem: String) : LeituraDeRascunho
}

/** Um rascunho excluído: os arquivos foram para `excluidos\`; [desfazer] os traz de volta. */
data class Exclusao(val id: String, val movidos: List<Pair<File, File>>)

/**
 * Os arquivos dos rascunhos. Grava primeiro num `.tmp` e depois troca; antes de trocar, guarda as 3
 * versões anteriores (`.bak1` a mais nova, `.bak3` a mais antiga). Um arquivo que não abriu (corrompido
 * ou de um formato mais novo) nunca é sobrescrito nem apagado. Excluir só move para `excluidos\`.
 */
class ArquivosDeRascunho(val pasta: File, private val agora: () -> Long = System::currentTimeMillis) {
    private val comProblema = mutableSetOf<String>()

    fun arquivo(id: String) = File(pasta, "$id.json")
    private fun copia(id: String, n: Int) = File(pasta, "$id.json.bak$n")
    val excluidos: File get() = File(pasta, "excluidos")

    /** Mais recentes primeiro. */
    fun listar(): List<EntradaDeRascunho> =
        pasta.listFiles { f -> f.isFile && f.name.endsWith(".json") }.orEmpty().map { f ->
            val id = f.name.removeSuffix(".json")
            when (val l = ler(id)) {
                is LeituraDeRascunho.Ok -> EntradaDeRascunho(id, l.rascunho.nome, l.rascunho.editadoEm)
                is LeituraDeRascunho.Problema -> EntradaDeRascunho(id, f.name, f.lastModified(), l.mensagem)
            }
        }.sortedByDescending { it.editadoEm }

    fun ler(id: String): LeituraDeRascunho {
        val f = arquivo(id)
        val texto = runCatching { f.readText() }.getOrElse { return problema(id, "O arquivo não pôde ser lido (${it.message}).") }
        val versao = runCatching { json.parseToJsonElement(texto).jsonObject["versao"]?.jsonPrimitive?.int }.getOrNull()
            ?: return problema(id, "O arquivo está corrompido. Ele não foi aberto nem apagado: as versões anteriores estão ao lado dele (.bak1 a .bak3).")
        if (versao > FORMATO_DO_RASCUNHO) return problema(id, "Este rascunho foi salvo por um NKote mais novo (formato $versao). Atualize o NKote do PC para abrir; o arquivo não foi alterado.")
        return runCatching { LeituraDeRascunho.Ok(json.decodeFromString(Rascunho.serializer(), texto).copy(id = id)) }
            .getOrElse { problema(id, "O arquivo está corrompido. Ele não foi aberto nem apagado: as versões anteriores estão ao lado dele (.bak1 a .bak3).") }
            .also { if (it is LeituraDeRascunho.Ok) comProblema -= id }
    }

    private fun problema(id: String, m: String): LeituraDeRascunho { comProblema += id; return LeituraDeRascunho.Problema(m) }

    /** @return false se o arquivo deste id não abriu (não é sobrescrito). */
    fun gravar(r: Rascunho): Boolean {
        if (r.id in comProblema) return false
        pasta.mkdirs()
        val f = arquivo(r.id)
        val bytes = json.encodeToString(Rascunho.serializer(), r).toByteArray()
        if (f.exists() && f.readBytes().contentEquals(bytes)) return true
        val tmp = File(pasta, "${r.id}.json.tmp")
        tmp.writeBytes(bytes)
        if (f.exists()) {
            for (n in 2 downTo 1) copia(r.id, n).takeIf { it.exists() }?.let { mover(it, copia(r.id, n + 1)) }
            Files.copy(f.toPath(), copia(r.id, 1).toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        mover(tmp, f)
        return true
    }

    fun novo(nome: String = proximoNome()): Rascunho {
        val t = agora()
        return Rascunho(id = novoId(), nome = nome, criadoEm = t, editadoEm = t).also { gravar(it) }
    }

    fun renomear(id: String, nome: String): Boolean {
        val r = (ler(id) as? LeituraDeRascunho.Ok)?.rascunho ?: return false
        return gravar(r.copy(nome = nome.trim().ifEmpty { r.nome }, editadoEm = agora()))
    }

    fun duplicar(id: String): Rascunho? {
        val r = (ler(id) as? LeituraDeRascunho.Ok)?.rascunho ?: return null
        val t = agora()
        return r.copy(id = novoId(), nome = "${r.nome} (cópia)", criadoEm = t, editadoEm = t).also { gravar(it) }
    }

    /** Move o rascunho (e as versões anteriores) para `excluidos\`. Nada é apagado. */
    fun excluir(id: String): Exclusao {
        excluidos.mkdirs()
        val carimbo = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss").format(LocalDateTime.ofInstant(Instant.ofEpochMilli(agora()), ZoneId.systemDefault()))
        val origens = listOf(arquivo(id)) + (1..3).map { copia(id, it) }
        val movidos = origens.filter { it.exists() }.map { o ->
            val destino = File(excluidos, o.name.replaceFirst("$id.json", "$id-$carimbo.json"))
            mover(o, destino)
            o to destino
        }
        comProblema -= id
        return Exclusao(id, movidos)
    }

    /** "Desfazer" logo depois de excluir: volta tudo para o lugar (se o lugar ainda está livre). */
    fun desfazer(e: Exclusao): Boolean {
        if (e.movidos.any { (origem, _) -> origem.exists() }) return false
        e.movidos.forEach { (origem, destino) -> if (destino.exists()) mover(destino, origem) }
        return true
    }

    /** v0.13 (ADR 0053): os rascunhos para o backup do celular (nome do arquivo → conteúdo, como estão no disco). */
    fun paraBackup(): Map<String, ByteArray> =
        pasta.listFiles { f -> f.isFile && f.name.endsWith(".json") }.orEmpty().associate { it.name to it.readBytes() }

    /**
     * v0.13: os rascunhos de um backup restaurado. Cada um é gravado como uma edição (o que já existe
     * aqui com o mesmo id fica nas cópias .bak1 a .bak3); os que não abrem são deixados de fora.
     * @return quantos voltaram.
     */
    fun restaurarDoBackup(arquivos: Map<String, ByteArray>): Int = arquivos.count { (nome, bytes) ->
        val id = nome.removeSuffix(".json")
        runCatching {
            val texto = bytes.decodeToString()
            val versao = json.parseToJsonElement(texto).jsonObject["versao"]?.jsonPrimitive?.int ?: return@runCatching false
            if (versao > FORMATO_DO_RASCUNHO) return@runCatching false
            gravar(json.decodeFromString(Rascunho.serializer(), texto).copy(id = id))
        }.getOrDefault(false)
    }

    private fun proximoNome(): String {
        val usados = listar().map { it.nome }.toSet()
        return generateSequence(1) { it + 1 }.map { "Rascunho $it" }.first { it !in usados }
    }

    private fun novoId() = "r-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.ofInstant(Instant.ofEpochMilli(agora()), ZoneId.systemDefault())) +
        "-" + UUID.randomUUID().toString().take(4)

    private fun mover(de: File, para: File) {
        try {
            Files.move(de.toPath(), para.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Exception) {
            Files.move(de.toPath(), para.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        val json = Json { classDiscriminator = "tipo"; ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    }
}

/**
 * Salva [atrasoMs] depois da última mudança ([marcar]); [salvarAgora] salva na hora o que estiver
 * pendente (ao trocar de rascunho, sair da tela ou fechar o app).
 */
class SalvamentoAutomatico(private val escopo: CoroutineScope, private val atrasoMs: Long = 1_000, private val salvar: () -> Unit) {
    private var job: Job? = null
    @Volatile var pendente = false
        private set
    /** A última falha ao gravar (null = gravou). O que falhou continua pendente. */
    @Volatile var erro: String? = null
        private set

    fun marcar() {
        pendente = true
        job?.cancel()
        job = escopo.launch {
            delay(atrasoMs)
            executar()
        }
    }

    fun salvarAgora() {
        job?.cancel()
        executar()
    }

    @Synchronized
    private fun executar() {
        if (!pendente) return
        pendente = false
        try {
            salvar()
            erro = null
        } catch (e: Exception) {
            pendente = true
            erro = e.message ?: e.javaClass.simpleName
        }
    }
}

/** "editado hoje 19:40", "editado ontem 19:40" ou "editado 05/12 19:40". */
fun textoEditado(millis: Long, hoje: java.time.LocalDate = java.time.LocalDate.now()): String {
    val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
    val hora = t.format(DateTimeFormatter.ofPattern("HH:mm"))
    return "editado " + when (t.toLocalDate()) {
        hoje -> "hoje $hora"
        hoje.minusDays(1) -> "ontem $hora"
        else -> t.format(DateTimeFormatter.ofPattern("dd/MM HH:mm"))
    }
}
