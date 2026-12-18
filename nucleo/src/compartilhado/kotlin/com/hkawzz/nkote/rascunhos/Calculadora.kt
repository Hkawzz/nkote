package com.hkawzz.nkote.rascunhos

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

// 0.3.0 (Rascunhos, ADR 0006; % revisto na 0.3.1): a conta escrita numa caixa de texto. Um analisador pequeno e próprio,
// em BigDecimal: nada de eval, script ou biblioteca de expressões. Nada aqui toca no dinheiro do app.

/**
 * Uma linha vista como conta: [prefixo] é o rótulo até o ":" (com os espaços depois dele), mantido
 * como está; [expressao] é a conta; [resultadoEscrito] é o número de um " = 520,00" que já está no fim.
 */
data class ContaNaLinha(val prefixo: String, val expressao: String, val resultadoEscrito: BigDecimal?)

object Calculadora {
    /** O que o botão "=" faz na linha. */
    sealed interface Botao {
        /** Escreve (ou troca) o resultado: [novaLinha] já vem com " = [resultado]" no fim. */
        data class Calcular(val novaLinha: String, val resultado: String) : Botao
        /** "Não dá para dividir por zero": o botão aparece, mas não escreve nada. */
        data object DivisaoPorZero : Botao
    }

    class DivisaoPorZero : ArithmeticException("divisão por zero")

    /**
     * O botão da linha: null se ela não é uma conta ou se o resultado que está no fim já é o certo.
     * Uma linha com o resultado antigo (a conta mudou) ganha o botão de novo, que troca o resultado.
     */
    fun botaoDaLinha(linha: String): Botao? {
        val c = analisarLinha(linha) ?: return null
        val valor = try {
            calcular(c.expressao) ?: return null
        } catch (_: DivisaoPorZero) {
            return Botao.DivisaoPorZero
        }
        if (c.resultadoEscrito != null && c.resultadoEscrito.compareTo(valor) == 0) return null
        val texto = formatar(valor)
        return Botao.Calcular(c.prefixo + c.expressao.trimEnd() + " = " + texto, texto)
    }

    /** Separa rótulo, conta e resultado já escrito. null se não há conta na linha. */
    fun analisarLinha(linha: String): ContaNaLinha? {
        var resto = linha.trimEnd()
        var escrito: BigDecimal? = null
        val igual = resto.lastIndexOf('=')
        if (igual >= 0) {
            escrito = numeroSozinho(resto.substring(igual + 1)) ?: return null
            resto = resto.substring(0, igual).trimEnd()
        }
        val doisPontos = resto.lastIndexOf(':')
        val inicio = if (doisPontos >= 0) (doisPontos + 1).let { i -> i + resto.substring(i).takeWhile { it == ' ' || it == '\t' }.length } else resto.takeWhile { it == ' ' || it == '\t' }.length
        val prefixo = resto.substring(0, inicio)
        val expressao = resto.substring(inicio)
        if (expressao.isBlank() || PARECE_DATA.matches(expressao)) return null
        // Só é conta se analisar inteira e tiver pelo menos uma operação entre dois valores.
        val tk = tokens(expressao) ?: return null
        val analise = try {
            Analisador(tk).analisar() ?: return null
        } catch (_: DivisaoPorZero) {
            return ContaNaLinha(prefixo, expressao, escrito) // tem uma divisão: é conta (o botão avisa)
        }
        if (analise.operacoes == 0) return null
        return ContaNaLinha(prefixo, expressao, escrito)
    }

    /** O valor da conta, com todas as casas (o arredondamento é só no fim), ou null se não é uma conta. */
    fun calcular(expressao: String): BigDecimal? {
        val t = tokens(expressao) ?: return null
        val r = Analisador(t).analisar() ?: return null
        if (r.operacoes == 0) return null
        return r.valor
    }

    /** "1.234,56" (2 casas, metade para cima). */
    fun formatar(valor: BigDecimal): String = formato().format(valor.setScale(2, RoundingMode.HALF_UP))

    /** Um número no formato brasileiro ("1.234,56", "1234,56", "1234", com ou sem R$); null se não for. */
    fun numeroSozinho(texto: String): BigDecimal? {
        val t = tokens(texto) ?: return null
        val sinal = if (t.size == 2 && t[0] == Token.Op('-')) BigDecimal.ONE.negate() else BigDecimal.ONE
        val n = (if (t.size == 2 && t[0] == Token.Op('-')) t[1] else t.singleOrNull()) as? Token.Num ?: return null
        return n.valor * sinal
    }

    private val ptBR: Locale = Locale.forLanguageTag("pt-BR")

