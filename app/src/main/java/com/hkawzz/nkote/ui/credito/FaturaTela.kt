package com.hkawzz.nkote.ui.credito

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dominio.ClassificacaoDiferenca
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.dominio.Fatura
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.PagamentoDeCompras
import com.hkawzz.nkote.dominio.ParteDoPagamento
import com.hkawzz.nkote.dominio.PlanoDasCompras
import com.hkawzz.nkote.dominio.ResultadoDasCompras
import com.hkawzz.nkote.dominio.SituacaoParcela
import com.hkawzz.nkote.dominio.StatusObrigacao
import com.hkawzz.nkote.dominio.VisaoCredito
import com.hkawzz.nkote.ui.Formatos
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.apagar.corDoStatus
import com.hkawzz.nkote.ui.componentes.CampoData
import com.hkawzz.nkote.ui.componentes.CampoDinheiro
import com.hkawzz.nkote.ui.componentes.CampoEscolha
import com.hkawzz.nkote.ui.componentes.EscolhaSegmentada
import com.hkawzz.nkote.ui.componentes.IconeDaConta
import com.hkawzz.nkote.ui.componentes.NkBotaoPrimario
import com.hkawzz.nkote.ui.componentes.NkCabecalhoSecao
import com.hkawzz.nkote.ui.componentes.NkCard
import com.hkawzz.nkote.ui.componentes.NkDivisor
import com.hkawzz.nkote.ui.componentes.NkListItem
import com.hkawzz.nkote.ui.componentes.NkTextoAjuda
import com.hkawzz.nkote.ui.componentes.NkValor
import com.hkawzz.nkote.ui.componentes.NkValorRotulado
import com.hkawzz.nkote.ui.componentes.Opcao
import com.hkawzz.nkote.ui.componentes.Subtela
import com.hkawzz.nkote.ui.componentes.TipoValor
import com.hkawzz.nkote.ui.nkViewModel
import com.hkawzz.nkote.ui.theme.Espaco
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

// A fatura do cartão (v0.4, F6). Regras 6B.4 e ADR 0015. v1.0.0 (ADR 0058): compras de várias
// faturas num pagamento só, e a pergunta quando o valor pago é diferente do esperado.

enum class ModoPagamentoFatura { VALOR, COMPRAS }

class FaturaViewModel(private val container: AppContainer, val contaId: String, val mes: YearMonth) : ViewModel() {
    var carregado by mutableStateOf(false); private set
    var modo by mutableStateOf(ModoPagamentoFatura.VALOR); private set
    var origemId by mutableStateOf<String?>(null)
    /** Um valor: null = o total em aberto até esta fatura (inclui as anteriores em atraso, 8.5). */
    var valorTexto by mutableStateOf<String?>(null); private set
    var data by mutableStateOf(container.relogio.hoje())
    var classificacao by mutableStateOf<ClassificacaoDiferenca?>(null)
    val escolhidas = mutableStateListOf<String>()
    /** Escolher compras: null = o total das compras marcadas. */
    var valorComprasTexto by mutableStateOf<String?>(null); private set
    /** O valor pago de cada compra que o dono corrigiu (as outras seguem a divisão sugerida). */
    val porCompraTexto = mutableStateMapOf<String, String>()
    var outrasAbertas by mutableStateOf(false)
    var erro by mutableStateOf<String?>(null)
    var mensagem by mutableStateOf<String?>(null)
    var salvando by mutableStateOf(false); private set

    init {
        viewModelScope.launch {
            container.visaoCredito.filterNotNull().first()
            origemId = contaPadraoParaPagar(container.visao.filterNotNull().first())
            carregado = true
        }
    }

    /** Mudou o que se paga ou quanto: a resposta sobre a diferença não vale mais. */
    private fun esquecerDiferenca() { classificacao = null; porCompraTexto.clear(); erro = null; mensagem = null }

    fun mudarModo(m: ModoPagamentoFatura) { if (m != modo) { modo = m; esquecerDiferenca() } }
    fun mudarValor(t: String) { valorTexto = t; esquecerDiferenca() }
    fun mudarValorDasCompras(t: String) { valorComprasTexto = t; esquecerDiferenca() }
    fun marcar(id: String, marcada: Boolean) {
        if (marcada) { if (id !in escolhidas) escolhidas.add(id) } else escolhidas.remove(id)
        valorComprasTexto = null
        esquecerDiferenca()
    }
    fun classificar(c: ClassificacaoDiferenca) { classificacao = c; erro = null }
    fun corrigirCompra(id: String, t: String) { porCompraTexto[id] = t; erro = null }
    fun porCompra(): Map<String, Long> = porCompraTexto.mapValues { Dinheiro.ler(it.value) ?: 0 }

