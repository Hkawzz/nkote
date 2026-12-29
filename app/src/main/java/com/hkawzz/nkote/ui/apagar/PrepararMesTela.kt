package com.hkawzz.nkote.ui.apagar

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.apagar.faltaDeAntes
import com.hkawzz.nkote.apagar.montarAPagar
import com.hkawzz.nkote.apagar.revisao
import com.hkawzz.nkote.dados.FixaEscolhida
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dados.Visoes
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.dominio.PrepararMes
import com.hkawzz.nkote.dominio.VisaoAPagar
import com.hkawzz.nkote.ui.Formatos
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.componentes.CampoDinheiro
import com.hkawzz.nkote.ui.componentes.NkBotaoPrimario
import com.hkawzz.nkote.ui.componentes.NkBotaoSecundario
import com.hkawzz.nkote.ui.componentes.NkCabecalhoSecao
import com.hkawzz.nkote.ui.componentes.NkCard
import com.hkawzz.nkote.ui.componentes.NkDivisor
import com.hkawzz.nkote.ui.componentes.NkListItem
import com.hkawzz.nkote.ui.componentes.NkTextoAjuda
import com.hkawzz.nkote.ui.componentes.NkValor
import com.hkawzz.nkote.ui.componentes.NkValorRotulado
import com.hkawzz.nkote.ui.componentes.Subtela
import com.hkawzz.nkote.ui.nkViewModel
import com.hkawzz.nkote.ui.theme.Espaco
import com.hkawzz.nkote.ui.theme.RosaDespesa
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.YearMonth

// v0.6 (regra 7.6, ADR 0026): o assistente "Preparar [mês]". Nada é gravado antes de Confirmar.

class PrepararMesViewModel(private val container: AppContainer, val mes: YearMonth) : ViewModel() {
    var passo by mutableStateOf(1)
    var carregado by mutableStateOf(false); private set
    /** Passo 1: id da conta fixa → marcada; valor (texto). Todas começam marcadas. */
    val marcadas = mutableStateMapOf<String, Boolean>()
    val valores = mutableStateMapOf<String, String>()

    var erro by mutableStateOf<String?>(null)
    var salvando by mutableStateOf(false); private set

    init {
        viewModelScope.launch {
            val v = container.visaoAPagar.filterNotNull().first()
            for (s in PrepararMes.fixas(v, mes)) {
                marcadas[s.fixa.id] = true
                valores[s.fixa.id] = Dinheiro.formatarSemSimbolo(s.valorSugerido)
            }
            carregado = true
        }
    }

    fun escolhidas(v: VisaoAPagar): List<FixaEscolhida> = PrepararMes.fixas(v, mes)
        .filter { marcadas[it.fixa.id] == true }
        .map { FixaEscolhida(it.fixa.id, Dinheiro.ler(valores[it.fixa.id].orEmpty()) ?: 0) }

    fun confirmar(v: VisaoAPagar, aoTerminar: (String) -> Unit) {
        salvando = true
        viewModelScope.launch {
            val r = container.prepararMes.confirmar(mes, escolhidas(v), emptyList())
            salvando = false
            when (r) {
                is Resultado.Sucesso -> aoTerminar(
                    "${Formatos.mes(mes)} preparado: " + when (val n = r.valor.fixasLancadas) {
                        0 -> "nenhuma conta fixa nova."
                        1 -> "1 conta fixa lançada."
                        else -> "$n contas fixas lançadas."
                    },
                )
                is Resultado.Falha -> erro = r.mensagem
            }
        }
    }
}

private val TITULOS = listOf("Contas fixas", "Parcelas previstas", "O que falta pagar de antes", "Revisão")