    private fun formato() = DecimalFormat("#,##0.00", DecimalFormatSymbols(ptBR)).apply { roundingMode = RoundingMode.HALF_UP }

    /** "14/12" e "14/12/2026" são datas, não divisões. */
    private val PARECE_DATA = Regex("""\s*\d{1,2}/\d{1,2}(/\d{2,4})?\s*""")
    private val NUMERO = Regex("""\d{1,3}(?:\.\d{3})+(?:,\d+)?|\d+(?:,\d+)?""")

    sealed interface Token {
        data class Num(val valor: BigDecimal) : Token
        data class Op(val c: Char) : Token
    }

    /** Quebra a conta em números e sinais; null se aparece qualquer outra coisa. */
    fun tokens(s: String): List<Token>? {
        val r = mutableListOf<Token>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                (c == 'R' || c == 'r') && s.getOrNull(i + 1) == '$' -> i += 2
                c.isDigit() -> {
                    val m = NUMERO.matchAt(s, i) ?: return null
                    val fim = m.range.last + 1
                    // "1.5" e "1.2345" não são números brasileiros.
                    if (fim < s.length && (s[fim] == '.' || s[fim] == ',' || s[fim].isDigit())) return null
                    r += Token.Num(BigDecimal(m.value.replace(".", "").replace(',', '.')))
                    i = fim
                }
                c == '+' || c == '-' || c == '(' || c == ')' || c == '%' -> { r += Token.Op(c); i++ }
                c == '−' -> { r += Token.Op('-'); i++ }
                c == '*' || c == 'x' || c == 'X' || c == '×' || c == '·' -> { r += Token.Op('*'); i++ }
                c == '/' || c == '÷' -> { r += Token.Op('/'); i++ }
                else -> return null
            }
        }
        return r.takeIf { it.isNotEmpty() }
    }

    class Analise(val valor: BigDecimal, val operacoes: Int)

    /**
     * conta := termo (("+" | "-") termo)*
     * termo := fator (("*" | "/") fator)*
     * fator := ("-" | "+") fator | primario "%"*
     * Em "A + B%" e "A - B%" (o termo é só um percentual), o percentual é de A: A ± A × B/100.
     * primario := número | "(" conta ")"
     */
    private class Analisador(private val t: List<Token>) {
        private var i = 0
        private var operacoes = 0
        private val mc = MathContext.DECIMAL128

        fun analisar(): Analise? {
            val v = conta() ?: return null
            if (i != t.size) return null
            return Analise(v, operacoes)
        }

        private fun ve(c: Char) = (t.getOrNull(i) as? Token.Op)?.c == c

        /** Um valor e se ele é um percentual sozinho ("10%", "-10%"), sem vezes nem dividir. */
        private class Parte(val valor: BigDecimal, val percentual: Boolean)

        private fun conta(): BigDecimal? {
            var v = termo()?.valor ?: return null
            while (ve('+') || ve('-')) {
                val soma = ve('+'); i++
                val p = termo() ?: return null
                // 0.3.1: como numa calculadora, "A + B%" e "A - B%" tomam o percentual de A
                // (200 + 10% = 220; 200 - 10% = 180). Fora disso, "10%" vale 0,10.
                val d = if (p.percentual) v.multiply(p.valor, mc) else p.valor
                v = if (soma) v.add(d, mc) else v.subtract(d, mc)
                operacoes++
            }
            return v
        }

        private fun termo(): Parte? {
            val primeiro = fator() ?: return null
            var v = primeiro.valor
            var operou = false
            while (ve('*') || ve('/')) {
                val vezes = ve('*'); i++
                val d = fator()?.valor ?: return null
                v = if (vezes) v.multiply(d, mc) else {
                    if (d.signum() == 0) throw DivisaoPorZero()
                    v.divide(d, mc)
                }
                operacoes++
                operou = true
            }
            return Parte(v, primeiro.percentual && !operou)
        }

        private fun fator(): Parte? {
            if (ve('-')) { i++; return fator()?.let { Parte(it.valor.negate(), it.percentual) } }
            if (ve('+')) { i++; return fator() }
            var v = primario() ?: return null
            var percentual = false
            while (ve('%')) { i++; v = v.divide(CEM, mc); percentual = true }
            return Parte(v, percentual)
        }

        private fun primario(): BigDecimal? {
            val tk = t.getOrNull(i) ?: return null
            if (tk is Token.Num) { i++; return tk.valor }
            if (ve('(')) {
                i++
                val v = conta() ?: return null
                if (!ve(')')) return null
                i++
                return v
            }
            return null
        }

        companion object { val CEM = BigDecimal(100) }
    }
}
