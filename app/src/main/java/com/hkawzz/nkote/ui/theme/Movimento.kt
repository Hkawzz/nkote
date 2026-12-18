package com.hkawzz.nkote.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

/**
 * v0.13 (item 9, ADR 0054): um padrão só de movimento no app.
 * - Tudo entre 150 e 300 ms: [CURTA] para trocar de aba e mudanças pequenas, [MEDIA] para abrir e
 *   fechar telas e seções, [LONGA] para o que ocupa a tela toda (primeiro uso).
 * - Entrar desacelera ([ENTRADA]); sair acelera ([SAIDA]); o que só muda de lugar usa [PADRAO].
 * - Com "Remover animações" (ou a escala de animação em 0) nas configurações do Android, nada anima:
 *   tudo muda na hora ([LocalAnimacoesReduzidas]).
 */
object Movimento {
    const val CURTA = 150
    const val MEDIA = 220
    const val LONGA = 300

    /** Curvas do Material 3: "emphasized decelerate", "emphasized accelerate" e "standard". */
    val ENTRADA: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val SAIDA: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val PADRAO: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Os limites do padrão (o teste confere que nenhuma duração sai deles). */
    val FAIXA = CURTA..LONGA

    fun <T> spec(ms: Int, easing: Easing = PADRAO, reduzidas: Boolean): FiniteAnimationSpec<T> {
        require(ms in FAIXA) { "duração fora do padrão de 150 a 300 ms: $ms" }
        return if (reduzidas) snap() else tween(ms, easing = easing)
    }

    /** Abrir uma seção (ex.: "Pagas (N)"). */
    fun expandir(reduzidas: Boolean): EnterTransition =
        if (reduzidas) EnterTransition.None
        else expandVertically(tween(MEDIA, easing = ENTRADA)) + fadeIn(tween(MEDIA, easing = ENTRADA))

    fun recolher(reduzidas: Boolean): ExitTransition =
        if (reduzidas) ExitTransition.None
        else shrinkVertically(tween(CURTA, easing = SAIDA)) + fadeOut(tween(CURTA, easing = SAIDA))

    /** true se o Android está com "Remover animações" ligado (escala de duração de animação 0). */
    fun reduzidasNoSistema(context: Context): Boolean =
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            .getOrDefault(false)
}

/** true = não animar (a pessoa pediu "Remover animações"). Vem do tema. */
val LocalAnimacoesReduzidas = compositionLocalOf { false }

/** Atalho: a [Movimento.spec] já com a escolha do sistema. */
@Composable
fun <T> movimento(ms: Int, easing: Easing = Movimento.PADRAO): FiniteAnimationSpec<T> =
    Movimento.spec(ms, easing, LocalAnimacoesReduzidas.current)
