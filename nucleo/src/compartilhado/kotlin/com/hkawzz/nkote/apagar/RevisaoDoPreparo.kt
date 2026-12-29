package com.hkawzz.nkote.apagar

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

// v1.0.0 (regra 7.6, ADR 0026): o que o "Preparar <mês>" confere, a partir da MESMA lista da tela
// A pagar. Assim o total da revisão é, por construção, o "Falta pagar" que aparece depois.

/** A última etapa do Preparar: três partes que somam o "Falta pagar" do mês. */
data class RevisaoDoPreparo(
    /** Contas do próprio mês que já estão lançadas e faltam pagar. */
    val contasJaNoMes: Long,
    /** Contas fixas marcadas no passo 1, que entram ao confirmar. */
    val fixasNovas: Long,
    /** Faturas, crediários e parcelas de empréstimo do próprio mês. */
    val parcelas: Long,
    /** Tudo o que falta pagar de meses anteriores. */
    val deAntes: Long,
) {
    val contasDoMes: Long get() = contasJaNoMes + fixasNovas
    val total: Long get() = contasDoMes + parcelas + deAntes
}

/** O que falta pagar de meses anteriores: só conferência, nada é marcado. */
data class FaltaDeAntes(val atrasadas: List<ItemAPagar>, val aVencer: List<ItemAPagar>, val semVencimento: List<ItemAPagar>) {
    val total: Long get() = (atrasadas + aVencer + semVencimento).sumOf { it.restante }
    val vazio: Boolean get() = atrasadas.isEmpty() && aVencer.isEmpty() && semVencimento.isEmpty()
}

fun ListaAPagar.faltaDeAntes() = FaltaDeAntes(atrasadas.filter { it.referencia != null }, deAntesAVencer, deAntesSemVencimento)

fun ListaAPagar.revisao(valoresDasFixas: Collection<Long>): RevisaoDoPreparo {
    val (contas, parcelas) = (atrasadas + aVencer).filter { it.referencia == null }
        .partition { it.tipo == TipoDeItem.CONTA_FIXA || it.tipo == TipoDeItem.CONTA_AVULSA }
    return RevisaoDoPreparo(contas.sumOf { it.restante }, valoresDasFixas.sum(), parcelas.sumOf { it.restante }, faltaDeAntes().total)
}

private val MESES = listOf("janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro")

/**
 * O texto de uma conta de mês anterior: "10/01/2027 · vence em 40 dias · janeiro de 2027".
 * "Venceu" só aparece quando a data já passou.
 */
fun textoDeAntes(i: ItemAPagar, hoje: LocalDate): String {
    val nomeDoMes = i.referencia?.let { " · ${MESES[it.monthValue - 1]} de ${it.year}" }.orEmpty()
    val venc = i.vencimento ?: return "Sem vencimento$nomeDoMes"
    val dias = ChronoUnit.DAYS.between(hoje, venc)
    val quando = when {
        dias < -1 -> "venceu há ${-dias} dias"
        dias == -1L -> "venceu ontem"
        dias == 0L -> "vence hoje"
        dias == 1L -> "vence amanhã"
        else -> "vence em $dias dias"
    }
    return "%02d/%02d/%d · %s%s".format(Locale.ROOT, venc.dayOfMonth, venc.monthValue, venc.year, quando, nomeDoMes)
}
