package com.hkawzz.nkote.versao

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController

/**
 * v0.9 (item 10, ADR 0037): versões PLAY e GITHUB (v0.13: esta pasta é das duas; ADR 0041). Não lê notificações: sem o serviço, sem a permissão,
 * sem o sino e sem as telas disso. As tabelas existem no banco (vazias), para o backup ser igual.
 */
object RecursosDaVersao {
    const val LE_NOTIFICACOES = false
    const val ROTA_SINO = "pre-registros"

    @Composable
    fun Sino(aoAbrir: () -> Unit) = Unit

    val itensMais: List<Pair<String, String>> = emptyList()

    fun registrarRotas(construtor: NavGraphBuilder, nav: NavHostController) = Unit

    /** v0.13 (ADR 0049): o selo e a faixa da sincronização são só da versão pessoal. */
    @Composable
    fun SeloDaSincronizacao() = Unit

    @Composable
    fun AvisosDaSincronizacao() = Unit

    /** v0.10 (ADR 0040): a cópia para o PC é só da versão pessoal. */
    @Composable
    fun SecaoComputador() = Unit

    fun aoIniciarApp(app: android.app.Application) = Unit
}