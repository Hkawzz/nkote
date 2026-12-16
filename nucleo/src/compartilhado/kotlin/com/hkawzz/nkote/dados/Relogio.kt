package com.hkawzz.nkote.dados

import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Fonte de "agora" e de ids. Nos testes, é trocada por uma versão previsível. */
interface Relogio {
    /** Milissegundos desde 1970 (UTC). */
    fun agora(): Long

    /** A data de hoje no fuso do celular. */
    fun hoje(): LocalDate

    fun novoId(): String

    /** v0.12 (ADR 0045): a hora de agora, em minutos desde a meia-noite, no fuso do aparelho. */
    fun horaAgora(): Int = java.time.Instant.ofEpochMilli(agora()).atZone(ZoneId.systemDefault()).toLocalTime().let { it.hour * 60 + it.minute }
}

object RelogioDoSistema : Relogio {
    override fun agora(): Long = System.currentTimeMillis()
    override fun hoje(): LocalDate = LocalDate.now(ZoneId.systemDefault())
    override fun novoId(): String = UUID.randomUUID().toString()
}
