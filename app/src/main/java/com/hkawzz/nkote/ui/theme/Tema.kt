package com.hkawzz.nkote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

// Tema escuro, único na v0.1. Não há tema claro nem cores dinâmicas (Material You),
// para a identidade visual ser sempre a mesma.
private val EsquemaEscuro = darkColorScheme(
    primary = Lilas,
    onPrimary = Fundo,
    primaryContainer = Roxo,
    onPrimaryContainer = LilasClaro,
    secondary = Lilas,
    onSecondary = Fundo,
    secondaryContainer = Roxo,
    onSecondaryContainer = LilasClaro,
    tertiary = VerdeEntrada,
    background = Fundo,
    onBackground = TextoPrincipal,
    surface = Fundo,
    onSurface = TextoPrincipal,
    surfaceVariant = SuperficieElevada,
    onSurfaceVariant = TextoSecundario,
    surfaceContainerLowest = Fundo,
    surfaceContainerLow = Superficie,
    surfaceContainer = Superficie,
    surfaceContainerHigh = SuperficieElevada,
    surfaceContainerHighest = SuperficieElevada,
    outline = Contorno,
    outlineVariant = SuperficieElevada,
    error = Erro,
    onError = Fundo,
)

private val Formas = Shapes(
    small = Raio.formaPequena,
    medium = Raio.formaMedia,
    large = Raio.formaGrande,
)

@Composable
fun NkPayTema(content: @Composable () -> Unit) {
    // v0.13 (ADR 0054): "Remover animações" do Android vale para o app todo. Relido ao voltar para o app.
    val contexto = androidx.compose.ui.platform.LocalContext.current
    var reduzidas by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(Movimento.reduzidasNoSistema(contexto)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(contexto) {
        reduzidas = Movimento.reduzidasNoSistema(contexto)
        onPauseOrDispose {}
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalAnimacoesReduzidas provides reduzidas) {
        MaterialTheme(
            colorScheme = EsquemaEscuro,
            typography = Tipografia,
            shapes = Formas,
            content = content,
        )
    }
}
