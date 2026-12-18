package com.hkawzz.nkote.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.hkawzz.nkote.ui.LocalSimulando
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import com.hkawzz.nkote.ui.theme.Movimento
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.hkawzz.nkote.ui.backup.BackupTela
import com.hkawzz.nkote.ui.categorias.CategoriasTela
import com.hkawzz.nkote.ui.contas.ContaDetalheTela
import com.hkawzz.nkote.ui.contas.ContaFormTela
import com.hkawzz.nkote.ui.contas.ContasTela
import com.hkawzz.nkote.ui.apagar.APagarTela
import com.hkawzz.nkote.ui.apagar.ContaFixaFormTela
import com.hkawzz.nkote.ui.apagar.ContasFixasTela
import com.hkawzz.nkote.ui.apagar.ObrigacaoFormTela
import com.hkawzz.nkote.ui.apagar.PagarTela
import com.hkawzz.nkote.ui.telas.EmBreveSubtela
import com.hkawzz.nkote.ui.inicio.InicioTela
import com.hkawzz.nkote.ui.registro.RegistroDetalheTela
import com.hkawzz.nkote.ui.registro.RegistroTela
import com.hkawzz.nkote.ui.telas.MaisTela
import com.hkawzz.nkote.ui.movimentacoes.MovimentacaoFormTela
import com.hkawzz.nkote.ui.movimentacoes.MovimentacoesTela
import com.hkawzz.nkote.ui.telas.SobreTela


/** As telas-raiz de cada aba (trocar entre elas não é "abrir" uma tela nova). */
private val rotasDeAba = Aba.entries.map { it.rota }.toSet() + "mais/lista"

private fun ehAba(entrada: NavBackStackEntry) = entrada.destination.route in rotasDeAba

