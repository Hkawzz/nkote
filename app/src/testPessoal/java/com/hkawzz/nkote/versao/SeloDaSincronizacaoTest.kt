package com.hkawzz.nkote.versao

import com.hkawzz.nkote.dados.Presenca
import com.hkawzz.nkote.dados.SincronizacaoEntidade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** v0.13 (item 4, ADR 0049): os textos do selo da Início (dados fictícios). */
class SeloDaSincronizacaoTest {
    private val zona = ZoneId.of("America/Sao_Paulo")
    private fun ms(t: LocalDateTime) = t.atZone(zona).toInstant().toEpochMilli()
    private val agora = ms(LocalDateTime.of(2026, 12, 17, 19, 45))

    private fun estado(resultado: String? = "OK", ultima: LocalDateTime? = LocalDateTime.of(2026, 12, 17, 19, 40), enviado: Long = 7, mensagem: String? = null) =
        SincronizacaoEntidade(
            dispositivoId = "celular-aaaa1111", baseId = "base-1", ligadaEm = 0, ultimoSeqEnviado = enviado, ultimaPosicaoEnviada = 0,
            lotePendente = null, ultimaSincronizacaoEm = ultima?.let(::ms), ultimoResultado = resultado, ultimaMensagem = mensagem, avisos = null, atualizadoEm = 0,
        )

    private fun pc(aplicado: Long, contato: LocalDateTime = LocalDateTime.of(2026, 12, 17, 19, 30), versao: Int = 12, base: String = "base-1") =
        Presenca(dispositivoId = "pc-bbbb2222", baseId = base, versaoBanco = versao, ultimoContato = ms(contato), ultimoSeqEnviado = 3, aplicados = mapOf("celular-aaaa1111" to aplicado))

    private fun selo(e: SincronizacaoEntidade?, vararg p: Presenca) = seloDaSincronizacao(e, p.toList(), agora, versaoLocal = 12, zona = zona)

    @Test fun `desligada nao tem selo`() = assertNull(selo(null))

    @Test fun `o PC ja aplicou tudo`() =
        assertEquals(Selo("Sincronizado · 19:40", Selo.Tipo.OK), selo(estado(), pc(aplicado = 7)))

    @Test fun `nada enviado ainda tambem e sincronizado`() =
        assertEquals("Sincronizado · 19:40", selo(estado(enviado = 0))!!.texto)

    @Test fun `enviado e o PC ainda nao buscou`() {
        assertEquals("Enviado · o PC ainda não buscou", selo(estado(), pc(aplicado = 6))!!.texto)
        assertEquals("Enviado · o PC ainda não buscou", selo(estado())!!.texto)
        // A presença de outra base (de antes de religar) não conta.
        assertEquals("Enviado · o PC ainda não buscou", selo(estado(), pc(aplicado = 7, base = "base-velha"))!!.texto)
    }

    @Test fun `PC sem buscar ha mais de 24 h fica amarelo`() {
        val s = selo(estado(), pc(aplicado = 6, contato = LocalDateTime.of(2026, 12, 15, 21, 30)))!!
        assertEquals("PC sem buscar desde 15/12 21:30", s.texto)
        assertEquals(Selo.Tipo.ATENCAO, s.tipo)
    }

    @Test fun `PC num banco mais antigo pausa`() =
        assertEquals(Selo.Tipo.ATENCAO to "Pausado: atualize o NKote do PC", selo(estado(), pc(aplicado = 5, versao = 11))!!.let { it.tipo to it.texto })

    @Test fun `falha mostra a ultima vez e o erro no detalhe`() {
        val s = selo(estado(resultado = "FALHA", ultima = LocalDateTime.of(2026, 12, 16, 8, 5), mensagem = "A pasta não respondeu: sem rede"))!!
        assertEquals(Selo("Não sincronizou · última vez 16/12 08:05", Selo.Tipo.ERRO, "A pasta não respondeu: sem rede"), s)
    }

    @Test fun `pausado aqui pede para atualizar o celular`() =
        assertEquals("Pausado: atualize o NKote do celular", selo(estado(resultado = "PAUSADA"))!!.texto)
}
