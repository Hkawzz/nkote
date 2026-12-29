package com.hkawzz.nkote.versao

import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.Presenca
import com.hkawzz.nkote.dados.SincronizacaoEntidade
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// v0.13 (item 4, ADR 0049), só na versão pessoal: o selo da sincronização na Início. A regra fica
// aqui, sem Android, para os testes; o desenho fica em AvisosDaSincronizacao.kt.

/** Como o selo aparece: a cor vem do [tipo]. */
data class Selo(val texto: String, val tipo: Tipo, val detalhe: String? = null) {
    enum class Tipo { OK, ENVIADO, ATENCAO, ERRO }
}

/** v1.0.0 (item 9): enquanto o app espera a pasta (o Google Drive pode levar alguns segundos). */
val SELO_BUSCANDO = Selo("Buscando…", Selo.Tipo.ENVIADO, "O NKote está esperando o Google Drive dizer se há novidade do PC. Dá para usar o app enquanto isso.")

/** Uma busca mais rápida que isto não troca o selo: ele não pisca a cada minuto. */
const val ESPERA_DO_BUSCANDO_MS = 300L

/** Mais de um dia sem o PC buscar o que o celular enviou: o selo fica amarelo. */
const val PC_ATRASADO_MS = 24 * 60 * 60_000L

private val hora = DateTimeFormatter.ofPattern("HH:mm")
private val diaEHora = DateTimeFormatter.ofPattern("dd/MM HH:mm")

/** "19:40" se for hoje; "16/12 19:40" se não. */
fun quandoCurto(millis: Long, agora: Long, zona: ZoneId = ZoneId.systemDefault()): String {
    val t = Instant.ofEpochMilli(millis).atZone(zona)
    return if (t.toLocalDate() == LocalDate.ofInstant(Instant.ofEpochMilli(agora), zona)) t.format(hora) else t.format(diaEHora)
}

/** A presença mais recente de um PC nesta base (a de antes de religar não conta). */
fun presencaDoPc(presencas: List<Presenca>, e: SincronizacaoEntidade): Presenca? =
    presencas.filter { it.dispositivoId.startsWith("pc") && it.baseId == e.baseId }.maxByOrNull { it.ultimoContato }

/**
 * O selo da Início. Null com a sincronização desligada (e nas versões sem sincronização).
 * - "Sincronizado · 19:40": o PC já aplicou tudo o que este celular enviou (ou não há nada enviado);
 * - "Enviado · o PC ainda não buscou": há lote deste celular que o PC ainda não aplicou;
 * - "PC sem buscar desde …" (amarelo): isso, e o PC não aparece na pasta há mais de 24 h;
 * - "Pausado: atualize o NKote do PC" (amarelo): o PC está num banco mais antigo;
 * - "Não sincronizou · última vez HH:MM" (vermelho): a última tentativa falhou (o detalhe diz o erro).
 */
fun seloDaSincronizacao(
    e: SincronizacaoEntidade?,
    presencas: List<Presenca>,
    agora: Long,
    versaoLocal: Int = NkPayBanco.VERSAO,
    zona: ZoneId = ZoneId.systemDefault(),
): Selo? {
    if (e == null) return null
    val ultima = e.ultimaSincronizacaoEm
    when (e.ultimoResultado) {
        "FALHA" -> return Selo(
            if (ultima != null) "Não sincronizou · última vez ${quandoCurto(ultima, agora, zona)}" else "Não sincronizou",
            Selo.Tipo.ERRO, e.ultimaMensagem,
        )
        "PAUSADA" -> return Selo("Pausado: atualize o NKote do celular", Selo.Tipo.ATENCAO, e.ultimaMensagem)
        null -> if (ultima == null) return Selo("Ainda não sincronizou", Selo.Tipo.ENVIADO)
    }
    val pc = presencaDoPc(presencas, e)
    if (pc != null && pc.versaoBanco < versaoLocal) {
        return Selo("Pausado: atualize o NKote do PC", Selo.Tipo.ATENCAO, "O PC está numa versão mais antiga e não lê o que este celular envia. Nada se perde: tudo chega quando ele for atualizado.")
    }
    val aplicadoPeloPc = pc?.aplicados?.get(e.dispositivoId) ?: 0
    val pendente = e.ultimoSeqEnviado > aplicadoPeloPc
    return when {
        !pendente -> Selo("Sincronizado · ${quandoCurto(ultima ?: agora, agora, zona)}", Selo.Tipo.OK)
        pc != null && agora - pc.ultimoContato > PC_ATRASADO_MS ->
            Selo("PC sem buscar desde ${quandoCurto(pc.ultimoContato, agora, zona)}", Selo.Tipo.ATENCAO, "O que você lançou aqui está na pasta e chega quando o NKote do PC abrir.")
        else -> Selo("Enviado · o PC ainda não buscou", Selo.Tipo.ENVIADO, "Está na pasta; o PC aplica quando sincronizar (com o NKote aberto, em até 1 minuto).")
    }
}
