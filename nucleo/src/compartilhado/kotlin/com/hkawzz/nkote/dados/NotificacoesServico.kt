package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.BancoNotificacao
import com.hkawzz.nkote.dominio.ClassificacaoDiferenca
import com.hkawzz.nkote.dominio.Horas
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.StatusObrigacao
import com.hkawzz.nkote.dominio.TipoEmprestimo
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.dominio.LeituraNotificacao
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.NotificacoesBancos
import com.hkawzz.nkote.dominio.SentidoNotificacao
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Situação de um pré-registro. */
enum class StatusPreRegistro { PENDENTE, APROVADO, IGNORADO, CONCILIADO }

/** O que dá para mudar num pré-registro antes de aprovar. */
data class EdicaoPreRegistro(
    val tipo: TipoMovimentacao,
    val contaOrigemId: String?,
    val contaDestinoId: String?,
    val categoriaId: String?,
    val descricao: String,
    val valor: Long,
    val data: LocalDate,
)


/** v0.12 (item 4.1): o que uma saída pode ter pago. */
enum class TipoContaEmAberto(val rotulo: String) { CONTA("Conta"), FATURA("Fatura"), PARCELA_CREDIARIO("Parcela"), PARCELA_EMPRESTIMO("Empréstimo") }

/** Uma conta, fatura ou parcela em aberto. Conta e parcela têm [obrigacaoId]; fatura, [contaCreditoId] e [mes]. */
data class ContaEmAberto(
    val tipo: TipoContaEmAberto,
    val descricao: String,
    val restante: Long,
    val vencimento: LocalDate?,
    val obrigacaoId: String? = null,
    val contaCreditoId: String? = null,
    val mes: YearMonth? = null,
) {
    val chave: String get() = obrigacaoId ?: "$contaCreditoId|$mes"

    companion object {
        /** Valor igual primeiro; depois as vencidas ou que vencem em até 7 dias; o resto no fim. */
        fun ordenar(lista: List<ContaEmAberto>, valor: Long, dia: LocalDate): List<ContaEmAberto> = lista.sortedWith(
            compareBy<ContaEmAberto> { if (it.restante == valor) 0 else if (it.vencimento == null || it.vencimento <= dia.plusDays(7)) 1 else 2 }
                .thenBy { kotlin.math.abs(it.restante - valor) }
                .thenBy { it.vencimento ?: LocalDate.MAX },
        )
    }
}
/** O que aconteceu com uma notificação recebida (para os testes e o registro do serviço). */
enum class Recebimento { DESCARTADA, REPETIDA, NAO_RECONHECIDA, PRE_REGISTRO, PAREADA }

/**
 * v0.9 (item 10, ADR 0037): pré-registros a partir das notificações do Mercado Pago e do
 * Bradesco. Nada altera saldo antes da aprovação: aprovar cria a movimentação pelo
 * MovimentacaoRepositorio (a regra "sem saldo negativo" vale). Aprovar, editar, ignorar e
 * conciliar são auditados.
 */
