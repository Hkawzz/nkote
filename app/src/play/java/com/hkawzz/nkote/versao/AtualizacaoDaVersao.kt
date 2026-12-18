package com.hkawzz.nkote.versao

import android.app.Application
import androidx.compose.runtime.Composable

/**
 * v0.13 (item 11, ADR 0041): versão da PLAY. Sem atualizador: quem atualiza é a própria Play.
 * Sem a permissão de instalar apps e sem internet (o CI confere o manifesto e as classes).
 */
object AtualizacaoDaVersao {
    const val TEM_ATUALIZADOR = false
    val TEXTO_DA_INTERNET: String? = null

    @Composable
    fun Secao() = Unit

    @Composable
    fun Aviso() = Unit

    fun aoIniciarApp(app: Application) = Unit
}