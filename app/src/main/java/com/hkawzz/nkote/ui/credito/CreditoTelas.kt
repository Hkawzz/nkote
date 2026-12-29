package com.hkawzz.nkote.ui.credito

import com.hkawzz.nkote.ui.desfazerCriacaoDeConta
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dominio.AparenciaSugerida
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.dominio.Fatura
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.StatusObrigacao
import com.hkawzz.nkote.dominio.Validacao
import com.hkawzz.nkote.dominio.VisaoCredito
import com.hkawzz.nkote.ui.Formatos
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.apagar.corDoStatus
import com.hkawzz.nkote.ui.componentes.BotaoAdicionar
import com.hkawzz.nkote.ui.componentes.CampoDinheiro
import com.hkawzz.nkote.ui.componentes.EscolhaSegmentada
import com.hkawzz.nkote.ui.componentes.EstiloCard
import com.hkawzz.nkote.ui.componentes.IconeDaConta
import com.hkawzz.nkote.ui.componentes.NkBotaoPrimario
import com.hkawzz.nkote.ui.componentes.NkCabecalhoSecao
import com.hkawzz.nkote.ui.componentes.NkCampo
import com.hkawzz.nkote.ui.componentes.NkCard
import com.hkawzz.nkote.ui.componentes.NkCartaoCredito
import com.hkawzz.nkote.ui.componentes.NkDivisor
import com.hkawzz.nkote.ui.componentes.NkEstadoVazio
import com.hkawzz.nkote.ui.componentes.NkListItem
import com.hkawzz.nkote.ui.componentes.NkTextoAjuda
import com.hkawzz.nkote.ui.componentes.NkValor
import com.hkawzz.nkote.ui.componentes.Opcao
import com.hkawzz.nkote.ui.componentes.SeletorDeAparencia
import com.hkawzz.nkote.ui.componentes.Subtela
import com.hkawzz.nkote.ui.icones.IconesNk
import com.hkawzz.nkote.ui.nkViewModel
import com.hkawzz.nkote.ui.theme.Espaco
import com.hkawzz.nkote.ui.theme.RosaDespesa
import kotlinx.coroutines.launch
import java.time.LocalDate

// Cartões e crediários na interface (v0.4, F3). Regras: regras-financeiras.md, 6B.

/** Subtítulo de uma conta de crédito: dias de fechamento e vencimento. */
fun descricaoDaContaDeCredito(c: Conta): String = when (c.natureza) {
    Natureza.CARTAO -> "Fecha dia ${c.diaFechamento} · vence dia ${c.diaVencimento}"
    else -> c.diaVencimento?.let { "Crediário · vence dia $it" } ?: "Crediário"
}

/** Mais → Cartões e crediários: um cartão visual por conta, com o devido e o limite. */
@Composable
fun CartoesTela(aoVoltar: () -> Unit, aoAbrir: (String) -> Unit, aoNovo: () -> Unit) {
    val credito by LocalContainer.current.visaoCredito.collectAsState()
    // v0.6 (A3): os arquivados só aparecem a pedido, para desarquivar.
    var mostrarArquivados by rememberSaveable { mutableStateOf(false) }
    Subtela(
        titulo = "Cartões e crediários", aoVoltar = aoVoltar,
        acoes = { androidx.compose.material3.TextButton(onClick = { mostrarArquivados = !mostrarArquivados }) { Text(if (mostrarArquivados) "Ocultar arquivados" else "Mostrar arquivados") } },
        botaoFlutuante = { BotaoAdicionar("Novo cartão ou crediário", aoNovo) },
    ) { modifier ->
        val vc = credito ?: return@Subtela
        val contas = vc.contasDeCredito
        val hoje = LocalContainer.current.relogio.hoje()
        // v0.12 (item 1): o número grande é o que falta pagar (devido + juros a pagar).
        fun faltaPagar(id: String) = vc.devido(id) + vc.jurosAPagar(id, hoje)
        if (contas.isEmpty()) {
            NkEstadoVazio(
                icone = IconesNk.de("cartao"),
                titulo = "Nenhum cartão ainda",
                texto = "Cadastre seus cartões de crédito e crediários (carnês, boletos parcelados). Eles nunca entram no Disponível.",
                modifier = modifier,
                acao = { NkBotaoPrimario("Cadastrar cartão ou crediário", aoNovo) },
            )
            return@Subtela
        }
        LazyColumn(modifier.fillMaxSize()) {
            for ((titulo, natureza) in listOf("Cartões" to Natureza.CARTAO, "Crediários" to Natureza.CREDIARIO)) {
                val doTipo = contas.filter { it.natureza == natureza && !it.arquivada }
                if (doTipo.isEmpty()) continue
                item(key = "t-$titulo") {
                    NkCabecalhoSecao(titulo) { NkValor(doTipo.sumOf { faltaPagar(it.id) }, tamanho = com.hkawzz.nkote.ui.componentes.TamanhoValor.PEQUENO) }
                }
                for (c in doTipo) {
                    item(key = c.id) {
                        NkCartaoCredito(c.nome, descricaoDaContaDeCredito(c), vc.devido(c.id), c.limite, aoClicar = { aoAbrir(c.id) }, juros = vc.jurosAPagar(c.id, hoje))
                    }
                }
            }
            val arquivados = contas.filter { it.arquivada }
            if (mostrarArquivados && arquivados.isNotEmpty()) {
                item(key = "t-arquivados") { NkCabecalhoSecao("Arquivados") }
                for (c in arquivados) item(key = c.id) {
                    NkCartaoCredito(c.nome, descricaoDaContaDeCredito(c), vc.devido(c.id), c.limite, aoClicar = { aoAbrir(c.id) }, juros = vc.jurosAPagar(c.id, hoje))
                }
            }
            if (mostrarArquivados && arquivados.isEmpty()) item { NkTextoAjuda("Nenhum cartão ou crediário arquivado.") }
            item { NkTextoAjuda("Falta pagar é a soma das parcelas em aberto, com os juros. Nunca entra no Disponível.") }
            item { Spacer(Modifier.height(Espaco.fimDeListaComBotao)) }
        }
    }
}