class NotificacoesServico(
    private val banco: NkPayBanco,
    private val auditor: Auditor,
    private val relogio: Relogio,
    private val movimentacoes: MovimentacaoRepositorio,
) {
    private val dao = banco.preRegistroDao()
    private val config = banco.configuracaoNotificacoesDao()
    private val naoReconhecidas = banco.naoReconhecidaDao()

    companion object {
        const val MAX_NAO_RECONHECIDAS = 200
        const val DIAS_NAO_RECONHECIDAS = 30L
        /** v0.12: até quantos dias à frente uma conta aparece em "Foi para pagar uma conta". */
        const val DIAS_A_FRENTE = 40L
        /** v0.12: o histórico do sino mostra as tratadas dos últimos 30 dias. */
        const val DIAS_HISTORICO = 30L
    }

    // ---------------------------------------------------------------- configuração

    fun observarPendentes(): Flow<List<PreRegistroEntidade>> = dao.observarPendentes()
    fun observarConfiguracao(): Flow<ConfiguracaoNotificacoesEntidade?> = config.observar()
    fun observarBancos(): Flow<List<BancoNotificacoesEntidade>> = config.observarBancos()
    fun observarNaoReconhecidas(): Flow<List<NotificacaoNaoReconhecidaEntidade>> = naoReconhecidas.observar()

    suspend fun salvarTitular(nome: String?) =
        config.salvar(ConfiguracaoNotificacoesEntidade(ConfiguracaoNotificacoesEntidade.UNICA, nome?.trim()?.ifBlank { null }, relogio.agora()))

    suspend fun salvarBanco(b: BancoNotificacao, ativo: Boolean, contaId: String?, cartaoId: String?, pacotes: String?) =
        config.salvarBanco(BancoNotificacoesEntidade(b.name, ativo, contaId, cartaoId, pacotes?.trim()?.ifBlank { null }, relogio.agora()))

    /** Pacotes aceitos dos bancos LIGADOS (os oficiais, ou os informados no campo avançado). */
    suspend fun pacotesPermitidos(): Map<String, BancoNotificacao> = config.bancos().filter { it.ativo }.flatMap { b ->
        val banco = runCatching { BancoNotificacao.valueOf(b.banco) }.getOrNull() ?: return@flatMap emptyList()
        val pacotes = b.pacotes?.split(",", ";", " ")?.map { it.trim() }?.filter { it.isNotEmpty() }?.ifEmpty { null } ?: banco.pacotesPadrao
        pacotes.map { it to banco }
    }.toMap()

    // ---------------------------------------------------------------- receber

    /**
     * Uma notificação chegou. Pacote fora da lista: descartada sem ler nem gravar nada.
     * Reconhecida: vira pré-registro (ou forma uma transferência com a do outro banco).
     * Não reconhecida: guardada só localmente em "Não reconhecidas".
     */
    suspend fun receber(pacote: String, idOuTag: String, titulo: String, texto: String, quando: Long): Recebimento {
        val bancoDaNotificacao = pacotesPermitidos()[pacote] ?: return Recebimento.DESCARTADA
        val chave = "$pacote|$idOuTag|$titulo|$texto"
        return banco.withTransaction {
            if (dao.contarChave(chave) > 0 || naoReconhecidas.contarChave(chave) > 0) return@withTransaction Recebimento.REPETIDA
            val titular = config.buscar()?.titular
            val leitura = NotificacoesBancos.ler(bancoDaNotificacao, titulo, texto, titular)
            if (leitura == null) {
                naoReconhecidas.inserir(NotificacaoNaoReconhecidaEntidade(relogio.novoId(), pacote, titulo, texto, quando, chave))
                naoReconhecidas.limpar(relogio.agora() - DIAS_NAO_RECONHECIDAS * 24 * 3600 * 1000, MAX_NAO_RECONHECIDAS)
                return@withTransaction Recebimento.NAO_RECONHECIDA
            }
            val contaDoBanco = config.bancos().firstOrNull { it.banco == bancoDaNotificacao.name }?.contaId
            parear(leitura, quando, chave, contaDoBanco)?.let { return@withTransaction Recebimento.PAREADA }
            dao.inserir(novo(leitura, quando, chave, contaDoBanco))
            Recebimento.PRE_REGISTRO
        }
    }

    private suspend fun novo(l: LeituraNotificacao, quando: Long, chave: String, conta: String?): PreRegistroEntidade {
        val (tipo, origem, destino, descricao) = when (l.sentido) {
            SentidoNotificacao.SAIDA -> Quatro(TipoMovimentacao.DESPESA, conta, null, l.contraparte ?: "Pix enviado")
            SentidoNotificacao.ENTRADA -> Quatro(TipoMovimentacao.ENTRADA, conta, null, l.contraparte ?: "Pix recebido")
            SentidoNotificacao.SAIDA_PROPRIA -> Quatro(TipoMovimentacao.TRANSFERENCIA, conta, null, "Transferência entre contas")
            SentidoNotificacao.ENTRADA_PROPRIA -> Quatro(TipoMovimentacao.TRANSFERENCIA, null, conta, "Transferência entre contas")
        }
        val agora = relogio.agora()
        return PreRegistroEntidade(
            relogio.novoId(), l.banco.name, l.modelo, l.sentido.name, tipo.name, l.valor, l.contraparte, quando,
            origem, destino, categoriaSugerida(tipo, descricao), descricao, StatusPreRegistro.PENDENTE.name, chave, null, null, null,
            agora, agora, null,
        )
    }

    private data class Quatro(val tipo: TipoMovimentacao, val origem: String?, val destino: String?, val descricao: String)

    /**
     * Pareamento (ADR 0037): uma SAÍDA e uma ENTRADA de mesmo valor, em bancos diferentes, com
     * até 10 minutos de diferença (em qualquer ordem), viram UM pré-registro de transferência.
     */
    private suspend fun parear(l: LeituraNotificacao, quando: Long, chave: String, conta: String?): PreRegistroEntidade? {
        val par = dao.pendentes().filter { p ->
            p.bancoPar == null && p.banco != l.banco.name && p.valorCentavos == l.valor &&
                kotlin.math.abs(p.quando - quando) <= NotificacoesBancos.JANELA_PAREAMENTO_MS &&
                runCatching { SentidoNotificacao.valueOf(p.sentido).ehSaida }.getOrNull() == !l.sentido.ehSaida
        }.minByOrNull { kotlin.math.abs(it.quando - quando) } ?: return null
        val origem = if (l.sentido.ehSaida) conta else par.contaOrigemId
        val destino = if (l.sentido.ehSaida) (par.contaDestinoId ?: par.contaOrigemId.takeIf { par.tipoSugerido == TipoMovimentacao.ENTRADA.name }) else conta
        val depois = par.copy(
            tipoSugerido = TipoMovimentacao.TRANSFERENCIA.name,
            contaOrigemId = origem,
            contaDestinoId = destino,
            categoriaId = null,
            descricao = "Transferência entre contas",
            chavePar = chave,
            bancoPar = l.banco.name,
            quando = minOf(par.quando, quando),
            atualizadoEm = relogio.agora(),
        )
        dao.atualizar(depois)
        return depois
    }

    /** Categoria pelo histórico: a da última movimentação do mesmo tipo com a mesma descrição. */
    private suspend fun categoriaSugerida(tipo: TipoMovimentacao, descricao: String): String? {
        if (!tipo.temCategoria) return null
        val alvo = NotificacoesBancos.normalizarNome(descricao)
        return banco.backupDao().movimentacoes().filter { it.excluidoEm == null && it.tipo == tipo.name && it.categoriaId != null }
            .sortedWith(compareByDescending<MovimentacaoEntidade> { it.data }.thenByDescending { it.criadoEm })
            .firstOrNull { NotificacoesBancos.normalizarNome(it.descricao) == alvo }?.categoriaId
    }

    // ---------------------------------------------------------------- aprovar, conciliar, ignorar

    fun dataDe(p: PreRegistroEntidade): LocalDate = Instant.ofEpochMilli(p.quando).atZone(ZoneId.systemDefault()).toLocalDate()

    /** v0.12 (ADR 0045): a hora da notificação (vai para a movimentação ou o pagamento aprovado). */
    fun horaDe(p: PreRegistroEntidade): java.time.LocalTime = Instant.ofEpochMilli(p.quando).atZone(ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0)

    /** A edição padrão de um pré-registro (o que ele sugere). */
    fun sugestao(p: PreRegistroEntidade) = EdicaoPreRegistro(
        TipoMovimentacao.valueOf(p.tipoSugerido), p.contaOrigemId, p.contaDestinoId, p.categoriaId, p.descricao, p.valorCentavos, dataDe(p),
    )

    /**
     * "Já lançado?": movimentações lançadas à mão com o mesmo valor, na mesma conta e com
     * data próxima (±1 dia), que ainda não estão ligadas a nenhum pré-registro.
     */
    suspend fun possiveisLancados(id: String, edicao: EdicaoPreRegistro? = null): List<Movimentacao> {
        val p = dao.buscar(id) ?: return emptyList()
        val e = edicao ?: sugestao(p)
        val ligadas = dao.movimentacoesLigadas().toSet()
        val contas = setOfNotNull(e.contaOrigemId, e.contaDestinoId)
        return banco.backupDao().movimentacoes().filter { it.excluidoEm == null && it.id !in ligadas }.map { it.paraDominio() }.filter { m ->
            m.valor == e.valor && kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(m.data, e.data)) <= 1 &&
                (m.contaId in contas || m.contaDestinoId in contas)
        }
    }

    private suspend fun pendente(id: String): PreRegistroEntidade? = dao.buscar(id)?.takeIf { it.excluidoEm == null && it.status == StatusPreRegistro.PENDENTE.name }

    private suspend fun mudar(antes: PreRegistroEntidade, depois: PreRegistroEntidade, resumo: String) {
        dao.atualizar(depois)
        auditor.registrar(relogio.novoId(), Operacao.EDICAO, Auditor.PRE_REGISTRO, antes.id, resumo, PreRegistroEntidade.serializer(), antes, depois)
    }

    /** Aprovar: cria a movimentação (entrada, despesa ou transferência). @return o id dela. */
    suspend fun aprovar(id: String, edicao: EdicaoPreRegistro? = null): Resultado<String> {
        val p = pendente(id) ?: return Resultado.Falha("Pré-registro não encontrado.")
        val e = edicao ?: sugestao(p)
        val conta = e.contaOrigemId ?: return Resultado.Falha(if (e.tipo == TipoMovimentacao.TRANSFERENCIA) "Escolha a conta de origem." else "Escolha a conta.")
        if (e.tipo == TipoMovimentacao.TRANSFERENCIA && e.contaDestinoId == null) return Resultado.Falha("Escolha a conta de destino.")
        val m = Movimentacao(
            "", e.tipo, e.data, e.valor, conta, if (e.tipo == TipoMovimentacao.TRANSFERENCIA) e.contaDestinoId else null,
            if (e.tipo.temCategoria) e.categoriaId else null, e.descricao,
            // v0.12 (ADR 0045): a hora da notificação.
            hora = horaDe(p),
        )
        val movId = when (val r = movimentacoes.criar(m)) {
            is Resultado.Falha -> return r
            is Resultado.Sucesso -> r.valor
        }
        banco.withTransaction {
            val antes = dao.buscar(id)!!
            mudar(antes, antes.copy(status = StatusPreRegistro.APROVADO.name, movimentacaoId = movId, atualizadoEm = relogio.agora()),
                "Pré-registro de ${Dinheiro.formatar(e.valor)} aprovado (${e.tipo.rotulo.lowercase()} “${e.descricao}”)")
        }
        return Resultado.Sucesso(movId)
    }

    /** Editar antes de aprovar (fica pendente). */
    suspend fun editar(id: String, e: EdicaoPreRegistro): Resultado<Unit> = banco.withTransaction {
        val antes = pendente(id) ?: return@withTransaction Resultado.Falha("Pré-registro não encontrado.")
        if (e.valor <= 0) return@withTransaction Resultado.Falha("O valor precisa ser maior que zero.")
        val quando = e.data.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli().let { if (dataDe(antes) == e.data) antes.quando else it }
        mudar(antes, antes.copy(
            tipoSugerido = e.tipo.name, contaOrigemId = e.contaOrigemId, contaDestinoId = e.contaDestinoId, categoriaId = e.categoriaId,
            descricao = e.descricao.trim().ifBlank { antes.descricao }, valorCentavos = e.valor, quando = quando, atualizadoEm = relogio.agora(),
        ), "Pré-registro de ${Dinheiro.formatar(e.valor)} editado")
        Resultado.Sucesso(Unit)
    }

    /** Já lançado à mão: marca o pré-registro sem criar nada (nada é contado duas vezes). */
    suspend fun conciliar(id: String, movimentacaoId: String): Resultado<Unit> = banco.withTransaction {
        val antes = pendente(id) ?: return@withTransaction Resultado.Falha("Pré-registro não encontrado.")
        if (banco.movimentacaoDao().buscar(movimentacaoId)?.takeIf { it.excluidoEm == null } == null) return@withTransaction Resultado.Falha("Movimentação não encontrada.")
        mudar(antes, antes.copy(status = StatusPreRegistro.CONCILIADO.name, movimentacaoId = movimentacaoId, atualizadoEm = relogio.agora()),
            "Pré-registro de ${Dinheiro.formatar(antes.valorCentavos)} conciliado com um lançamento já feito")
        Resultado.Sucesso(Unit)
    }

    suspend fun ignorar(id: String): Resultado<Unit> = banco.withTransaction {
        val antes = pendente(id) ?: return@withTransaction Resultado.Falha("Pré-registro não encontrado.")
        mudar(antes, antes.copy(status = StatusPreRegistro.IGNORADO.name, atualizadoEm = relogio.agora()),
            "Pré-registro de ${Dinheiro.formatar(antes.valorCentavos)} ignorado")
        Resultado.Sucesso(Unit)
    }

    suspend fun apagarNaoReconhecida(id: String) = naoReconhecidas.apagar(id)

    // ---------------------------------------------------------------- v0.12: pagar uma conta (item 4.1)

    private val pagamentos = PagamentoServico(banco, auditor, relogio)
    private val pagamentosCredito = PagamentoCreditoServico(banco, auditor, relogio)

    /**
     * v0.12 (item 4.1, ADR 0046): o que está em aberto e pode ter sido pago por esta saída. Entram
     * as contas do mês e as atrasadas (A pagar), as faturas de cartão, as parcelas de crediário e as
     * de empréstimo recebido, até [DIAS_A_FRENTE] dias à frente. Primeiro as de valor igual; depois as
     * vencidas ou que vencem em até 7 dias; em cada grupo, o valor mais próximo e o vencimento mais cedo.
     */
    suspend fun contasEmAberto(id: String): List<ContaEmAberto> {
        val p = dao.buscar(id) ?: return emptyList()
        val hoje = relogio.hoje()
        val v = banco.carregarVisoes(relogio)
        val limite = hoje.plusDays(DIAS_A_FRENTE)
        fun perto(d: LocalDate?) = d == null || d <= limite
        val mes = YearMonth.from(hoje)
        val l = mutableListOf<ContaEmAberto>()
        (v.aPagar.pendentesAnteriores(mes, hoje) + v.aPagar.doMes(mes, hoje)).distinctBy { it.obrigacao.id }
            .filter { it.restante > 0 && it.status != StatusObrigacao.QUITADA }
            .forEach { l += ContaEmAberto(TipoContaEmAberto.CONTA, it.obrigacao.descricao, it.restante, it.obrigacao.vencimento, obrigacaoId = it.obrigacao.id) }
        for (c in v.credito.contasDeCredito.filter { !it.arquivada }) when (c.natureza) {
            Natureza.CARTAO -> v.credito.faturas(c.id, hoje).filter { it.restante > 0 && perto(it.vencimento) }.forEach { f ->
                l += ContaEmAberto(TipoContaEmAberto.FATURA, "Fatura ${c.nome} (${"%02d/%d".format(f.mes.monthValue, f.mes.year)})", f.restante, f.vencimento, contaCreditoId = c.id, mes = f.mes)
            }
            Natureza.CREDIARIO -> v.credito.faturas(c.id, hoje).flatMap { it.parcelas }.filter { it.restante > 0 && perto(it.obrigacao.vencimento) }.forEach { s ->
                l += ContaEmAberto(TipoContaEmAberto.PARCELA_CREDIARIO, "${c.nome}: ${s.obrigacao.descricao}", s.restante, s.obrigacao.vencimento, obrigacaoId = s.obrigacao.id)
            }
            else -> Unit
        }
        for (e in v.emprestimos.situacoes(TipoEmprestimo.RECEBIDO, hoje)) for (pa in e.parcelas.filter { it.restante > 0 && perto(it.obrigacao.vencimento) }) {
            val n = pa.obrigacao.numeroParcela?.let { " (parcela $it/${pa.obrigacao.totalParcelas ?: e.parcelas.size})" }.orEmpty()
            l += ContaEmAberto(TipoContaEmAberto.PARCELA_EMPRESTIMO, "${e.emprestimo.descricao}$n", pa.restante, pa.obrigacao.vencimento, obrigacaoId = pa.obrigacao.id)
        }
        return ContaEmAberto.ordenar(l, p.valorCentavos, dataDe(p))
    }

    /**
     * Aprovar uma SAÍDA como o pagamento de [alvo], pelo fluxo de pagamento que já existe (nunca uma
     * despesa solta a mais): conta = a do banco da notificação ([contaId], se a pessoa mudou), data e
     * hora da notificação, valor da notificação. Valor diferente do restante segue as regras do
     * pagamento: sem [classificacao], a falha pede a natureza da diferença.
     * @return o id da movimentação que saiu da conta (a despesa ou a transferência).
     */
    suspend fun aprovarComoPagamento(id: String, alvo: ContaEmAberto, classificacao: ClassificacaoDiferenca?, contaId: String? = null): Resultado<String> {
        val p = pendente(id) ?: return Resultado.Falha("Pré-registro não encontrado.")
        if (p.tipoSugerido != TipoMovimentacao.DESPESA.name) return Resultado.Falha("Só uma saída de dinheiro pode ser o pagamento de uma conta.")
        val conta = contaId ?: p.contaOrigemId ?: return Resultado.Falha("Escolha a conta de onde saiu o dinheiro.")
        val data = dataDe(p)
        val hora = Horas.paraMinutos(horaDe(p))
        val r: Resultado<String> = when (alvo.tipo) {
            TipoContaEmAberto.CONTA -> when (val x = pagamentos.pagar(alvo.obrigacaoId!!, conta, data, p.valorCentavos, classificacao, hora)) {
                is Resultado.Falha -> x
                is Resultado.Sucesso -> Resultado.Sucesso(banco.pagamentoDao().buscar(x.valor)!!.movimentacaoId)
            }
            TipoContaEmAberto.FATURA -> pagamentosCredito.pagarFatura(alvo.contaCreditoId!!, alvo.mes!!, conta, data, p.valorCentavos, classificacao, hora)
            TipoContaEmAberto.PARCELA_CREDIARIO, TipoContaEmAberto.PARCELA_EMPRESTIMO ->
                pagamentosCredito.pagarParcela(alvo.obrigacaoId!!, conta, data, p.valorCentavos, classificacao, hora)
        }
        val movId = when (r) {
            is Resultado.Falha -> return r
            is Resultado.Sucesso -> r.valor
        }
        banco.withTransaction {
            val antes = dao.buscar(id)!!
            mudar(antes, antes.copy(status = StatusPreRegistro.APROVADO.name, movimentacaoId = movId, atualizadoEm = relogio.agora()),
                "Pré-registro de ${Dinheiro.formatar(p.valorCentavos)} aprovado como pagamento de “${alvo.descricao}”")
        }
        return Resultado.Sucesso(movId)
    }

    // ---------------------------------------------------------------- v0.12: histórico (item 4.2)

    /** As notificações já tratadas (aprovadas, ignoradas ou conciliadas) nos últimos [DIAS_HISTORICO] dias. */
    fun observarHistorico(): Flow<List<PreRegistroEntidade>> = dao.observarTratadas(relogio.agora() - DIAS_HISTORICO * 24 * 3600 * 1000)

    /** O texto da notificação (título e texto, guardados na chave), para o histórico. */
    fun textoDe(p: PreRegistroEntidade): String = p.chave.split("|", limit = 4).drop(2).joinToString(" — ").trim()

    /** "Trazer de volta": uma ignorada volta para as pendentes (auditado). */
    suspend fun trazerDeVolta(id: String): Resultado<Unit> = banco.withTransaction {
        val antes = dao.buscar(id)?.takeIf { it.excluidoEm == null && it.status == StatusPreRegistro.IGNORADO.name }
            ?: return@withTransaction Resultado.Falha("Só uma notificação ignorada pode voltar.")
        mudar(antes, antes.copy(status = StatusPreRegistro.PENDENTE.name, atualizadoEm = relogio.agora()),
            "Pré-registro de ${Dinheiro.formatar(antes.valorCentavos)} trazido de volta")
        Resultado.Sucesso(Unit)
    }}
