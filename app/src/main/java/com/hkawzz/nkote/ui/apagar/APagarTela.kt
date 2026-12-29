package com.hkawzz.nkote.ui.apagar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.apagar.ItemAPagar
import com.hkawzz.nkote.apagar.TipoDeItem
import com.hkawzz.nkote.apagar.montarAPagar
import com.hkawzz.nkote.apagar.textoDeAntes
import com.hkawzz.nkote.dados.Visoes
import com.hkawzz.nkote.dominio.PrepararMes
import com.hkawzz.nkote.dominio.SituacaoObrigacao
import com.hkawzz.nkote.dominio.StatusObrigacao
import com.hkawzz.nkote.ui.Formatos
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.componentes.BotaoAdicionar
import com.hkawzz.nkote.ui.componentes.NkBotaoPrimario
import com.hkawzz.nkote.ui.componentes.NkBotaoSecundario
import com.hkawzz.nkote.ui.componentes.NkCabecalhoSecao
import com.hkawzz.nkote.ui.componentes.NkCard
import com.hkawzz.nkote.ui.componentes.NkDivisor
import com.hkawzz.nkote.ui.componentes.NkEstadoVazio
import com.hkawzz.nkote.ui.componentes.NkIconeRedondo
import com.hkawzz.nkote.ui.componentes.NkListItem
import com.hkawzz.nkote.ui.componentes.NkTextoAjuda
import com.hkawzz.nkote.ui.componentes.NkTituloTela
import com.hkawzz.nkote.ui.componentes.NkValor
import com.hkawzz.nkote.ui.componentes.NkValorRotulado
import com.hkawzz.nkote.ui.nkViewModel
import com.hkawzz.nkote.ui.theme.Espaco
import com.hkawzz.nkote.ui.theme.Lilas
import com.hkawzz.nkote.ui.theme.RosaDespesa
import com.hkawzz.nkote.ui.theme.TextoSecundario
import com.hkawzz.nkote.ui.theme.VerdeEntrada
import java.time.LocalDate
import java.time.YearMonth

/** Guarda o mês escolhido na aba A pagar (sobrevive à troca de abas). */
class APagarViewModel(container: AppContainer) : ViewModel() {
    var mes by mutableStateOf(YearMonth.from(container.relogio.hoje()))
}

/** Cor e ícone de cada status. */
fun corDoStatus(s: StatusObrigacao): Color = when (s) {
    StatusObrigacao.ATRASADA -> RosaDespesa
    StatusObrigacao.PARCIAL -> Lilas
    StatusObrigacao.PENDENTE -> TextoSecundario
    StatusObrigacao.QUITADA -> VerdeEntrada
}

/** v1.0.0 (regra 7.6): conta de mês anterior que ainda não venceu pede atenção, mas não é atraso (não é vermelho). */
val CorDeAtencao = Color(0xFFFACC15)

private fun iconeDoStatus(s: StatusObrigacao) = when (s) {
    StatusObrigacao.ATRASADA -> Icons.Rounded.Warning
    StatusObrigacao.PARCIAL -> Icons.Rounded.Refresh
    StatusObrigacao.PENDENTE -> Icons.Rounded.DateRange
    StatusObrigacao.QUITADA -> Icons.Rounded.CheckCircle
}