/** Estrutura do app: barra inferior com 5 abas e o grafo de navegação. */
@Composable
/** [abrirRota]: uma tela pedida de fora (ex.: "Já tenho um backup" no primeiro uso). */
fun NkPayApp(abrirRota: String? = null, aoAbrirRota: () -> Unit = {}) {
    val navController = rememberNavController()
    androidx.compose.runtime.LaunchedEffect(abrirRota) {
        if (abrirRota != null) { runCatching { navController.navigate(abrirRota) }; aoAbrirRota() }
    }
    val entradaAtual by navController.currentBackStackEntryAsState()
    val destinoAtual = entradaAtual?.destination

    val simulando = LocalSimulando.current
    val reduzidas = com.hkawzz.nkote.ui.theme.LocalAnimacoesReduzidas.current
    // v0.13 (item 5): o resultado de encerrar a simulação aparece já no app de verdade.
    val simulacoes = com.hkawzz.nkote.ui.LocalSimulacoes.current
    val avisoDaSimulacao = simulacoes?.aviso?.collectAsState()?.value
    if (!simulando && avisoDaSimulacao != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { simulacoes.avisoVisto() },
            title = { Text("Simulação encerrada") },
            text = { Text(avisoDaSimulacao) },
            confirmButton = { androidx.compose.material3.TextButton({ simulacoes.avisoVisto() }) { Text("OK") } },
        )
    }
    // v0.13 (item 7): a barra "Desfazer", no Scaffold de fora (sobrevive à volta do formulário).
    val hostDoDesfazer = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
    BarraDeDesfazer(LocalContainer.current, hostDoDesfazer)
    Scaffold(
        // Acima da área do botão flutuante das telas (o "+" não fica coberto pela barra).
        snackbarHost = {
            androidx.compose.material3.SnackbarHost(
                hostDoDesfazer,
                Modifier.padding(bottom = 72.dp).testTag(TAG_BARRA_DESFAZER),
            )
        },
        // v0.13 (item 5, ADR 0050): a faixa da simulação, em todas as telas.
        topBar = {
            if (simulando) {
                androidx.compose.material3.Surface(color = androidx.compose.ui.graphics.Color(0xFFFACC15)) {
                    androidx.compose.foundation.layout.Row(
                        androidx.compose.ui.Modifier.fillMaxWidth().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars)
                            .padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Text(
                            "Simulação · nada aqui é real ainda",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            color = androidx.compose.ui.graphics.Color(0xFF1A1300),
                        )
                        androidx.compose.material3.TextButton({ navController.navigate(Rotas.SIMULACAO) { launchSingleTop = true } }) {
                            Text("Encerrar", color = androidx.compose.ui.graphics.Color(0xFF1A1300), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Aba.entries.forEach { aba ->
                    val selecionada = destinoAtual?.hierarchy?.any { it.route == aba.rota } == true
                    NavigationBarItem(
                        selected = selecionada,
                        onClick = {
                            navController.navigate(aba.rota) {
                                // Padrão das abas: volta à raiz da aba sem empilhar telas
                                // e preserva o estado de cada aba ao trocar.
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                // Exceção: a aba Mais sempre reabre no menu principal
                                // (docs/decisoes/0011-aba-mais-volta-ao-menu.md).
                                restoreState = aba != Aba.MAIS
                            }
                        },
                        icon = { Icon(aba.icone, contentDescription = null) },
                        label = {
                            // A fonte encolhe só o necessário para "Movimentações" caber inteira.
                            BasicText(
                                aba.rotulo,
                                maxLines = 1,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    letterSpacing = 0.sp,
                                    color = LocalContentColor.current,
                                    // Item ativo com o rótulo mais forte, além do indicador roxo.
                                    fontWeight = if (selecionada) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { espaco ->
        NavHost(
            navController = navController,
            startDestination = Rotas.INICIO,
            // v0.13 (item 9, ADR 0054): o padrão de movimento. Trocar de aba = fade de 150 ms; abrir tela =
            // entra da direita desacelerando (220 ms); voltar = o caminho inverso, que o "voltar preditivo"
            // do Android acompanha com o dedo. Com "Remover animações", nada anima.
            enterTransition = {
                when {
                    reduzidas -> EnterTransition.None
                    ehAba(initialState) && ehAba(targetState) -> fadeIn(tween(Movimento.CURTA, easing = Movimento.PADRAO))
                    else -> slideInHorizontally(tween(Movimento.MEDIA, easing = Movimento.ENTRADA)) { it / 5 } + fadeIn(tween(Movimento.MEDIA, easing = Movimento.ENTRADA))
                }
            },
            exitTransition = {
                when {
                    reduzidas -> ExitTransition.None
                    ehAba(initialState) && ehAba(targetState) -> fadeOut(tween(Movimento.CURTA, easing = Movimento.PADRAO))
                    else -> slideOutHorizontally(tween(Movimento.MEDIA, easing = Movimento.SAIDA)) { -it / 10 } + fadeOut(tween(Movimento.CURTA, easing = Movimento.PADRAO))
                }
            },
            popEnterTransition = {
                when {
                    reduzidas -> EnterTransition.None
                    ehAba(initialState) && ehAba(targetState) -> fadeIn(tween(Movimento.CURTA, easing = Movimento.PADRAO))
                    else -> slideInHorizontally(tween(Movimento.MEDIA, easing = Movimento.ENTRADA)) { -it / 10 } + fadeIn(tween(Movimento.MEDIA, easing = Movimento.ENTRADA))
                }
            },
            popExitTransition = {
                when {
                    reduzidas -> ExitTransition.None
                    ehAba(initialState) && ehAba(targetState) -> fadeOut(tween(Movimento.CURTA, easing = Movimento.PADRAO))
                    else -> slideOutHorizontally(tween(Movimento.MEDIA, easing = Movimento.SAIDA)) { it / 5 } + fadeOut(tween(Movimento.CURTA, easing = Movimento.PADRAO))
                }
            },
            modifier = Modifier.padding(espaco),
        ) {
            composable(Rotas.INICIO) {
                InicioTela(
                    aoAbrirMovimentacao = { navController.navigate(Rotas.movimentacaoForm(id = it)) },
                    aoCadastrarConta = { navController.navigate(Rotas.contaForm()) },
                    aoAbrirConta = { navController.navigate(Rotas.conta(it)) },
                    aoFazerBackup = { navController.navigate(Rotas.BACKUP) },
                    aoEditarOrdem = { navController.navigate(Rotas.ORDEM_CONTAS) },
                    aoAbrirPreRegistros = { navController.navigate(com.hkawzz.nkote.versao.RecursosDaVersao.ROTA_SINO) },
                    // v0.8 (V1): atalhos dos blocos.
                    aoAbrirVencimento = { d ->
                        navController.navigate(
                            when (d) {
                                is com.hkawzz.nkote.dominio.DestinoVencimento.ContaAPagar -> Rotas.pagar(d.obrigacaoId)
                                is com.hkawzz.nkote.dominio.DestinoVencimento.Fatura -> Rotas.fatura(d.contaId, d.mes)
                                is com.hkawzz.nkote.dominio.DestinoVencimento.ParcelaEmprestimo -> "parcela-emprestimo/${d.obrigacaoId}"
                            },
                        )
                    },
                    aoAbrirCartao = { navController.navigate(Rotas.cartao(it)) },
                    aoAbrirObjetivo = { navController.navigate(Rotas.objetivo(it)) },
                    aoVerObjetivos = {
                        navController.navigate(Rotas.OBJETIVOS) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    aoVerMovimentacoes = {
                        navController.navigate(Rotas.MOVIMENTACOES) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(Rotas.MOVIMENTACOES) {
                MovimentacoesTela(
                    aoAbrir = { navController.navigate(Rotas.movimentacaoForm(id = it)) },
                    aoNova = { navController.navigate(Rotas.movimentacaoForm()) },
                )
            }
            composable(Rotas.A_PAGAR) { entrada ->
                // v0.6: o resultado do Preparar mês volta para cá como um aviso.
                val avisoPreparo by entrada.savedStateHandle.getStateFlow<String?>("aviso", null).collectAsState()
                APagarTela(
                    avisoExterno = avisoPreparo,
                    aoPreparar = { mes -> navController.navigate(Rotas.prepararMes(mes)) },
                    aoNova = { mes -> navController.navigate(Rotas.obrigacaoForm(mes = mes)) },
                    aoAbrir = { navController.navigate(Rotas.obrigacaoForm(id = it)) },
                    aoContasFixas = { navController.navigate(Rotas.CONTAS_FIXAS) },
                    aoAbrirFatura = { conta, mes -> navController.navigate(Rotas.fatura(conta, mes)) },
                    aoAbrirParcelaEmprestimo = { navController.navigate("parcela-emprestimo/$it") },
                )
            }
            composable(
                Rotas.OBRIGACAO_FORM,
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("mes") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entrada ->
                val mes = entrada.arguments?.getString("mes")?.let { java.time.YearMonth.parse(it) }
                    ?: java.time.YearMonth.from(LocalContainer.current.relogio.hoje())
                ObrigacaoFormTela(
                    id = entrada.arguments?.getString("id"),
                    mesInicial = mes,
                    aoVoltar = { navController.popBackStack() },
                    aoPagar = { navController.navigate(Rotas.pagar(it)) },
                )
            }
            composable(Rotas.PAGAR, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                PagarTela(obrigacaoId = entrada.arguments?.getString("id").orEmpty(), aoVoltar = { navController.popBackStack() })
            }
            composable(
                Rotas.FATURA,
                arguments = listOf(navArgument("conta") { type = NavType.StringType }, navArgument("mes") { type = NavType.StringType }),
            ) { entrada ->
                com.hkawzz.nkote.ui.credito.FaturaTela(
                    contaId = entrada.arguments?.getString("conta").orEmpty(),
                    mes = java.time.YearMonth.parse(entrada.arguments?.getString("mes")),
                    aoVoltar = { navController.popBackStack() },
                    aoAbrirParcela = { navController.navigate(Rotas.parcela(it)) },
                )
            }
            composable(Rotas.PREPARAR_MES, arguments = listOf(navArgument("mes") { type = NavType.StringType })) { entrada ->
                com.hkawzz.nkote.ui.apagar.PrepararMesTela(
                    mes = java.time.YearMonth.parse(entrada.arguments?.getString("mes")),
                    aoVoltar = { navController.popBackStack() },
                    aoTerminar = { aviso ->
                        navController.previousBackStackEntry?.savedStateHandle?.set("aviso", aviso)
                        navController.popBackStack()
                    },
                )
            }
            // v0.5: a parcela de empréstimo aberta a partir de A pagar (fora de Mais, para a aba continuar A pagar).
            composable("parcela-emprestimo/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                com.hkawzz.nkote.ui.emprestimos.ParcelaEmprestimoTela(obrigacaoId = entrada.arguments?.getString("id").orEmpty(), aoVoltar = { navController.popBackStack() })
            }
            composable(Rotas.OBJETIVOS) {
                com.hkawzz.nkote.ui.objetivos.ObjetivosTela(aoAbrir = { navController.navigate(Rotas.objetivo(it)) }, aoNovo = { navController.navigate(Rotas.objetivoForm()) })
            }
            composable(Rotas.OBJETIVO, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                val id = entrada.arguments?.getString("id").orEmpty()
                com.hkawzz.nkote.ui.objetivos.ObjetivoTela(
                    id = id,
                    aoVoltar = { navController.popBackStack() },
                    aoEditar = { navController.navigate(Rotas.objetivoForm(id)) },
                    aoOperar = { tipo -> navController.navigate(Rotas.objetivoOperacao(id, tipo)) },
                )
            }
            composable(Rotas.OBJETIVO_FORM, arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null })) { entrada ->
                com.hkawzz.nkote.ui.objetivos.ObjetivoFormTela(id = entrada.arguments?.getString("id"), aoVoltar = { navController.popBackStack() })
            }
            composable(
                Rotas.OBJETIVO_OPERACAO,
                arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("tipo") { type = NavType.StringType }),
            ) { entrada ->
                com.hkawzz.nkote.ui.objetivos.OperacaoObjetivoTela(
                    id = entrada.arguments?.getString("id").orEmpty(),
                    tipo = com.hkawzz.nkote.ui.objetivos.OperacaoCaixinha.valueOf(entrada.arguments?.getString("tipo") ?: "GUARDAR"),
                    aoVoltar = { navController.popBackStack() },
                )
            }

            // "Mais" é um subgrafo: as telas internas mantêm a aba "Mais" selecionada.
            navigation(startDestination = "mais/lista", route = Rotas.MAIS) {
                composable("mais/lista") { MaisTela(aoAbrir = { navController.navigate(it) }) }
                composable(Rotas.CONTAS) {
                    ContasTela(
                        aoVoltar = { navController.popBackStack() },
                        aoAbrirConta = { navController.navigate(Rotas.conta(it)) },
                        aoNovaConta = { navController.navigate(Rotas.contaForm()) },
                    )
                }
                composable(Rotas.CONTA, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                    val id = entrada.arguments?.getString("id").orEmpty()
                    ContaDetalheTela(
                        contaId = id,
                        aoVoltar = { navController.popBackStack() },
                        aoEditar = { navController.navigate(Rotas.contaForm(id)) },
                        aoAbrirMovimentacao = { navController.navigate(Rotas.movimentacaoForm(id = it)) },
                        aoNovaMovimentacao = { navController.navigate(Rotas.movimentacaoForm(conta = id)) },
                    )
                }
                composable(
                    Rotas.CONTA_FORM,
                    arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { entrada ->
                    ContaFormTela(contaId = entrada.arguments?.getString("id"), aoVoltar = { navController.popBackStack() })
                }
                composable(Rotas.EMPRESTIMOS) {
                    com.hkawzz.nkote.ui.emprestimos.EmprestimosTela(
                        aoVoltar = { navController.popBackStack() },
                        aoAbrir = { navController.navigate(Rotas.emprestimo(it)) },
                        aoNovo = { navController.navigate(Rotas.emprestimoForm(it)) },
                        aoPessoas = { navController.navigate(Rotas.PESSOAS) },
                    )
                }
                composable(Rotas.PESSOAS) {
                    com.hkawzz.nkote.ui.emprestimos.PessoasTela(aoVoltar = { navController.popBackStack() }, aoAbrir = { navController.navigate(Rotas.pessoa(it)) })
                }
                composable(Rotas.PESSOA, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                    com.hkawzz.nkote.ui.emprestimos.PessoaTela(id = entrada.arguments?.getString("id").orEmpty(), aoVoltar = { navController.popBackStack() })
                }
                composable(Rotas.EMPRESTIMO_FORM, arguments = listOf(navArgument("tipo") { type = NavType.StringType; defaultValue = "RECEBIDO" })) { entrada ->
                    com.hkawzz.nkote.ui.emprestimos.EmprestimoFormTela(
                        tipoInicial = com.hkawzz.nkote.dominio.TipoEmprestimo.valueOf(entrada.arguments?.getString("tipo") ?: "RECEBIDO"),
                        aoVoltar = { navController.popBackStack() },
                    )
                }
                composable(Rotas.EMPRESTIMO, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                    com.hkawzz.nkote.ui.emprestimos.EmprestimoTela(
                        id = entrada.arguments?.getString("id").orEmpty(),
                        aoVoltar = { navController.popBackStack() },
                        aoAbrirParcela = { navController.navigate(Rotas.emprestimoParcela(it)) },
                    )
                }
                composable(Rotas.EMPRESTIMO_PARCELA, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                    com.hkawzz.nkote.ui.emprestimos.ParcelaEmprestimoTela(obrigacaoId = entrada.arguments?.getString("id").orEmpty(), aoVoltar = { navController.popBackStack() })
                }
                composable(Rotas.ANALISES) { com.hkawzz.nkote.ui.analises.AnalisesTela(aoVoltar = { navController.popBackStack() }) }
                composable(Rotas.CARTOES) {
                    com.hkawzz.nkote.ui.credito.CartoesTela(
                        aoVoltar = { navController.popBackStack() },
                        aoAbrir = { navController.navigate(Rotas.cartao(it)) },
                        aoNovo = { navController.navigate(Rotas.cartaoForm()) },
                    )
                }
                composable(
                    Rotas.CARTAO_FORM,
                    arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { entrada ->
                    com.hkawzz.nkote.ui.credito.ContaCreditoFormTela(id = entrada.arguments?.getString("id"), aoVoltar = { navController.popBackStack() })
                }
                composable(Rotas.CARTAO, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                    val id = entrada.arguments?.getString("id").orEmpty()
                    com.hkawzz.nkote.ui.credito.ContaCreditoTela(
                        id = id,
                        aoVoltar = { navController.popBackStack() },
                        aoEditar = { navController.navigate(Rotas.cartaoForm(id)) },
                        aoAbrirFatura = { navController.navigate(Rotas.fatura(id, it)) },
                        conteudoExtra = { vc, conta -> com.hkawzz.nkote.ui.credito.SecaoCompras(vc, conta) { navController.navigate(Rotas.compra(it)) } },
                        botaoFlutuante = { com.hkawzz.nkote.ui.componentes.BotaoAdicionar("Nova compra") { navController.navigate(Rotas.compraForm(id)) } },
                    )
                }
                composable(Rotas.COMPRA_FORM, arguments = listOf(navArgument("conta") { type = NavType.StringType; defaultValue = "" })) { entrada ->
                    com.hkawzz.nkote.ui.credito.CompraFormTela(contaId = entrada.arguments?.getString("conta").orEmpty(), aoVoltar = { navController.popBackStack() })
                }
                composable(Rotas.COMPRA, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                    com.hkawzz.nkote.ui.credito.CompraTela(
                        id = entrada.arguments?.getString("id").orEmpty(),
                        aoVoltar = { navController.popBackStack() },
                        aoAbrirParcela = { navController.navigate(Rotas.parcela(it)) },
                    )
                }
                composable(Rotas.PARCELA, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                    com.hkawzz.nkote.ui.credito.ParcelaTela(obrigacaoId = entrada.arguments?.getString("id").orEmpty(), aoVoltar = { navController.popBackStack() })
                }
                composable(Rotas.CATEGORIAS) {
                    CategoriasTela(aoVoltar = { navController.popBackStack() }, aoAbrir = { navController.navigate(Rotas.categoriaForm(it)) })
                }
                composable(
                    Rotas.CATEGORIA_FORM,
                    arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { entrada ->
                    com.hkawzz.nkote.ui.categorias.CategoriaFormTela(id = entrada.arguments?.getString("id"), aoVoltar = { navController.popBackStack() })
                }
                composable(Rotas.REGISTRO) {
                    RegistroTela(
                        aoVoltar = { navController.popBackStack() },
                        aoAbrir = { navController.navigate(Rotas.registroDetalhe(it)) },
                    )
                }
                composable(Rotas.REGISTRO_DETALHE, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                    RegistroDetalheTela(id = entrada.arguments?.getString("id").orEmpty(), aoVoltar = { navController.popBackStack() })
                }
                composable(Rotas.SOBRE) { SobreTela(aoVoltar = { navController.popBackStack() }) }
            composable(Rotas.RASCUNHOS) {
                com.hkawzz.nkote.ui.rascunhos.RascunhosTela(aoVoltar = { navController.popBackStack() }, aoAbrir = { navController.navigate(Rotas.rascunho(it)) })
            }
            composable(Rotas.RASCUNHO, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entrada ->
                com.hkawzz.nkote.ui.rascunhos.RascunhoTela(entrada.arguments?.getString("id").orEmpty(), aoVoltar = { navController.popBackStack() })
            }
            composable(Rotas.SIMULACAO) { com.hkawzz.nkote.ui.simulacao.SimulacaoTela(aoVoltar = { navController.popBackStack() }) }
                composable(Rotas.ORDEM_CONTAS) { com.hkawzz.nkote.ui.contas.OrdemDasContasTela(aoVoltar = { navController.popBackStack() }) }
                // v0.9 (item 10, ADR 0037): telas que só existem na versão pessoal (na play, nada).
                com.hkawzz.nkote.versao.RecursosDaVersao.registrarRotas(this, navController)
                composable(Rotas.BACKUP) { BackupTela(aoVoltar = { navController.popBackStack() }) }
                composable(Rotas.CONTAS_FIXAS) {
                    ContasFixasTela(
                        aoVoltar = { navController.popBackStack() },
                        aoAbrir = { navController.navigate(Rotas.contaFixaForm(it)) },
                        aoNova = { navController.navigate(Rotas.contaFixaForm()) },
                    )
                }
                composable(
                    Rotas.CONTA_FIXA_FORM,
                    arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { entrada ->
                    ContaFixaFormTela(id = entrada.arguments?.getString("id"), aoVoltar = { navController.popBackStack() })
                }
            }

            composable(
                Rotas.MOVIMENTACAO_FORM,
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("conta") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("valor") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entrada ->
                MovimentacaoFormTela(
                    id = entrada.arguments?.getString("id"),
                    contaInicial = entrada.arguments?.getString("conta"),
                    valorInicial = entrada.arguments?.getString("valor")?.toLongOrNull(),
                    aoVoltar = { navController.popBackStack() },
                    // v0.8 (D1): "Abrir ..." leva à tela que resolve o lançamento protegido.
                    aoAbrirProtegida = { destino ->
                        navController.navigate(
                            when (destino) {
                                is com.hkawzz.nkote.dados.DestinoProtegido.Cartao -> Rotas.cartao(destino.contaId)
                                is com.hkawzz.nkote.dados.DestinoProtegido.Emprestimo -> Rotas.emprestimo(destino.emprestimoId)
                                is com.hkawzz.nkote.dados.DestinoProtegido.Caixinha -> Rotas.objetivo(destino.objetivoId)
                                is com.hkawzz.nkote.dados.DestinoProtegido.ContaAPagar -> Rotas.obrigacaoForm(id = destino.obrigacaoId)
                            },
                        )
                    },
                )
            }
        }
    }
}