class ContaCreditoFormViewModel(private val container: AppContainer, private val id: String?) : ViewModel() {
    var carregado by mutableStateOf(id == null); private set
    var nome by mutableStateOf("")
    var natureza by mutableStateOf(Natureza.CARTAO)
    var limiteTexto by mutableStateOf("0,00")
    var fechamentoTexto by mutableStateOf("")
    var vencimentoTexto by mutableStateOf("")
    var icone by mutableStateOf<String?>(null)
    var cor by mutableStateOf<Long?>(null)
    var erro by mutableStateOf<String?>(null); private set
    var salvando by mutableStateOf(false); private set
    private var original: Conta? = null
    val editando get() = id != null

    init {
        if (id != null) viewModelScope.launch {
            container.contas.buscar(id)?.let { c ->
                original = c
                nome = c.nome; natureza = c.natureza
                limiteTexto = Dinheiro.formatarSemSimbolo(c.limite ?: 0)
                fechamentoTexto = c.diaFechamento?.toString().orEmpty()
                vencimentoTexto = c.diaVencimento?.toString().orEmpty()
                icone = c.icone; cor = c.cor
            }
            carregado = true
        }
    }

    /** v0.6 (A3): o motivo de não poder excluir (a tela oferece arquivar). */
    var bloqueio by mutableStateOf<String?>(null)
    var confirmarExclusao by mutableStateOf(false)

    fun excluir(aoTerminar: () -> Unit) {
        val alvo = id ?: return
        confirmarExclusao = false
        viewModelScope.launch {
            when (val r = container.contas.excluir(alvo)) {
                com.hkawzz.nkote.dados.ContaRepositorio.ResultadoExclusao.Excluida, com.hkawzz.nkote.dados.ContaRepositorio.ResultadoExclusao.NaoEncontrada -> aoTerminar()
                is com.hkawzz.nkote.dados.ContaRepositorio.ResultadoExclusao.TemVinculos -> bloqueio = r.motivo
                is com.hkawzz.nkote.dados.ContaRepositorio.ResultadoExclusao.TemMovimentacoes -> bloqueio = "Tem ${r.quantidade} movimentação(ões)."
            }
        }
    }

    fun arquivar(aoTerminar: () -> Unit) {
        val alvo = id ?: return
        bloqueio = null
        viewModelScope.launch {
            when (val r = container.contas.arquivar(alvo)) {
                is Resultado.Sucesso -> aoTerminar()
                is Resultado.Falha -> erro = r.mensagem
            }
        }
    }