    /** [valor] = o que a tela mostra em "Valor pago". */
    fun pagar(valor: Long) {
        val origem = origemId ?: run { erro = "Escolha a conta de onde sai o dinheiro."; return }
        salvando = true
        viewModelScope.launch {
            val r = when (modo) {
                ModoPagamentoFatura.VALOR -> container.pagamentosCredito.pagarFatura(contaId, mes, origem, data, valor, classificacao)
                ModoPagamentoFatura.COMPRAS ->
                    container.pagamentosCredito.pagarCompras(contaId, escolhidas.toList(), origem, data, valor, classificacao, porCompra())
            }
            container.desfazer.seDeuCerto(r, "Pagamento da fatura registrado") { id -> { pagamentosCredito.desfazer(id) } }
            salvando = false
            when (r) {
                is Resultado.Sucesso -> { escolhidas.clear(); valorTexto = null; valorComprasTexto = null; esquecerDiferenca(); mensagem = "Pagamento registrado." }
                is Resultado.Falha -> erro = r.mensagem
            }
        }
    }

    fun desfazer(transferenciaId: String) {
        viewModelScope.launch {
            when (val r = container.pagamentosCredito.desfazer(transferenciaId)) {
                is Resultado.Sucesso -> mensagem = "Pagamento desfeito."
                is Resultado.Falha -> erro = r.mensagem
            }
        }
    }
}

/**
 * A fatura de um mês: total, pago, abatido e restante; as compras (com o status de cada
 * uma); o pagamento (um valor, que cobre também faturas anteriores em aberto, ou
 * compras escolhidas, desta fatura e das outras em aberto); e os pagamentos feitos, com desfazer.
 * No crediário, mostra as parcelas do mês: cada uma é paga na tela dela.
 */