/** Linha de uma conta a pagar: descrição, vencimento, quanto falta e o status. */
@Composable
fun LinhaObrigacao(s: SituacaoObrigacao, aoClicar: () -> Unit) {
    val o = s.obrigacao
    val hoje = LocalContainer.current.relogio.hoje()
    // v0.9 (item 4): atrasada mostra a data e "venceu há X dias" em vermelho, no lugar do "ref.".
    val atrasada = s.status == StatusObrigacao.ATRASADA
    val vence = when {
        atrasada -> "${Formatos.data(o.vencimento!!)} · ${Formatos.venceuHa(o.vencimento, hoje)}"
        else -> o.vencimento?.let { "Vence ${Formatos.data(it)}" } ?: "Sem vencimento"
    }
    NkListItem(
        titulo = o.descricao,
        subtitulo = "$vence · ${o.origem.rotulo}",
        corSubtitulo = if (atrasada) RosaDespesa else MaterialTheme.colorScheme.onSurfaceVariant,
        inicio = { NkIconeRedondo(iconeDoStatus(s.status), corDoStatus(s.status)) },
        fim = {
            Column(horizontalAlignment = Alignment.End) {
                if (s.status == StatusObrigacao.QUITADA) {
                    NkValor(o.valorPrevisto + s.acrescimos - s.abatimentos, cor = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    NkValor(s.restante)
                }
                Text(s.status.rotulo, style = MaterialTheme.typography.labelMedium, color = corDoStatus(s.status))
            }
        },
        aoClicar = aoClicar,
    )
}

/** Uma fatura (ou mês de crediário) em A pagar. v0.9 (item 4): atrasada mostra "venceu há X dias" em vermelho. */
@Composable
private fun LinhaFaturaAPagar(c: com.hkawzz.nkote.dominio.Conta, f: com.hkawzz.nkote.dominio.Fatura, hoje: LocalDate, aoClicar: () -> Unit) {
    val atrasada = f.status == StatusObrigacao.ATRASADA
    NkListItem(
        titulo = (if (c.natureza == com.hkawzz.nkote.dominio.Natureza.CARTAO) "Fatura " else "Parcelas ") + c.nome,
        subtitulo = if (atrasada) {
            "${f.vencimento?.let { Formatos.data(it) }} · ${Formatos.venceuHa(f.vencimento, hoje)}"
        } else {
            f.vencimento?.let { "Vence ${Formatos.data(it)}" } ?: "Sem vencimento"
        },
        corSubtitulo = if (atrasada) RosaDespesa else MaterialTheme.colorScheme.onSurfaceVariant,
        inicio = { NkIconeRedondo(iconeDoStatus(f.status), corDoStatus(f.status)) },
        fim = {
            Column(horizontalAlignment = Alignment.End) {
                if (f.restante > 0) NkValor(f.restante) else NkValor(f.total, cor = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(f.status.rotulo, style = MaterialTheme.typography.labelMedium, color = corDoStatus(f.status))
            }
        },
        aoClicar = aoClicar,
    )
}

/** Uma parcela de empréstimo recebido em A pagar. */
@Composable
private fun LinhaParcelaAPagar(p: com.hkawzz.nkote.dominio.ParcelaEmprestimo, nomeDaConta: String?, aoClicar: () -> Unit) {
    NkListItem(
        titulo = p.obrigacao.descricao,
        subtitulo = com.hkawzz.nkote.ui.emprestimos.rotuloDaParcela(p) + (nomeDaConta?.let { " · $it" } ?: ""),
        corSubtitulo = if (p.atrasada) RosaDespesa else corDoStatus(p.situacao.status),
        inicio = { NkIconeRedondo(iconeDoStatus(if (p.atrasada) StatusObrigacao.ATRASADA else p.situacao.status), if (p.atrasada) RosaDespesa else corDoStatus(p.situacao.status)) },
        fim = {
            Column(horizontalAlignment = Alignment.End) {
                if (p.restante > 0) NkValor(p.restante) else NkValor(p.valor, cor = MaterialTheme.colorScheme.onSurfaceVariant)
                if (p.atrasada) Text(StatusObrigacao.ATRASADA.rotulo, style = MaterialTheme.typography.labelMedium, color = RosaDespesa)
            }
        },
        aoClicar = aoClicar,
    )
}

/** Uma linha de "Atrasadas" (conta, fatura ou parcela), em vermelho, com "venceu há X dias". */
@Composable
private fun LinhaAtrasada(i: ItemAPagar, hoje: LocalDate, credor: String?, aoClicar: () -> Unit) {
    val fim = when (i.tipo) {
        TipoDeItem.CONTA_FIXA, TipoDeItem.CONTA_AVULSA -> i.tipo.rotulo
        TipoDeItem.EMPRESTIMO -> credor
        else -> null
    }
    NkListItem(
        titulo = i.nome,
        subtitulo = listOfNotNull(i.vencimento?.let { Formatos.data(it) }, Formatos.venceuHa(i.vencimento, hoje), fim).joinToString(" · "),
        corSubtitulo = RosaDespesa,
        linhas = 3, // v1.0.0: a data, o atraso e o tipo aparecem inteiros
        inicio = { NkIconeRedondo(iconeDoStatus(StatusObrigacao.ATRASADA), RosaDespesa) },
        fim = {
            Column(horizontalAlignment = Alignment.End) {
                NkValor(i.restante)
                Text(StatusObrigacao.ATRASADA.rotulo, style = MaterialTheme.typography.labelMedium, color = RosaDespesa)
            }
        },
        aoClicar = aoClicar,
    )
}

/**
 * v1.0.0 (regra 7.6): uma conta de mês anterior, com a data, a situação real e o mês dela.
 * Também usada na conferência do Preparar (sem [aoClicar]).
 */
@Composable
fun LinhaDeAntes(i: ItemAPagar, hoje: LocalDate, aoClicar: (() -> Unit)? = null) {
    val cor = when {
        i.status == StatusObrigacao.ATRASADA -> RosaDespesa
        i.vencimento != null -> CorDeAtencao
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    NkListItem(
        titulo = i.nome,
        subtitulo = textoDeAntes(i, hoje),
        corSubtitulo = cor,
        linhas = 2,
        inicio = { NkIconeRedondo(iconeDoStatus(i.status), cor) },
        fim = {
            Column(horizontalAlignment = Alignment.End) {
                NkValor(i.restante)
                if (i.status == StatusObrigacao.PARCIAL) Text(i.status.rotulo, style = MaterialTheme.typography.labelMedium, color = corDoStatus(i.status))
            }
        },
        aoClicar = aoClicar,
    )
}

/**
 * Aba A pagar: as contas do mês escolhido (pelo mês de referência) e as de meses anteriores
 * que faltam pagar (continuam no mês delas, ADR 0013). As seções e o "Falta pagar" vêm do
 * :nucleo ([montarAPagar]), os mesmos do PC e da revisão do Preparar.
 */
@Composable
fun APagarTela(
    aoNova: (YearMonth) -> Unit,
    aoAbrir: (String) -> Unit,
    aoContasFixas: () -> Unit,
    aoAbrirFatura: (String, YearMonth) -> Unit = { _, _ -> },
    aoAbrirParcelaEmprestimo: (String) -> Unit = {},
    aoPreparar: (YearMonth) -> Unit = {},
    avisoExterno: String? = null,
) {
    val container = LocalContainer.current
    val vm = nkViewModel { APagarViewModel(it) }
    val visao by container.visaoAPagar.collectAsState()
    val financeira by container.visao.collectAsState()
    val credito by container.visaoCredito.collectAsState()
    val emprestimos by container.visaoEmprestimos.collectAsState()
    val hoje = container.relogio.hoje()

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = { BotaoAdicionar("Nova conta a pagar") { aoNova(vm.mes) } },
    ) { espaco ->
        val v = visao ?: return@Scaffold
        val vc = credito ?: return@Scaffold
        val ve = emprestimos ?: return@Scaffold
        val lista = montarAPagar(Visoes(financeira ?: return@Scaffold, v, vc, ve), vm.mes, hoje)
        val doMes = v.doMes(vm.mes, hoje).filter { it.obrigacao.mesReferencia == vm.mes && it.obrigacao.emprestimoId == null }
            .sortedWith(compareBy({ it.status == StatusObrigacao.QUITADA }, { it.obrigacao.vencimento }))
        // v0.4: faturas de cartão e meses de crediário (uma linha por fatura) deste mês.
        val faturas = vc.contasDeCredito.flatMap { c -> vc.faturas(c.id, hoje).map { c to it } }
            .filter { (_, f) -> f.mes == vm.mes }.sortedBy { it.first.nome }
        // v0.5 (6E.11): parcelas de empréstimo RECEBIDO deste mês. As de concedido nunca aparecem aqui.
        val parcelasEmprestimo = ve.situacoes(com.hkawzz.nkote.dominio.TipoEmprestimo.RECEBIDO, hoje).flatMap { s -> s.parcelas.map { s to it } }
            .filter { (_, p) -> p.obrigacao.mesReferencia == vm.mes }.sortedBy { it.second.obrigacao.vencimento }
        fun abrir(i: ItemAPagar) = when (i.tipo) {
            TipoDeItem.CONTA_FIXA, TipoDeItem.CONTA_AVULSA -> aoAbrir(i.id)
            TipoDeItem.FATURA, TipoDeItem.CREDIARIO -> aoAbrirFatura(i.contaId!!, i.referencia ?: vm.mes)
            TipoDeItem.EMPRESTIMO -> aoAbrirParcelaEmprestimo(i.id)
        }

        LazyColumn(Modifier.padding(espaco).fillMaxSize()) {
            item { NkTituloTela("A pagar") }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = Espaco.xs), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.mes = vm.mes.minusMonths(1) }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Mês anterior")
                    }
                    Text(Formatos.mes(vm.mes), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.mes = vm.mes.plusMonths(1) }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Próximo mês")
                    }
                }
            }
            item {
                val falta = lista.falta
                val pago = doMes.sumOf { it.pago }
                NkCard {
                    Row(Modifier.padding(Espaco.l)) {
                        NkValorRotulado("Falta pagar", falta, Modifier.weight(1f), corValor = if (falta > 0) RosaDespesa else null)
                        NkValorRotulado("Já pago (deste mês)", pago, Modifier.weight(1f), corValor = VerdeEntrada)
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = Espaco.m, vertical = Espaco.xs)) {
                    // v1.0.0 (regra 7.6): um botão só. Na virada do mês (mês atual, ou o próximo na última
                    // semana), enquanto houver conta fixa a lançar, ele fica em destaque com o porquê.
                    val mesAtual = YearMonth.from(hoje)
                    val naVirada = vm.mes == mesAtual || (vm.mes == mesAtual.plusMonths(1) && hoje.dayOfMonth > hoje.lengthOfMonth() - 7)
                    val preparar = "Preparar ${Formatos.mes(vm.mes).lowercase()}"
                    when {
                        v.contasFixas.none { !it.arquivada } -> NkBotaoSecundario("Cadastrar contas fixas", aoContasFixas)
                        naVirada && PrepararMes.deveSugerir(v, vm.mes) -> {
                            NkBotaoPrimario(preparar, { aoPreparar(vm.mes) })
                            NkTextoAjuda("Há contas fixas que ainda não entraram neste mês. Nada é gravado antes de confirmar.")
                        }
                        else -> NkBotaoSecundario(preparar, { aoPreparar(vm.mes) })
                    }
                }
            }
            avisoExterno?.let { item { NkTextoAjuda(it) } }

            // v0.9 (item 4): tudo o que venceu e falta pagar fica junto, no topo, da mais antiga
            // para a mais nova. As outras seções mostram só o que ainda não venceu.
            if (lista.atrasadas.isNotEmpty()) {
                item { NkCabecalhoSecao("Atrasadas") }
                item {
                    NkCard {
                        lista.atrasadas.forEachIndexed { i, a ->
                            if (i > 0) NkDivisor()
                            LinhaAtrasada(a, hoje, ve.conta(a.contaId)?.nome) { abrir(a) }
                        }
                    }
                }
            }

            // v1.0.0 (regra 7.6): contas de meses anteriores que ainda não venceram, com o mês delas.
            for ((titulo, contas) in listOf(
                "De meses anteriores, a vencer" to lista.deAntesAVencer,
                "Sem vencimento, de meses anteriores" to lista.deAntesSemVencimento,
            )) if (contas.isNotEmpty()) {
                item { NkCabecalhoSecao(titulo) }
                item {
                    NkCard {
                        contas.forEachIndexed { i, a ->
                            if (i > 0) NkDivisor()
                            LinhaDeAntes(a, hoje) { abrir(a) }
                        }
                    }
                }
            }

            val faturasEmDia = faturas.filter { it.second.status != StatusObrigacao.ATRASADA }
            if (faturasEmDia.isNotEmpty()) {
                item { NkCabecalhoSecao("Cartões e crediários") }
                item {
                    NkCard {
                        faturasEmDia.forEachIndexed { i, (c, f) ->
                            if (i > 0) NkDivisor()
                            LinhaFaturaAPagar(c, f, hoje) { aoAbrirFatura(c.id, f.mes) }
                        }
                    }
                }
            }

            val parcelasEmDia = parcelasEmprestimo.filter { !it.second.atrasada }
            if (parcelasEmDia.isNotEmpty()) {
                item { NkCabecalhoSecao("Empréstimos a pagar") }
                item {
                    NkCard {
                        parcelasEmDia.forEachIndexed { i, (s, p) ->
                            if (i > 0) NkDivisor()
                            LinhaParcelaAPagar(p, ve.conta(s.emprestimo.contaId)?.nome) { aoAbrirParcelaEmprestimo(p.obrigacao.id) }
                        }
                    }
                }
            }

            val doMesEmDia = doMes.filter { it.status != StatusObrigacao.ATRASADA }
            if (doMes.isEmpty() || doMesEmDia.isNotEmpty()) item { NkCabecalhoSecao("Deste mês") }
            if (doMes.isEmpty()) {
                item {
                    NkEstadoVazio(
                        icone = Icons.Rounded.DateRange,
                        titulo = "Nada a pagar neste mês",
                        texto = "Prepare o mês para lançar as contas fixas ou adicione uma conta avulsa pelo +.",
                        modifier = Modifier.heightIn(min = 240.dp).height(280.dp),
                    )
                }
            } else if (doMesEmDia.isNotEmpty()) {
                item {
                    NkCard {
                        doMesEmDia.forEachIndexed { i, s ->
                            if (i > 0) NkDivisor()
                            LinhaObrigacao(s, { aoAbrir(s.obrigacao.id) })
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(Espaco.fimDeListaComBotao)) }
        }
    }
}