    fun salvar(aoTerminar: () -> Unit) {
        val limite = Dinheiro.ler(limiteTexto)?.takeIf { it > 0 }
        val base = original ?: Conta("", "", natureza, null, 0, container.relogio.hoje())
        val conta = base.copy(
            nome = nome.trim(), natureza = natureza, tipoBeneficio = null, saldoInicial = 0,
            limite = if (natureza == Natureza.CARTAO) limite else null,
            diaFechamento = if (natureza == Natureza.CARTAO) fechamentoTexto.trim().toIntOrNull() else null,
            diaVencimento = vencimentoTexto.trim().toIntOrNull(),
            icone = icone, cor = cor,
        )
        Validacao.conta(conta)?.let { erro = it; return }
        salvando = true
        viewModelScope.launch {
            val antes = id?.let { container.contas.buscar(it) }
            val r = if (id == null) container.contas.criar(conta) else container.contas.editar(conta)
            // v0.13 (item 7): o mesmo "Desfazer" do PC.
            if (r is Resultado.Sucesso) {
                if (id == null) container.desfazer.oferecer("${conta.natureza.rotulo} cadastrado") { desfazerCriacaoDeConta(r.valor as String) }
                else if (antes != null) container.desfazer.oferecer("Alterações salvas") { contas.editar(antes) }
            }
            salvando = false
            when (r) {
                is Resultado.Sucesso -> aoTerminar()
                is Resultado.Falha -> erro = r.mensagem
            }
        }
    }
}

/** Cadastro de cartão (limite, fechamento, vencimento) ou crediário. */
@Composable
fun ContaCreditoFormTela(id: String?, aoVoltar: () -> Unit) {
    val vm = nkViewModel(chave = "credito-form-$id") { ContaCreditoFormViewModel(it, id) }
    Subtela(titulo = if (vm.editando) "Editar" else "Novo cartão ou crediário", aoVoltar = aoVoltar) { modifier ->
        if (!vm.carregado) return@Subtela
        Column(
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Espaco.l, vertical = Espaco.xs),
            verticalArrangement = Arrangement.spacedBy(Espaco.s),
        ) {
            if (!vm.editando) {
                EscolhaSegmentada(
                    listOf(Opcao(Natureza.CARTAO, "Cartão de crédito"), Opcao(Natureza.CREDIARIO, "Crediário")),
                    vm.natureza,
                    { vm.natureza = it },
                )
            }
            Text(
                if (vm.natureza == Natureza.CARTAO) "Compras entram na fatura pelo dia de fechamento. Pagar a fatura é uma transferência, não uma despesa."
                else "Carnê ou boleto parcelado de uma loja. Cada parcela é paga por transferência, sem despesa nova.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NkCampo("Nome", vm.nome, { vm.nome = it }, ajuda = if (vm.natureza == Natureza.CARTAO) "Ex.: Cartão do banco" else "Ex.: Loja de móveis")
            if (vm.natureza == Natureza.CARTAO) {
                CampoDinheiro("Limite (opcional)", vm.limiteTexto, { vm.limiteTexto = it }, ajuda = "Deixe 0,00 se não quiser acompanhar o limite.")
                NkCampo("Dia de fechamento", vm.fechamentoTexto, { vm.fechamentoTexto = it.filter(Char::isDigit).take(2) }, ajuda = "Compras a partir deste dia vão para a fatura seguinte.")
            }
            NkCampo(
                if (vm.natureza == Natureza.CARTAO) "Dia de vencimento" else "Dia de vencimento (opcional)",
                vm.vencimentoTexto,
                { vm.vencimentoTexto = it.filter(Char::isDigit).take(2) },
            )
            val padrao = AparenciaSugerida.daConta(vm.natureza, null)
            SeletorDeAparencia(vm.icone ?: padrao.icone, vm.cor ?: padrao.cor, { vm.icone = it }, { vm.cor = it })
            vm.erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            NkBotaoPrimario(if (vm.editando) "Salvar alterações" else "Cadastrar", { vm.salvar(aoVoltar) }, habilitado = !vm.salvando)
            if (vm.editando) {
                com.hkawzz.nkote.ui.componentes.NkBotaoSecundario("Excluir", { vm.confirmarExclusao = true })
                NkTextoAjuda("Excluir só é possível sem nenhuma compra, pagamento ou movimentação. Com histórico, arquive.")
            }
            Spacer(Modifier.height(Espaco.l))
        }
    }
    // Ao excluir, volta duas telas (o cartão deixou de existir): a navegação trata o retorno vazio.
    if (vm.confirmarExclusao) com.hkawzz.nkote.ui.componentes.DialogoConfirmacao(
        titulo = "Excluir “${vm.nome}”?", texto = "Fica no Registro de alterações.", textoConfirmar = "Excluir", destrutivo = true,
        aoConfirmar = { vm.excluir(aoVoltar) }, aoCancelar = { vm.confirmarExclusao = false },
    )
    vm.bloqueio?.let { motivo ->
        com.hkawzz.nkote.ui.componentes.DialogoConfirmacao(
            titulo = "Não dá para excluir", texto = motivo, textoConfirmar = "Arquivar",
            aoConfirmar = { vm.arquivar(aoVoltar) }, aoCancelar = { vm.bloqueio = null },
        )
    }
}

