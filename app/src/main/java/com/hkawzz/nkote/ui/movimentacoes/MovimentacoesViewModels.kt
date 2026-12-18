package com.hkawzz.nkote.ui.movimentacoes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Saldos
import com.hkawzz.nkote.dominio.TipoMovimentacao
import com.hkawzz.nkote.dominio.VisaoFinanceira
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.YearMonth

/**
 * v0.9 (item 8): os filtros de Movimentações, combináveis. Sem filtro de data, vale o mês
 * escolhido no seletor; com data (um dia ou um intervalo), vale a data, que pode passar de um mês.
 */
data class FiltroMovimentacoes(
    val tipo: TipoMovimentacao? = null,
    val conta: String? = null,
    val de: java.time.LocalDate? = null,
    val ate: java.time.LocalDate? = null,
    val categorias: Set<String> = emptySet(),
) {
    val temData: Boolean get() = de != null && ate != null
    /** Algum filtro além do mês. */
    val ativo: Boolean get() = tipo != null || conta != null || temData || categorias.isNotEmpty()

    fun aplicar(movs: List<Movimentacao>, mes: YearMonth): List<Movimentacao> = movs.filter { m ->
        (if (temData) m.data in minOf(de!!, ate!!)..maxOf(de, ate) else YearMonth.from(m.data) == mes) &&
            (tipo == null || m.tipo == tipo) &&
            (conta == null || m.contaId == conta || m.contaDestinoId == conta) &&
            (categorias.isEmpty() || m.categoriaId in categorias)
    }

    companion object {
        /** Total do resultado: entradas e despesas separadas; transferências e ajustes não somam. */
        fun totais(movs: List<Movimentacao>): Pair<Long, Long> =
            movs.filter { it.tipo == TipoMovimentacao.ENTRADA }.sumOf { it.valor } to movs.filter { it.tipo == TipoMovimentacao.DESPESA }.sumOf { it.valor }
    }
}

/** Lista de movimentações: mês escolhido e filtros por tipo, conta, data e categoria. */
class MovimentacoesViewModel(container: AppContainer) : ViewModel() {
    val visao = container.visao
    var mes by mutableStateOf(YearMonth.from(container.relogio.hoje()))
    var filtro by mutableStateOf(FiltroMovimentacoes())
    /** Atalhos dos filtros antigos (tipo e conta). */
    var filtroTipo: TipoMovimentacao?
        get() = filtro.tipo
        set(v) { filtro = filtro.copy(tipo = v) }
    var filtroConta: String?
        get() = filtro.conta
        set(v) { filtro = filtro.copy(conta = v) }

    fun mesAnterior() { mes = mes.minusMonths(1) }
    fun proximoMes() { mes = mes.plusMonths(1) }
    fun limpar() { filtro = FiltroMovimentacoes() }

    fun filtrar(v: VisaoFinanceira): List<Movimentacao> = filtro.aplicar(v.movimentacoes, mes)
}

/** Como o ajuste é informado: pelo novo saldo (o app calcula a diferença) ou pela diferença. */
enum class ModoAjuste { NOVO_SALDO, DIFERENCA }

/**
 * Formulário de movimentação (os 4 tipos). `id == null` cria uma nova.
 * Os campos mudam conforme o tipo (ver a tela).
 */
