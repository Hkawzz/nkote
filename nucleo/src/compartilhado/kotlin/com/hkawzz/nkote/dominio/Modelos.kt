package com.hkawzz.nkote.dominio

import java.time.LocalDate

// Modelos do domínio: Kotlin puro, sem Android e sem banco de dados.
// São eles que as regras financeiras (Saldos.kt, Validacao.kt) usam e que os testes exercitam.
// Todos os valores em dinheiro são CENTAVOS (Long). Ver docs/regras-financeiras.md.

/** Natureza da conta: define como ela entra nos cálculos (regras, seção 2). */
enum class Natureza(val rotulo: String) {
    /** Pix, dinheiro físico, bancos. Forma o "Dinheiro próprio". */
    PROPRIO("Dinheiro próprio"),

    /** VA e VR. Nunca entra no disponível. */
    BENEFICIO("Benefício"),

    /** Cartão de crédito. Telas na v0.4; a v0.1 só reserva a natureza. */
    CARTAO("Cartão de crédito"),

    /** Credor de carnê/boleto parcelado, sem limite. Telas na v0.4. */
    CREDIARIO("Crediário"),

    /** v0.5: pessoa ou instituição de quem peguei dinheiro (eu devo). */
    EMPRESTIMO_RECEBIDO("Empréstimo recebido"),

    /** v0.5: pessoa a quem emprestei (me deve). */
    EMPRESTIMO_CONCEDIDO("Empréstimo concedido"),

    /**
     * v0.8 (R2, ADR 0032): a conta interna de um objetivo. Dinheiro seu, guardado: entra no
     * Saldo total e no Guardado, nunca no Saldo disponível. NÃO é meio de pagamento.
     */
    CAIXINHA("Caixinha"),
    ;

    /** v0.8: dinheiro seu (contas próprias e caixinhas): Saldo total e fluxo. */
    val ehDinheiroProprio: Boolean get() = this == PROPRIO || this == CAIXINHA

    /** v0.8 (R2): as únicas contas que pagam, recebem e aparecem nas listas de "pagar com" e "conta". */
    val ehMeioDePagamento: Boolean get() = this == PROPRIO || this == BENEFICIO

    /** Só cartão e crediário (telas de cartões, faturas e Análises de crédito). */
    val ehCredito: Boolean get() = this == CARTAO || this == CREDIARIO

    /** v0.5: o ponto único de verdade da integridade (ADR 0022): cartão, crediário e empréstimos. */
    val ehContaDeTerceiros: Boolean get() = ehCredito || ehEmprestimo

    val ehEmprestimo: Boolean get() = this == EMPRESTIMO_RECEBIDO || this == EMPRESTIMO_CONCEDIDO

    companion object {
        /** Naturezas que a interface da v0.1 permite escolher. */
        val disponiveisNaV01 = listOf(PROPRIO, BENEFICIO)
    }
}

enum class TipoBeneficio(val rotulo: String) {
    VA("Vale-alimentação"),
    VR("Vale-refeição"),
    OUTRO("Outro benefício"),
}

enum class TipoMovimentacao(val rotulo: String) {
    ENTRADA("Entrada"),
    DESPESA("Despesa"),
    TRANSFERENCIA("Transferência"),
    AJUSTE("Ajuste"),
    ;

    /** Só entradas e despesas têm categoria. */
    val temCategoria: Boolean get() = this == ENTRADA || this == DESPESA
}

data class Conta(
    val id: String,
    val nome: String,
    val natureza: Natureza,
    val tipoBeneficio: TipoBeneficio? = null,
    /** Saldo na data do saldo inicial. NÃO é uma entrada. */
    val saldoInicial: Long,
    val dataSaldoInicial: LocalDate,
    val icone: String? = null,
    /** Cor em ARGB, opcional. */
    val cor: Long? = null,
    val arquivada: Boolean = false,
    // Contas de crédito (v0.4). Cartão: fechamento e vencimento obrigatórios; limite opcional.
    val limite: Long? = null,
    val diaFechamento: Int? = null,
    val diaVencimento: Int? = null,
) {
    val ehCredito: Boolean get() = natureza.ehCredito
    val ehContaDeTerceiros: Boolean get() = natureza.ehContaDeTerceiros
    /** v0.8 (R2): conta própria ou de benefício (nunca caixinha nem conta de terceiros). */
    val ehMeioDePagamento: Boolean get() = natureza.ehMeioDePagamento
}