/**
 * v0.12 (item 1): em aberto (inclui as futuras) pela ordem de vencimento (o mês, no empate);
 * pagas da mais recente para a mais antiga.
 */
fun ordemDasFaturas(faturas: List<Fatura>): Pair<List<Fatura>, List<Fatura>> =
    faturas.filter { it.emAberto }.sortedWith(compareBy<Fatura>({ it.vencimento ?: it.mes.atEndOfMonth() }, { it.mes })) to
        faturas.filter { !it.emAberto }.sortedWith(compareByDescending<Fatura>({ it.mes }))

/** Uma linha de fatura; no crediário ([ehCartao] falso), "Parcelas de <mês>". */
@Composable
fun LinhaFatura(f: Fatura, ehCartao: Boolean, aoClicar: (() -> Unit)?) {
    val rotulo = when (f.status) {
        StatusObrigacao.QUITADA -> "Paga"
        // v0.9 (item 4): "venceu há X dias".
        StatusObrigacao.ATRASADA -> "Atrasada · ${f.vencimento?.let { Formatos.data(it) }} · " +
            (Formatos.venceuHa(f.vencimento, com.hkawzz.nkote.ui.LocalContainer.current.relogio.hoje()) ?: "")
        StatusObrigacao.PARCIAL -> "Em parte · vence ${f.vencimento?.let { Formatos.data(it) }}"
        StatusObrigacao.PENDENTE -> "Vence ${f.vencimento?.let { Formatos.data(it) }}"
    }
    NkListItem(
        titulo = (if (ehCartao) "Fatura de " else "Parcelas de ") + Formatos.mes(f.mes).lowercase(),
        subtitulo = rotulo,
        corSubtitulo = corDoStatus(f.status),
        fim = { if (f.restante > 0) NkValor(f.restante) else NkValor(f.total, tipo = com.hkawzz.nkote.ui.componentes.TipoValor.SECUNDARIO) },
        aoClicar = aoClicar,
    )
}

/**
 * Tela de um cartão ou crediário: devido, limite, faturas e compras.
 * As ações (nova compra, pagar) chegam nos PRs seguintes (F4 a F6).
 */
