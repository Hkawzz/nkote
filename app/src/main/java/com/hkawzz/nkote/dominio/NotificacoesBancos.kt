package com.hkawzz.nkote.dominio

import java.text.Normalizer

// =====================================================================================
// v0.9 (item 10, ADR 0037 e 0038): leitura das notificações do Mercado Pago e do Bradesco.
// Kotlin puro: recebe título e texto e devolve o que a notificação diz (ou nada). Os modelos
// ficam numa lista só, fácil de acrescentar. Nada aqui grava ou mexe em saldo.
// =====================================================================================

enum class BancoNotificacao(val rotulo: String, val pacotesPadrao: List<String>) {
    MERCADO_PAGO("Mercado Pago", listOf("com.mercadopago.wallet")),
    BRADESCO("Bradesco", listOf("com.bradesco")),
}

/** O que a notificação diz sobre o dinheiro. "Própria" = entre contas do próprio dono. */
enum class SentidoNotificacao(val ehSaida: Boolean) {
    ENTRADA(false),
    SAIDA(true),
    ENTRADA_PROPRIA(false),
    SAIDA_PROPRIA(true),
}

/** Um modelo conhecido: o título exato, a expressão do texto (ou do título) e o sentido. */
data class ModeloNotificacao(
    val id: String,
    val banco: BancoNotificacao,
    /** Título exato; null = qualquer título (o valor pode estar nele). */
    val titulo: Regex,
    val texto: Regex,
    val sentido: SentidoNotificacao,
    /** De onde vem o valor: grupo "valor" no título ou no texto. */
    val valorNoTitulo: Boolean = false,
    /** Sempre entre contas do próprio dono (ex.: "Você depositou"). */
    val sempreProprio: Boolean = false,
)

/** O resultado da leitura de uma notificação reconhecida. */
data class LeituraNotificacao(
    val modelo: String,
    val banco: BancoNotificacao,
    val sentido: SentidoNotificacao,
    val valor: Long,
    /** Nome da contraparte como veio (null quando a notificação não diz). */
    val contraparte: String?,
)

object NotificacoesBancos {
    private const val VALOR = """R\$\s?(?<valor>\d{1,3}(?:\.\d{3})*,\d{2})"""

    /** Os modelos conhecidos (formatos coletados pelo dono em 24/11/2026). Novos entram aqui. */
    val modelos: List<ModeloNotificacao> = listOf(
        ModeloNotificacao(
            "bradesco-pix-recebido", BancoNotificacao.BRADESCO, Regex("""^Pix recebido$"""),
            Regex("""^Você recebeu um Pix de $VALOR de (?<nome>.+?)\.?$"""), SentidoNotificacao.ENTRADA,
        ),
        ModeloNotificacao(
            "bradesco-pix-enviado", BancoNotificacao.BRADESCO, Regex("""^Pix enviado$"""),
            Regex("""^Você enviou um Pix de $VALOR (?:pra|para) (?<nome>.+?)\.?$"""), SentidoNotificacao.SAIDA,
        ),
        ModeloNotificacao(
            "mercadopago-pix-recebido", BancoNotificacao.MERCADO_PAGO, Regex("""^Você recebeu $VALOR$"""),
            Regex("""^O valor que (?<nome>.+?) te transferiu via Pix"""), SentidoNotificacao.ENTRADA, valorNoTitulo = true,
        ),
        ModeloNotificacao(
            "mercadopago-deposito-proprio", BancoNotificacao.MERCADO_PAGO, Regex("""^Seu dinheiro já está disponível$"""),
            Regex("""^Você depositou $VALOR via Pix"""), SentidoNotificacao.ENTRADA_PROPRIA, sempreProprio = true,
        ),
    )

    /**
     * Valor brasileiro ("1.234,56") em centavos, SEM Double. null se não for um valor válido.
     */
    fun centavos(texto: String): Long? {
        val m = Regex("""^(\d{1,3}(?:\.\d{3})*|\d+),(\d{2})$""").find(texto.trim()) ?: return null
        val reais = m.groupValues[1].replace(".", "").toLongOrNull() ?: return null
        return reais * 100 + m.groupValues[2].toLong()
    }

    /** O primeiro "R$ x,xx" de um texto, em centavos (para "Lançar a partir desta"). */
    fun primeiroValor(texto: String): Long? =
        Regex(VALOR).find(texto)?.groups?.get("valor")?.value?.let { centavos(it) }

    /** Nome comparável: sem acentos, minúsculas e espaços simples ("Da  Silva" = "da silva"). */
    fun normalizarNome(nome: String): String =
        Normalizer.normalize(nome, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .lowercase().replace(Regex("\\s+"), " ").trim()

    fun mesmoNome(a: String?, b: String?): Boolean =
        a != null && b != null && normalizarNome(a).isNotEmpty() && normalizarNome(a) == normalizarNome(b)

    /**
     * Lê uma notificação do [banco]. [titular] é o nome do dono como aparece nos bancos: Pix
     * para ou de si mesmo vira movimento entre contas próprias. null = não reconhecida.
     */
    fun ler(banco: BancoNotificacao, titulo: String, texto: String, titular: String?): LeituraNotificacao? {
        val t = titulo.trim()
        val x = texto.trim().replace(Regex("\\s+"), " ")
        for (m in modelos.filter { it.banco == banco }) {
            val mt = m.titulo.find(t) ?: continue
            val mx = m.texto.find(x) ?: continue
            val bruto = (if (m.valorNoTitulo) mt else mx).groups["valor"]?.value ?: continue
            val valor = centavos(bruto)?.takeIf { it > 0 } ?: continue
            val nome = runCatching { mx.groups["nome"]?.value?.trim() }.getOrNull()
            val proprio = m.sempreProprio || mesmoNome(nome, titular)
            val sentido = when {
                !proprio -> m.sentido
                m.sentido.ehSaida -> SentidoNotificacao.SAIDA_PROPRIA
                else -> SentidoNotificacao.ENTRADA_PROPRIA
            }
            return LeituraNotificacao(m.id, banco, sentido, valor, nome)
        }
        return null
    }

    /** Janela do pareamento de uma saída com uma entrada (em qualquer ordem). */
    const val JANELA_PAREAMENTO_MS = 10 * 60 * 1000L
}