class MovimentacaoFormViewModel(
    private val container: AppContainer,
    private val id: String?,
    contaInicial: String?,
    /** v0.9 (item 10): "Lançar a partir desta" já chega com o valor (em centavos). */
    valorInicial: Long? = null,
) : ViewModel() {

    var carregado by mutableStateOf(id == null); private set
    var tipo by mutableStateOf(TipoMovimentacao.DESPESA)
    var contaId by mutableStateOf(contaInicial)
    var contaDestinoId by mutableStateOf<String?>(null)
    var categoriaId by mutableStateOf<String?>(null)
    var valorTexto by mutableStateOf(valorInicial?.let { Dinheiro.formatarSemSimbolo(it) } ?: "0,00")
    var novoSaldoTexto by mutableStateOf("")
    var modoAjuste by mutableStateOf(ModoAjuste.NOVO_SALDO)
    var data by mutableStateOf(container.relogio.hoje())
    /** v0.12 (ADR 0045): a hora (opcional). Uma nova já vem com a hora de agora; pode ser apagada. */
    var hora by mutableStateOf(if (id == null) com.hkawzz.nkote.dominio.Horas.deMinutos(container.relogio.horaAgora()) else null)
    var descricao by mutableStateOf("")

    var erroValor by mutableStateOf<String?>(null); private set
    var erroGeral by mutableStateOf<String?>(null); private set
    var salvando by mutableStateOf(false); private set
    /** True se esta movimentação foi criada pelo botão Pagar (só muda pelo pagamento). */
    var ehPagamentoDeConta by mutableStateOf(false); private set
    /** v0.8 (D1): por que esta movimentação é protegida e qual tela a resolve. */
    var protecao by mutableStateOf<com.hkawzz.nkote.dados.Protecao?>(null); private set

    /** A movimentação como estava no banco (na edição). */
    private var original: Movimentacao? = null
    val editando: Boolean get() = id != null

    init {
        if (id != null) {
            viewModelScope.launch {
                ehPagamentoDeConta = container.movimentacoes.ehPagamentoDeConta(id)
                protecao = container.movimentacoes.protecao(id)
                container.movimentacoes.buscar(id)?.let { m ->
                    original = m
                    tipo = m.tipo
                    contaId = m.contaId
                    contaDestinoId = m.contaDestinoId
                    categoriaId = m.categoriaId
                    data = m.data
                    hora = m.hora
                    descricao = m.descricao
                    if (m.tipo == TipoMovimentacao.AJUSTE) {
                        modoAjuste = ModoAjuste.DIFERENCA
                        valorTexto = (if (m.valor < 0) "-" else "") + Dinheiro.formatarSemSimbolo(m.valor)
                    } else {
                        valorTexto = Dinheiro.formatarSemSimbolo(m.valor)
                    }
                }
                carregado = true
            }
        }
    }

    fun mudarTipo(novo: TipoMovimentacao) {
        tipo = novo
        if (!novo.temCategoria) categoriaId = null
        if (novo != TipoMovimentacao.TRANSFERENCIA) contaDestinoId = null
        erroValor = null
        erroGeral = null
    }

    /**
     * Saldo da conta SEM o efeito desta movimentação (na edição).
     * É a base para calcular o ajuste pelo novo saldo.
     */
    fun saldoBase(v: VisaoFinanceira, conta: String): Long {
        val sem = original?.let { Saldos.efeitoNaConta(it, conta) } ?: 0
        return v.saldo(conta) - sem
    }

    /** Valor do ajuste que será gravado, ou null se o que foi digitado é inválido. */
    fun valorDoAjuste(v: VisaoFinanceira): Long? {
        val conta = contaId ?: return null
        return when (modoAjuste) {
            ModoAjuste.NOVO_SALDO -> Dinheiro.ler(novoSaldoTexto)?.let { Saldos.valorDoAjuste(saldoBase(v, conta), it) }
            ModoAjuste.DIFERENCA -> Dinheiro.ler(valorTexto)
        }
    }

    fun salvar(aoTerminar: () -> Unit) {
        erroGeral = null
        viewModelScope.launch {
            val v = container.visao.filterNotNull().first()
            val valor = if (tipo == TipoMovimentacao.AJUSTE) valorDoAjuste(v) else Dinheiro.ler(valorTexto)
            if (valor == null) {
                erroValor = "Valor inválido. Exemplo: 1.234,56"
                return@launch
            }
            erroValor = null
            val conta = contaId
            if (conta == null) {
                erroGeral = "Escolha uma conta."
                return@launch
            }
            val m = Movimentacao(
                id = id ?: "",
                tipo = tipo,
                data = data,
                valor = valor,
                contaId = conta,
                contaDestinoId = contaDestinoId.takeIf { tipo == TipoMovimentacao.TRANSFERENCIA },
                categoriaId = categoriaId.takeIf { tipo.temCategoria },
                descricao = descricao,
                hora = hora,
            )
            salvando = true
            val antes = id?.let { container.movimentacoes.buscar(it) }
            val r = if (id == null) container.movimentacoes.criar(m) else container.movimentacoes.editar(m)
            // v0.13 (item 7): o mesmo "Desfazer" do PC.
            if (r is Resultado.Sucesso) {
                if (id == null) container.desfazer.oferecer("${tipo.rotulo} lançada") { movimentacoes.excluir(r.valor as String) }
                else if (antes != null) container.desfazer.oferecer("Alterações salvas") { movimentacoes.editar(antes) }
            }
            salvando = false
            when (r) {
                is Resultado.Sucesso -> aoTerminar()
                is Resultado.Falha -> erroGeral = r.mensagem
            }
        }
    }

    fun excluir(aoTerminar: () -> Unit) {
        val alvo = id ?: return
        viewModelScope.launch {
            // v0.8 (D1): uma recusa nunca fica sem resposta.
            when (val r = container.movimentacoes.excluir(alvo)) {
                is Resultado.Sucesso -> {
                    container.desfazer.oferecer("Movimentação excluída") { movimentacoes.desfazerExclusao(alvo) }
                    aoTerminar()
                }
                is Resultado.Falha -> erroGeral = r.mensagem
            }
        }
    }
}