@Composable
fun ContaCreditoTela(
    id: String,
    aoVoltar: () -> Unit,
    aoEditar: () -> Unit,
    conteudoExtra: @Composable (VisaoCredito, Conta) -> Unit = { _, _ -> },
    aoAbrirFatura: ((java.time.YearMonth) -> Unit)? = null,
    botaoFlutuante: (@Composable () -> Unit)? = null,
) {
    val container = LocalContainer.current
    val credito by container.visaoCredito.collectAsState()
    val hoje: LocalDate = container.relogio.hoje()
    val conta = credito?.conta(id)
    var avisoArquivar by rememberSaveable { mutableStateOf<String?>(null) }
    avisoArquivar?.let { m ->
        com.hkawzz.nkote.ui.componentes.DialogoConfirmacao(
            titulo = "Não dá para arquivar", texto = m, textoConfirmar = "Entendi",
            aoConfirmar = { avisoArquivar = null }, aoCancelar = { avisoArquivar = null },
        )
    }
    Subtela(
        titulo = conta?.nome ?: "Cartão",
        aoVoltar = aoVoltar,
        acoes = {
            IconButton(onClick = aoEditar) { Icon(Icons.Rounded.Edit, contentDescription = "Editar") }
            // v0.5: arquivar tira o cartão das listas (ex.: um cartão "de mentira" usado para um empréstimo).
            // v0.6 (A3): arquivar é recusado com devido em aberto; o motivo aparece num aviso.
            val escopo = androidx.compose.runtime.rememberCoroutineScope()
            if (conta != null) androidx.compose.material3.TextButton(onClick = {
                escopo.launch {
                    when (val r = container.contas.arquivar(id, arquivar = !conta.arquivada)) {
                        is com.hkawzz.nkote.dados.Resultado.Sucesso -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { aoVoltar() }
                        is com.hkawzz.nkote.dados.Resultado.Falha -> avisoArquivar = r.mensagem
                    }
                }
            }) { Text(if (conta.arquivada) "Desarquivar" else "Arquivar") }
        },
        botaoFlutuante = botaoFlutuante,
    ) { modifier ->
        val vc = credito ?: return@Subtela
        if (conta == null) { LaunchedEffect(Unit) { aoVoltar() }; return@Subtela }
        val faturas = vc.faturas(id, hoje)
        // As listas do banco chegam uma de cada vez: só avisa se a diferença continuar por um tempo.
        val fecha = vc.invarianteFecha(id, hoje)
        var mostrarAviso by androidx.compose.runtime.remember { mutableStateOf(false) }
        LaunchedEffect(fecha) { if (fecha) mostrarAviso = false else { kotlinx.coroutines.delay(1_500); mostrarAviso = true } }
        LazyColumn(modifier.fillMaxSize()) {
            // v0.12 (item 1): "Falta pagar" (devido + juros a pagar) em destaque; a linha "da compra +
            // de juros" substitui o antigo quadro "Juros a pagar".
            item { NkCartaoCredito(conta.nome, descricaoDaContaDeCredito(conta), vc.devido(id), conta.limite, juros = vc.jurosAPagar(id, hoje)) }
            if (mostrarAviso && !fecha) {
                item {
                    NkCard(estilo = EstiloCard.ELEVADO) {
                        NkListItem(
                            "O devido não bate com as parcelas",
                            subtitulo = "Devido ${Dinheiro.formatar(vc.devido(id))} · parcelas em aberto ${Dinheiro.formatar(vc.restanteEmAberto(id, hoje) - vc.jurosAPagar(id, hoje))} sem os juros. Confira o Registro de alterações.",
                            corTitulo = RosaDespesa,
                            linhas = 3,
                        )
                    }
                }
            }
            item { conteudoExtra(vc, conta) }
            item { NkCabecalhoSecao(if (conta.natureza == Natureza.CARTAO) "Faturas" else "Parcelas por mês") }
            // v0.12 (item 1): abertas e futuras pela ordem de vencimento; as pagas numa seção
            // "Pagas (N)" recolhida no fim, da mais recente para a mais antiga (como no PC).
            val (abertas, pagas) = ordemDasFaturas(faturas)
            item {
                NkCard {
                    if (faturas.isEmpty()) NkTextoAjuda("Nenhuma compra ainda.")
                    if (faturas.isNotEmpty() && abertas.isEmpty()) NkTextoAjuda(if (conta.natureza == Natureza.CARTAO) "Nenhuma fatura em aberto." else "Nenhuma parcela em aberto.")
                    abertas.forEachIndexed { i, f ->
                        if (i > 0) NkDivisor()
                        LinhaFatura(f, conta.natureza == Natureza.CARTAO, aoAbrirFatura?.let { abrir -> { abrir(f.mes) } })
                    }
                }
            }
            if (pagas.isNotEmpty()) item(key = "pagas") {
                var abertasPagas by rememberSaveable(id) { mutableStateOf(false) }
                androidx.compose.material3.TextButton(onClick = { abertasPagas = !abertasPagas }, modifier = Modifier.padding(horizontal = Espaco.s)) {
                    Text((if (abertasPagas) "▾ " else "▸ ") + "Pagas (${pagas.size})")
                }
                // v0.13 (ADR 0054): abre e fecha no padrão de movimento.
                val reduzidas = com.hkawzz.nkote.ui.theme.LocalAnimacoesReduzidas.current
                androidx.compose.animation.AnimatedVisibility(
                    abertasPagas,
                    enter = com.hkawzz.nkote.ui.theme.Movimento.expandir(reduzidas),
                    exit = com.hkawzz.nkote.ui.theme.Movimento.recolher(reduzidas),
                ) {
                    NkCard {
                        pagas.forEachIndexed { i, f ->
                            if (i > 0) NkDivisor()
                            LinhaFatura(f, conta.natureza == Natureza.CARTAO, aoAbrirFatura?.let { abrir -> { abrir(f.mes) } })
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(Espaco.fimDeListaComBotao)) }
        }
    }
}

/** Ícone + nome de uma conta de crédito, para listas de escolha. */
@Composable
fun IconeContaCredito(c: Conta) = IconeDaConta(c)
