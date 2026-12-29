package com.hkawzz.nkote.dominio

/**
 * v1.0.0 (item 5, ADR 0056): a digitação de valor "igual aos bancos", a mesma no celular e no PC.
 *
 * O campo começa em 0,00 e cada dígito entra pela direita, sem digitar vírgula:
 * 1, 2, 3, 4 mostra 0,01 → 0,12 → 1,23 → 12,34. Apagar tira o último dígito.
 * Colar um valor já escrito ("1.234,56", "1234,56", "1234.56", "R$ 1.234,56") troca o valor
 * inteiro por ele. O sinal fica com o campo (o botão "+/−"); aqui só entra o número.
 */
object DigitacaoDeValor {

    /**
     * O valor depois de uma mudança no campo.
     *
     * [exibido] é o que o campo mostrava (ex.: "1,23", sem sinal) e [novo] é o texto que o campo
     * entregou depois da tecla, do apagar ou do colar. Devolve os centavos, ou `null` para recusar
     * a mudança (passou do limite de [Dinheiro.LIMITE_CENTAVOS]). Um valor negativo só volta quando
     * um valor negativo foi colado ("-12,50"); quem chama decide se o campo aceita o sinal.
     */
    fun aplicar(exibido: String, novo: String): Long? {
        val colado = trechoColado(exibido, novo)
        lerColado(colado)?.let { return it }
        // Um valor escrito que não dá para ler (grande demais, 3 casas) é recusado, e não vira dígitos soltos.
        if (pareceValorEscrito(colado)) return null
        val digitos = novo.filter { it.isDigit() }.trimStart('0')
        if (digitos.isEmpty()) return 0L
        if (digitos.length > Dinheiro.LIMITE_CENTAVOS.toString().length) return null
        val valor = digitos.toLong()
        return if (valor > Dinheiro.LIMITE_CENTAVOS) null else valor
    }

    /**
     * O trecho que entrou de uma vez: o que veio depois do texto antigo, ou o texto todo quando
     * a seleção inteira foi trocada. Apagar (o novo é o começo do antigo) não é colar.
     */
    private fun trechoColado(exibido: String, novo: String): String = when {
        novo.length > exibido.length && novo.startsWith(exibido) -> novo.substring(exibido.length)
        exibido.startsWith(novo) -> ""
        else -> novo
    }

    /**
     * Lê um valor colado, ou `null` se o trecho não tem cara de valor escrito (sem vírgula nem
     * ponto, ele é só mais dígitos e segue a digitação normal). Aceita o padrão brasileiro
     * ([Dinheiro.ler]) e o ponto decimal de planilhas e sites ("1234.56", "1,234.56").
     */
    fun lerColado(trecho: String): Long? {
        val t = trecho.trim()
        if (t.length < 2 || (',' !in t && '.' !in t)) return null
        Dinheiro.ler(t)?.let { return it }
        val m = PONTO_DECIMAL.matchEntire(t.replace("R$", "").replace(" ", "").replace(" ", "")) ?: return null
        val negativo = m.groupValues[1] == "-"
        val inteira = m.groupValues[2].replace(",", "")
        if (inteira.length > 9) return null
        val total = inteira.toLong() * 100 + m.groupValues[3].padEnd(2, '0').toLong()
        if (total > Dinheiro.LIMITE_CENTAVOS) return null
        return if (negativo) -total else total
    }

    private fun pareceValorEscrito(trecho: String): Boolean {
        val t = trecho.trim()
        return t.length >= 2 && (',' in t || '.' in t) && t.any { it.isDigit() } && VALOR_ESCRITO.matches(t)
    }

    private val VALOR_ESCRITO = Regex("""^-?\s*(R\$)?[\s\u00A0]*[\d.,]+$""")

    /** "1234.56", "1,234.5", "-12.50": ponto como separador decimal, com 1 ou 2 casas. */
    private val PONTO_DECIMAL = Regex("""^(-?)(\d{1,3}(?:,\d{3})+|\d+)\.(\d{1,2})$""")
}