@Composable
fun PrepararMesTela(mes: YearMonth, aoVoltar: () -> Unit, aoTerminar: (String) -> Unit = { aoVoltar() }) {
    val container = LocalContainer.current
    val vm = nkViewModel(chave = "preparar-$mes") { PrepararMesViewModel(it, mes) }
    val visao by container.visaoAPagar.collectAsState()
    val financeira by container.visao.collectAsState()
    val credito by container.visaoCredito.collectAsState()
    val emprestimos by container.visaoEmprestimos.collectAsState()
    val hoje = container.relogio.hoje()

    Subtela(titulo = "Preparar " + Formatos.mes(mes).lowercase(), aoVoltar = { if (vm.passo > 1) vm.passo-- else aoVoltar() }) { modifier ->
        val v = visao ?: return@Subtela
        if (!vm.carregado) return@Subtela
        val fixas = PrepararMes.fixas(v, mes)
        val parcelas = PrepararMes.parcelasPrevistas(credito, emprestimos, mes, hoje)
        // v1.0.0: a mesma lista da tela A pagar, para o total da revisão bater com o "Falta pagar".
        val lista = montarAPagar(Visoes(financeira ?: return@Subtela, v, credito ?: return@Subtela, emprestimos ?: return@Subtela), mes, hoje)
        Column(modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Espaco.l, vertical = Espaco.xs),
                verticalArrangement = Arrangement.spacedBy(Espaco.s),
            ) {
                Text("Passo ${vm.passo} de 4 · ${TITULOS[vm.passo - 1]}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                when (vm.passo) {
                    1 -> {
                        NkTextoAjuda("As contas fixas que ainda não entraram neste mês, todas marcadas, com o valor do mês anterior. Ajuste o valor ou desmarque a que não vai entrar.")
                        if (fixas.isEmpty()) NkTextoAjuda("Todas as contas fixas deste mês já foram lançadas.")
                        for (s in fixas) NkCard {
                            Column(Modifier.padding(Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = vm.marcadas[s.fixa.id] == true, onCheckedChange = { vm.marcadas[s.fixa.id] = it })
                                    Column(Modifier.weight(1f)) {
                                        Text(s.fixa.nome, style = MaterialTheme.typography.bodyLarge)
                                        Text(s.vencimento?.let { "Vence ${Formatos.data(it)}" } ?: "Sem vencimento", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (vm.marcadas[s.fixa.id] == true) {
                                    CampoDinheiro("Valor de ${s.fixa.nome}", vm.valores[s.fixa.id].orEmpty(), { vm.valores[s.fixa.id] = it })
                                }
                            }
                        }
                    }
                    2 -> {
                        NkTextoAjuda("Faturas, parcelas de crediário e de empréstimo deste mês. Só para conferência: elas já existem e não mudam aqui.")
                        if (parcelas.isEmpty()) NkTextoAjuda("Nenhuma parcela em aberto neste mês.")
                        else NkCard {
                            parcelas.forEachIndexed { i, p ->
                                if (i > 0) NkDivisor()
                                NkListItem(
                                    titulo = p.titulo,
                                    subtitulo = (p.vencimento?.let { (if (it < hoje) "Venceu " else "Vence ") + Formatos.data(it) } ?: "Sem vencimento") +
                                        (if (p.juros > 0) " · inclui ${Dinheiro.formatar(p.juros)} de juros" else ""),
                                    fim = { NkValor(p.valor) },
                                    linhas = 2,
                                )
                            }
                        }
                        if (parcelas.isNotEmpty()) NkValorRotulado("Total das parcelas, juros incluídos", parcelas.sumOf { it.valor })
                    }
                    3 -> {
                        NkTextoAjuda("Contas de meses anteriores que você ainda não pagou. Só para conferência: elas já aparecem em A pagar, com o mês e o vencimento delas, e nada muda aqui.")
                        val antes = lista.faltaDeAntes()
                        if (antes.vazio) NkTextoAjuda("Nada ficou para trás.")
                        for ((titulo, contas) in listOf("Atrasadas" to antes.atrasadas, "Ainda não venceram" to antes.aVencer, "Sem vencimento" to antes.semVencimento)) {
                            if (contas.isEmpty()) continue
                            NkCabecalhoSecao(titulo)
                            NkCard {
                                contas.forEachIndexed { i, a ->
                                    if (i > 0) NkDivisor()
                                    LinhaDeAntes(a, hoje)
                                }
                            }
                        }
                        if (!antes.vazio) NkValorRotulado("Total que falta de antes", antes.total)
                    }
                    else -> {
                        val escolhidas = vm.escolhidas(v)
                        val rev = lista.revisao(escolhidas.map { it.valor })
                        val antes = lista.faltaDeAntes()
                        NkCard {
                            Column(Modifier.padding(Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
                                LinhaDaRevisao("Contas do mês", rev.contasDoMes)
                                if (rev.contasJaNoMes > 0) DetalheDaRevisao("Já lançadas, a pagar: ${Dinheiro.formatar(rev.contasJaNoMes)}")
                                for (e in escolhidas) DetalheDaRevisao("${fixas.firstOrNull { it.fixa.id == e.contaFixaId }?.fixa?.nome} (entra agora): ${Dinheiro.formatar(e.valor)}")
                                NkDivisor()
                                LinhaDaRevisao("Parcelas do mês", rev.parcelas)
                                NkDivisor()
                                LinhaDaRevisao("O que falta de antes", rev.deAntes)
                                for ((rotulo, contas) in listOf("Atrasadas" to antes.atrasadas, "Ainda não venceram" to antes.aVencer, "Sem vencimento" to antes.semVencimento)) {
                                    if (contas.isNotEmpty()) DetalheDaRevisao("$rotulo: ${Dinheiro.formatar(contas.sumOf { it.restante })}")
                                }
                                NkDivisor()
                                NkValorRotulado("Falta pagar em ${Formatos.mes(mes).lowercase()}", rev.total)
                                DetalheDaRevisao("É o \"Falta pagar\" que vai aparecer em A pagar depois de confirmar.")
                            }
                        }
                        if (escolhidas.any { it.valor <= 0 }) Text("Toda conta fixa marcada precisa de um valor maior que zero.", color = RosaDespesa)
                        NkTextoAjuda("Nada foi gravado ainda. Ao confirmar, tudo é gravado de uma vez, com registro no Registro de alterações.")
                    }
                }
                vm.erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.height(Espaco.s))
            }
            Row(Modifier.fillMaxWidth().padding(Espaco.m), horizontalArrangement = Arrangement.spacedBy(Espaco.s)) {
                if (vm.passo > 1) NkBotaoSecundario("Voltar", { vm.passo-- }, Modifier.weight(1f))
                if (vm.passo < 4) NkBotaoPrimario("Próximo", { vm.passo++ }, Modifier.weight(1f))
                else NkBotaoPrimario("Confirmar", { vm.confirmar(v, aoTerminar) }, Modifier.weight(1f), habilitado = !vm.salvando && vm.escolhidas(v).none { it.valor <= 0 })
            }
        }
    }
}

@Composable
private fun LinhaDaRevisao(rotulo: String, valor: Long) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(rotulo, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    NkValor(valor)
}

@Composable
private fun DetalheDaRevisao(texto: String) =
    Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
