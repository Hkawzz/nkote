package com.hkawzz.nkote.ui.rascunhos

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// v0.13 (ADR 0053): os ícones das ferramentas dos rascunhos. Como em IconesNk (ADR 0018), só os
// desenhos usados, copiados do Material Icons (Apache 2.0, © Google) e do Material Design Icons
// (borracha, Apache 2.0), para o APK não levar o pacote "extended" inteiro.

private fun icone(nome: String, caminho: String): ImageVector =
    ImageVector.Builder(name = nome, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(pathData = addPathNodes(caminho), fill = SolidColor(Color.Black))
        .build()

object IconesDosRascunhos {
    val caneta by lazy { icone("caneta", "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z") }
    val marcaTexto by lazy { icone("marca-texto", "M6 14l3 3v5h6v-5l3-3V9H6v5zm5-12h2v3h-2V2zM3.5 5.88l1.41-1.41 2.12 2.12L5.62 8 3.5 5.88zm13.46.71l2.12-2.12 1.41 1.41L18.38 8l-1.42-1.41z") }
    val borracha by lazy { icone("borracha", "M16.24 3.56l4.95 4.95c.78.79.78 2.05 0 2.84L12 20.53a4.008 4.008 0 0 1-5.66 0L2.81 17c-.78-.79-.78-2.05 0-2.84l10.6-10.6c.79-.78 2.05-.78 2.83 0M4.22 15.58l3.54 3.53c.78.79 2.04.79 2.83 0l3.53-3.53-4.95-4.95-4.95 4.95z") }
    val texto by lazy { icone("texto", "M2.5 4v3h5v12h3V7h5V4h-13zm19 5h-9v3h3v7h3v-7h3V9z") }
    val seta by lazy { icone("seta", "M9 5v2h6.59L4 18.59 5.41 20 17 8.41V15h2V5z") }
    val selecionar by lazy { icone("selecionar", "M21 3L3 10.53v.98l6.84 2.65L12.48 21h.98L21 3z") }
    val desfazer by lazy { icone("desfazer", "M12.5 8c-2.65 0-5.05.99-6.9 2.6L2 7v9h9l-3.62-3.62c1.39-1.16 3.16-1.88 5.12-1.88 3.54 0 6.55 2.31 7.6 5.5l2.37-.78C21.08 11.03 17.15 8 12.5 8z") }
    val refazer by lazy { icone("refazer", "M18.4 10.6C16.55 8.99 14.15 8 11.5 8c-4.65 0-8.58 3.03-9.96 7.22L3.9 16c1.05-3.19 4.05-5.5 7.6-5.5 1.95 0 3.73.72 5.12 1.88L13 16h9V7l-3.6 3.6z") }
    val grade by lazy { icone("grade", "M20 2H4c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zM8 20H4v-4h4v4zm0-6H4v-4h4v4zm0-6H4V4h4v4zm6 12h-4v-4h4v4zm0-6h-4v-4h4v4zm0-6h-4V4h4v4zm6 12h-4v-4h4v4zm0-6h-4v-4h4v4zm0-6h-4V4h4v4z") }
    val fixar by lazy { icone("fixar", "M16 9V4h1c.55 0 1-.45 1-1s-.45-1-1-1H7c-.55 0-1 .45-1 1s.45 1 1 1h1v5c0 1.66-1.34 3-3 3v2h5.97v7l1 1 1-1v-7H19v-2c-1.66 0-3-1.34-3-3z") }
    val numero by lazy { icone("numero", "M18 4H6v2l6.5 6L6 18v2h12v-3h-7l5-5-5-5h7z") }
}