@Composable
fun FaturaTela(contaId: String, mes: YearMonth, aoVoltar: () -> Unit, aoAbrirParcela: (String) -> Unit) {
    val container = LocalContainer.current
    val vm = nkViewModel(chave = "fatura-$contaId-$mes") { FaturaViewModel(it, contaId, mes) }
    val visao by container.visao.collectAsState()
    val credito by container.visaoCredito.collectAsState()
    val hoje = container.relogio.hoje()
    val conta = credito?.conta(contaId)
    val ehCartao = conta?.natureza == Natureza.CARTAO

    Subtela(titulo = (if (ehCartao) "Fatura de " else "Parcelas de ") + Formatos.mes(mes).lowercase(), aoVoltar = aoVoltar) { modifier ->
        val v = visao ?: return@Subtela
        val vc = credito ?: return@Subtela
        if (conta == null || !vm.carregado) return@Subtela
        val f = vc.fatura(contaId, mes, hoje)
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
            if (f == null) { NkTextoAjuda("Nada neste mês."); return@Column }
            NkCard {
                Column(Modifier.padding(Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
                    Text("${conta.nome} · ${f.status.rotulo}" + (f.vencimento?.let { " · vence ${Formatos.data(it)}" } ?: ""), style = MaterialTheme.typography.bodySmall, color = corDoStatus(f.status))
                    Row {
                        NkValorRotulado("Falta pagar", f.restante, Modifier.weight(1f), corValor = corDoStatus(f.status))
                        NkValorRotulado("Total", f.total, Modifier.weight(1f))
                    }
                    if (f.jurosPendentes > 0) Text("Inclui ${Dinheiro.formatar(f.jurosPendentes)} de juros do parcelamento: viram despesa quando forem pagos.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (f.abatimentosGerais > 0) Text("${Dinheiro.formatar(f.abatimentosGerais)} abatidos sem escolher compras", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (f.status == StatusObrigacao.ATRASADA) Text("Atrasada: continua neste mês até ser paga. Nenhum juro é lançado sozinho.", style = MaterialTheme.typography.bodySmall, color = corDoStatus(f.status))
                }
            }

            NkCabecalhoSecao(if (ehCartao) "Compras" else "Parcelas")
            NkCard {
                f.parcelas.forEachIndexed { i, p ->
                    if (i > 0) NkDivisor()
                    LinhaDaCompra(p, vm, podeEscolher = ehCartao && vm.modo == ModoPagamentoFatura.COMPRAS && p.restante > 0, aoAbrirParcela)
                }
            }
            val outras = if (ehCartao && vm.modo == ModoPagamentoFatura.COMPRAS) vc.faturas(contaId, hoje).filter { it.mes != mes && it.emAberto } else emptyList()
            if (outras.isNotEmpty()) OutrasFaturas(outras, vm, aoAbrirParcela)

            // Pagamentos feitos nesta fatura (transferências), com desfazer.
            val ids = f.parcelas.map { it.obrigacao.id }.toSet()
            val transferencias = (vc.pagamentos.filter { it.obrigacaoId in ids }.map { it.movimentacaoId } +
                vc.pagamentosFatura.filter { it.contaCreditoId == contaId && it.mesReferencia == mes }.map { it.movimentacaoId }).distinct()
            if (transferencias.isNotEmpty()) {
                NkCabecalhoSecao("Pagamentos")
                NkCard {
                    transferencias.forEachIndexed { i, id ->
                        if (i > 0) NkDivisor()
                        val t = v.movimentacoes.firstOrNull { it.id == id }
                        val origem = v.conta(t?.contaId)
                        // v1.0.0 (ADR 0058): o pagamento aparece em todas as faturas que ele tocou.
                        val meses = vc.pagamentos.filter { it.movimentacaoId == id }.mapNotNull { p -> vc.obrigacoes.firstOrNull { it.id == p.obrigacaoId }?.mesReferencia }.distinct().sorted()
                        val outrosMeses = meses - mes
                        val abatidos = vc.pagamentosFatura.filter { it.movimentacaoId == id }.map { it.mesReferencia }.distinct().sorted() - mes - outrosMeses.toSet()
                        NkListItem(
                            titulo = Dinheiro.formatar(t?.valor ?: 0),
                            subtitulo = listOfNotNull(t?.data?.let { Formatos.data(it) }, origem?.nome).joinToString(" · "),
                            inicio = { origem?.let { IconeDaConta(it) } },
                            fim = { TextButton(onClick = { vm.desfazer(id) }) { Text("Desfazer") } },
                        )
                        if (outrosMeses.isNotEmpty() || abatidos.isNotEmpty()) Text(
                            listOfNotNull(
                                outrosMeses.takeIf { it.isNotEmpty() }?.let { l -> "inclui compras de ${emLista(l.map(::nomeDoMes))}" },
                                abatidos.takeIf { it.isNotEmpty() }?.let { l -> "inclui abatimento em ${emLista(l.map(::nomeDoMes))}" },
                            ).joinToString(" e ").replaceFirstChar { it.uppercase() } + ". Desfazer desfaz o pagamento inteiro, em todas as faturas.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = Espaco.m, end = Espaco.m, bottom = Espaco.s),
                        )
                    }
                }
            }

            if (ehCartao && vc.restanteEmAberto(contaId, hoje) > 0) {
                Column(Modifier.padding(horizontal = Espaco.l), verticalArrangement = Arrangement.spacedBy(Espaco.s)) {
                    Text("Pagar", style = MaterialTheme.typography.titleMedium)
                    EscolhaSegmentada(
                        listOf(Opcao(ModoPagamentoFatura.VALOR, "Um valor"), Opcao(ModoPagamentoFatura.COMPRAS, "Escolher compras")),
                        vm.modo, vm::mudarModo,
                    )
                    CampoEscolha("Pagar com", opcoesPagarCom(v, vm.origemId), vm.origemId, { vm.origemId = it })
                    CampoData("Data do pagamento", vm.data, { vm.data = it })
                    if (vm.modo == ModoPagamentoFatura.VALOR) PagarUmValor(vm, vc, conta, mes, hoje) else PagarCompras(vm, vc, conta, hoje)
                    vm.erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    vm.mensagem?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                }
            } else if (!ehCartao) {
                NkTextoAjuda("No crediário, cada parcela é paga na tela dela: toque na parcela.")
                vm.erro?.let { NkTextoAjuda(it) }
            }
            Spacer(Modifier.height(Espaco.xl))
        }
    }
}

private fun nomeDoMes(m: YearMonth) = Formatos.mes(m).lowercase()
private fun emLista(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " e " + l.last()

/** Uma compra na fatura; em "Escolher compras", com a caixa de marcar. */
@Composable
private fun LinhaDaCompra(p: SituacaoParcela, vm: FaturaViewModel, podeEscolher: Boolean, aoAbrirParcela: (String) -> Unit) {
    val id = p.obrigacao.id
    val marcada = id in vm.escolhidas
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { if (podeEscolher) vm.marcar(id, !marcada) else aoAbrirParcela(id) }) {
        if (podeEscolher) Checkbox(marcada, onCheckedChange = { vm.marcar(id, it) })
        NkListItem(
            titulo = p.obrigacao.descricao,
            subtitulo = p.status.rotulo + if (p.quitadaPelaFatura) " (pela fatura)" else "",
            corSubtitulo = corDoStatus(p.status),
            fim = { if (p.restante > 0) NkValor(p.restante) else NkValor(p.obrigacao.valorPrevisto, tipo = TipoValor.SECUNDARIO) },
            modifier = Modifier.weight(1f),
        )
    }
}

/** v1.0.0 (item 11): as compras das outras faturas em aberto, por mês. Começa recolhida. */
@Composable
private fun OutrasFaturas(faturas: List<Fatura>, vm: FaturaViewModel, aoAbrirParcela: (String) -> Unit) {
    val marcadas = faturas.flatMap { it.parcelas }.count { it.obrigacao.id in vm.escolhidas }
    NkCard {
        NkListItem(
            titulo = "Outras faturas em aberto",
            subtitulo = "${faturas.size} fatura${if (faturas.size > 1) "s" else ""}" + if (marcadas > 0) " · $marcadas marcada${if (marcadas > 1) "s" else ""}" else "",
            fim = { Text(if (vm.outrasAbertas) "Recolher" else "Mostrar", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) },
            aoClicar = { vm.outrasAbertas = !vm.outrasAbertas },
        )
        if (vm.outrasAbertas) for (f in faturas) {
            NkDivisor()
            Text("Fatura de ${nomeDoMes(f.mes)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = Espaco.m, top = Espaco.s))
            for (p in f.parcelas.filter { it.restante > 0 }) LinhaDaCompra(p, vm, podeEscolher = true, aoAbrirParcela)
        }
    }
}

@Composable
private fun PerguntaSeDiferente(vm: FaturaViewModel, valor: Long, esperado: Long) {
    if (valor <= 0 || valor == esperado) return
    val aMenos = valor < esperado
    PerguntaDaDiferenca(
        "Você está pagando ${Dinheiro.formatar(kotlin.math.abs(esperado - valor))} a ${if (aMenos) "menos" else "mais"}. O que é essa diferença?",
        if (aMenos) ClassificacaoDiferenca.quandoPagaMenos else ClassificacaoDiferenca.quandoPagaMais, vm.classificacao, vm::classificar,
    )
}

@Composable
private fun VaiSerRegistrado(linhas: List<String>) {
    NkCard(estilo = com.hkawzz.nkote.ui.componentes.EstiloCard.ELEVADO) {
        Column(Modifier.padding(Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xxs)) {
            Text("Vai ser registrado:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (l in linhas) Text("• $l", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** As linhas de juros, encargo e desconto de um plano (as mesmas nos dois modos). */
private fun linhasDaDiferenca(p: PlanoDasCompras): List<String> = listOfNotNull(
    if (p.juros > 0) "Despesa de ${Dinheiro.formatar(p.juros)} de juros do parcelamento (Encargos financeiros)" else null,
    if (p.encargo > 0) "Despesa de ${Dinheiro.formatar(p.encargo)} de ${p.classificacao?.rotulo?.lowercase()} (Encargos financeiros)" else null,
    if (p.abatimento > 0) "${p.classificacao?.rotulo} de ${Dinheiro.formatar(p.abatimento)}: reduz o que você deve (não é receita)" else null,
)

@Composable
private fun PagarUmValor(vm: FaturaViewModel, vc: VisaoCredito, conta: Conta, mes: YearMonth, hoje: LocalDate) {
    val total = PagamentoDeCompras.totalAte(vc, conta.id, mes, hoje)
    if (total <= 0) {
        Text("Nada em aberto até esta fatura. Para pagar compras de outra, use “Escolher compras”.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    val texto = vm.valorTexto ?: Dinheiro.formatarSemSimbolo(total)
    CampoDinheiro("Valor pago", texto, vm::mudarValor)
    val valor = Dinheiro.ler(texto) ?: 0
    val abertas = vc.faturas(conta.id, hoje).filter { it.mes <= mes && it.emAberto }
    val anteriores = abertas.filter { it.mes < mes }
    if (anteriores.isNotEmpty()) {
        Text("Inclui ${Dinheiro.formatar(anteriores.sumOf { it.restante })} de faturas anteriores em aberto: o valor paga primeiro a mais antiga.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    PerguntaSeDiferente(vm, valor, total)
    val respondida = valor == total || vm.classificacao != null
    // Desconto ou outro abatimento quita as faturas; parcial (ou ainda sem resposta) abate da mais antiga em diante.
    val quitando = if (valor < total && vm.classificacao != null && vm.classificacao != ClassificacaoDiferenca.PARCIAL)
        PagamentoDeCompras.planejar(PagamentoDeCompras.dasFaturasAte(vc, conta.id, mes, hoje), valor, vm.classificacao) else null
    (quitando as? ResultadoDasCompras.Invalido)?.let { Text(it.mensagem, color = MaterialTheme.colorScheme.error) }
    if (valor > 0 && respondida && quitando !is ResultadoDasCompras.Invalido) {
        val dist = vc.distribuir(conta.id, valor, mes, hoje)
        VaiSerRegistrado(
            listOf("Transferência de ${Dinheiro.formatar(valor)} para o ${conta.nome} (não é despesa)") +
                if (quitando is ResultadoDasCompras.Pronto) abertas.map { "Fatura de ${nomeDoMes(it.mes)} quitada (${Dinheiro.formatar(it.restante)})" } + linhasDaDiferenca(quitando.plano)
                else dist.partes.map { parte ->
                    when (parte) {
                        is ParteDoPagamento.FaturaInteira -> "Fatura de ${nomeDoMes(parte.mes)} quitada (${Dinheiro.formatar(parte.valor)})"
                        is ParteDoPagamento.AbatimentoGeral -> "${Dinheiro.formatar(parte.valor)} abatidos da fatura de ${nomeDoMes(parte.mes)}, sem quitar compras"
                    }
                } + listOfNotNull(if (dist.excedente > 0) "Despesa de ${Dinheiro.formatar(dist.excedente)} de ${vm.classificacao!!.rotulo.lowercase()} (Encargos financeiros)" else null),
        )
    }
    NkBotaoPrimario("Confirmar pagamento", { vm.pagar(valor) }, habilitado = valor > 0 && respondida && quitando !is ResultadoDasCompras.Invalido && vm.origemId != null && !vm.salvando)
}

@Composable
private fun PagarCompras(vm: FaturaViewModel, vc: VisaoCredito, conta: Conta, hoje: LocalDate) {
    val compras = PagamentoDeCompras.emAberto(vc, conta.id, hoje).filter { it.obrigacao.id in vm.escolhidas }
    val total = compras.sumOf { it.restante }
    Text(
        if (compras.isEmpty()) "Marque as compras que você está pagando." else "Total das compras escolhidas: ${Dinheiro.formatar(total)}",
        style = MaterialTheme.typography.bodyMedium,
    )
    if (compras.isEmpty()) {
        NkBotaoPrimario("Pagar compras escolhidas", {}, habilitado = false)
        return
    }
    val texto = vm.valorComprasTexto ?: Dinheiro.formatarSemSimbolo(total)
    CampoDinheiro("Valor pago", texto, vm::mudarValorDasCompras)
    val valor = Dinheiro.ler(texto) ?: 0
    PerguntaSeDiferente(vm, valor, total)
    if (compras.size > 1 && valor > 0 && valor != total && vm.classificacao != null) {
        Text("Quanto foi de cada compra", style = MaterialTheme.typography.titleSmall)
        Text("Dividido na proporção de cada uma. Corrija se foi diferente: a soma tem de dar o valor pago.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PagamentoDeCompras.sugerir(compras, valor).forEachIndexed { i, sugerido ->
            val o = compras[i].obrigacao
            CampoDinheiro("${o.descricao} (${nomeDoMes(o.mesReferencia!!)})", vm.porCompraTexto[o.id] ?: Dinheiro.formatarSemSimbolo(sugerido), { vm.corrigirCompra(o.id, it) })
        }
    }
    val r = PagamentoDeCompras.planejar(compras, valor, vm.classificacao, vm.porCompra())
    if (r is ResultadoDasCompras.Invalido && valor > 0) Text(r.mensagem, color = MaterialTheme.colorScheme.error)
    if (r is ResultadoDasCompras.Pronto) {
        val meses = compras.map { it.obrigacao.mesReferencia }.distinct().size
        VaiSerRegistrado(
            listOf("Transferência de ${Dinheiro.formatar(valor)} para o ${conta.nome} (não é despesa)") +
                r.plano.partes.map { p ->
                    "${p.compra.obrigacao.descricao}, fatura de ${nomeDoMes(p.compra.obrigacao.mesReferencia!!)}: ${Dinheiro.formatar(p.plano.totalPago)}, " +
                        if (p.plano.restanteDepois > 0) "ainda faltam ${Dinheiro.formatar(p.plano.restanteDepois)}" else "fica paga"
                } + linhasDaDiferenca(r.plano),
        )
        if (meses > 1) Text("É um pagamento só, de $meses faturas. Se você desfizer, ele é desfeito em todas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    NkBotaoPrimario("Pagar compras escolhidas", { vm.pagar(valor) }, habilitado = r is ResultadoDasCompras.Pronto && vm.origemId != null && !vm.salvando)
}
