package com.hkawzz.nkote.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** v1.0.0 (item 5): a digitação "igual aos bancos", a mesma no celular e no PC. */
class DigitacaoDeValorTest {
    /** Digita [teclas] uma por uma, como o campo faz: o texto exibido mais a tecla no fim. */
    private fun digitar(teclas: String, inicio: Long = 0): List<String> {
        var valor = inicio
        return teclas.map { tecla ->
            val exibido = Dinheiro.formatarSemSimbolo(valor)
            valor = DigitacaoDeValor.aplicar(exibido, exibido + tecla) ?: valor
            Dinheiro.formatarSemSimbolo(valor)
        }
    }

    private fun apagar(valor: Long): Long {
        val exibido = Dinheiro.formatarSemSimbolo(valor)
        return DigitacaoDeValor.aplicar(exibido, exibido.dropLast(1))!!
    }

    @Test fun `cada digito entra pela direita`() {
        assertEquals(listOf("0,01", "0,12", "1,23", "12,34"), digitar("1234"))
        assertEquals(listOf("0,05", "0,50", "5,00", "50,00", "500,00", "5.000,00"), digitar("500000"))
    }

    @Test fun `virgula e ponto digitados nao mudam nada`() {
        assertEquals(listOf("0,01", "0,01", "0,12", "0,12"), digitar("1,2."))
    }

    @Test fun `letras sao ignoradas`() {
        assertEquals(listOf("0,00", "0,07"), digitar("a7"))
    }

    @Test fun `apagar tira o ultimo digito`() {
        assertEquals(123L, apagar(1_234))
        assertEquals(10L, apagar(100))
        assertEquals(0L, apagar(5))
        assertEquals(0L, apagar(0))
    }

    @Test fun `trocar tudo por um digito recomeca`() {
        assertEquals(5L, DigitacaoDeValor.aplicar("1.234,56", "5"))
    }

    @Test fun `colar valor escrito troca o valor inteiro`() {
        assertEquals(123_456L, DigitacaoDeValor.aplicar("0,00", "0,001.234,56"))
        assertEquals(123_456L, DigitacaoDeValor.aplicar("5,00", "5,001234,56"))
        assertEquals(123_456L, DigitacaoDeValor.aplicar("5,00", "5,001234.56"))
        assertEquals(123_456L, DigitacaoDeValor.aplicar("5,00", "5,00R$ 1.234,56"))
        assertEquals(123_456L, DigitacaoDeValor.aplicar("5,00", "5,001,234.56"))
        assertEquals(1_250L, DigitacaoDeValor.aplicar("0,00", "12,5"))
        assertEquals(150L, DigitacaoDeValor.aplicar("0,00", "1.5"))
        // Com a seleção inteira trocada pelo colado.
        assertEquals(123_456L, DigitacaoDeValor.aplicar("9,99", "1.234,56"))
        // Colar só dígitos segue a digitação normal.
        assertEquals(12L, DigitacaoDeValor.aplicar("0,00", "0,0012"))
    }

    @Test fun `colar valor negativo devolve negativo`() {
        assertEquals(-1_250L, DigitacaoDeValor.aplicar("0,00", "0,00-12,50"))
        assertEquals(-1_250L, DigitacaoDeValor.aplicar("0,00", "-12.50"))
    }

    @Test fun `limite de R$ 999 milhoes`() {
        val noLimite = Dinheiro.formatarSemSimbolo(Dinheiro.LIMITE_CENTAVOS)
        assertNull(DigitacaoDeValor.aplicar(noLimite, noLimite + "9"))
        assertEquals(listOf("999.999.999,99"), digitar("9", inicio = Dinheiro.LIMITE_CENTAVOS))
        assertNull(DigitacaoDeValor.aplicar("0,00", "0,001.000.000.000,00"))
        assertNull(DigitacaoDeValor.aplicar("0,00", "0,001000000000.00"))
        // Grande demais, mas com poucos dígitos: recusado, e não lido como dígitos soltos.
        assertNull(DigitacaoDeValor.aplicar("0,00", "0,001.000.000.000"))
        assertNull(DigitacaoDeValor.aplicar("0,00", "0,0012,345"))
        assertEquals(Dinheiro.LIMITE_CENTAVOS, DigitacaoDeValor.aplicar("0,00", "999.999.999,99"))
    }
}