data class Categoria(
    val id: String,
    val nome: String,
    /** Preenchido só nas categorias do sistema (que não podem ser excluídas). */
    val codigoSistema: String? = null,
    val arquivada: Boolean = false,
    /** Nome do ícone (v0.4). Null = ainda sem aparência. */
    val icone: String? = null,
    /** Cor em ARGB (v0.4). */
    val cor: Long? = null,
) {
    val ehDoSistema: Boolean get() = codigoSistema != null
}

data class Movimentacao(
    val id: String,
    val tipo: TipoMovimentacao,
    val data: LocalDate,
    /**
     * Valor em centavos.
     * - ENTRADA, DESPESA e TRANSFERENCIA: sempre positivo.
     * - AJUSTE: positivo aumenta o saldo, negativo diminui.
     */
    val valor: Long,
    /** Conta da movimentação. Na transferência, é a conta de ORIGEM. */
    val contaId: String,
    /** Só na transferência: a conta de destino. */
    val contaDestinoId: String? = null,
    /** Só em entradas e despesas. */
    val categoriaId: String? = null,
    /** Descrição livre. No ajuste, é o motivo. */
    val descricao: String = "",
    /** v0.12 (ADR 0045): a hora do lançamento (vazia = sem hora). Só mostra e ordena. */
    val hora: java.time.LocalTime? = null,
)

/** v0.12 (ADR 0045): a hora guardada em minutos desde a meia-noite (0 a 1439). */
object Horas {
    fun paraMinutos(h: java.time.LocalTime?): Int? = h?.let { it.hour * 60 + it.minute }
    fun deMinutos(m: Int?): java.time.LocalTime? = m?.takeIf { it in 0..1439 }?.let { java.time.LocalTime.of(it / 60, it % 60) }
    /** "14:32". */
    fun formatar(h: java.time.LocalTime): String = "%02d:%02d".format(h.hour, h.minute)
    /** Lê "14:32", "1432" ou "9:05"; vazio = sem hora (null); inválido = [INVALIDA]. */
    fun ler(texto: String): java.time.LocalTime? {
        val t = texto.trim()
        if (t.isEmpty()) return null
        val digitos = t.filter { it.isDigit() }
        val (h, m) = when {
            ':' in t -> t.substringBefore(':').trim().toIntOrNull() to t.substringAfter(':').trim().toIntOrNull()
            digitos.length == 4 && digitos == t -> digitos.take(2).toInt() to digitos.drop(2).toInt()
            digitos.length in 1..2 && digitos == t -> digitos.toInt() to 0
            else -> null to null
        }
        if (h == null || m == null || h !in 0..23 || m !in 0..59) return INVALIDA
        return java.time.LocalTime.of(h, m)
    }
    /** Marca de "hora inválida" devolvida por [ler] (23:59:59.999999999, que nunca é digitada). */
    val INVALIDA: java.time.LocalTime = java.time.LocalTime.MAX

    /**
     * Ordem dentro de um dia (v0.12): da mais recente para a mais antiga; as sem hora no fim do
     * dia. No empate, o que foi lançado por último primeiro (como antes da v0.12).
     */
    fun <T> ordemNoDia(hora: (T) -> java.time.LocalTime?): Comparator<T> =
        compareBy<T> { if (hora(it) == null) 1 else 0 }.thenByDescending { hora(it) }
}

/** Códigos das categorias criadas pelo sistema. */
object CategoriasDoSistema {
    const val ENCARGOS_FINANCEIROS = "ENCARGOS_FINANCEIROS"
    /** v0.5: receita dos juros de empréstimos concedidos (regra 6E.5). */
    const val JUROS_RECEBIDOS = "JUROS_RECEBIDOS"
    /** v0.8 (R2): receita dos rendimentos das caixinhas (regra 6G.2). */
    const val RENDIMENTOS = "RENDIMENTOS"
}
