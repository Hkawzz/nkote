package com.hkawzz.nkote.dados

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.serialization.KSerializer

// v0.11 (fase 2 do PC, ADR 0042): as tabelas que vão e vêm entre o celular e o PC.
//
// Sincronizam as tabelas de DADOS do dono, todas com id (UUID), atualizadoEm e exclusão
// lógica (excluidoEm). NÃO sincronizam (são de cada aparelho): auditoria (cada aparelho grava a
// sua, com a origem), configuração do backup automático, pré-registros e notificações dos
// bancos (só existem no celular) e a própria configuração da sincronização.
// Nada calculado é gravado nessas tabelas (saldos, restantes, status): os dois aparelhos calculam.

/** Leitura e gravação genéricas das tabelas sincronizadas (usadas só pela sincronização). */
@Dao
interface SincronizacaoDao {
    @Query("SELECT * FROM conta WHERE id = :id") suspend fun conta(id: String): ContaEntidade?
    @Query("SELECT * FROM conta") suspend fun contas(): List<ContaEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirConta(e: ContaEntidade)
    @Update suspend fun atualizarConta(e: ContaEntidade)

    @Query("SELECT * FROM categoria WHERE id = :id") suspend fun categoria(id: String): CategoriaEntidade?
    @Query("SELECT * FROM categoria") suspend fun categorias(): List<CategoriaEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirCategoria(e: CategoriaEntidade)
    @Update suspend fun atualizarCategoria(e: CategoriaEntidade)

    @Query("SELECT * FROM movimentacao WHERE id = :id") suspend fun movimentacao(id: String): MovimentacaoEntidade?
    @Query("SELECT * FROM movimentacao") suspend fun movimentacoes(): List<MovimentacaoEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirMovimentacao(e: MovimentacaoEntidade)
    @Update suspend fun atualizarMovimentacao(e: MovimentacaoEntidade)

    @Query("SELECT * FROM conta_fixa WHERE id = :id") suspend fun contaFixa(id: String): ContaFixaEntidade?
    @Query("SELECT * FROM conta_fixa") suspend fun contasFixas(): List<ContaFixaEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirContaFixa(e: ContaFixaEntidade)
    @Update suspend fun atualizarContaFixa(e: ContaFixaEntidade)

    @Query("SELECT * FROM obrigacao WHERE id = :id") suspend fun obrigacao(id: String): ObrigacaoEntidade?
    @Query("SELECT * FROM obrigacao") suspend fun obrigacoes(): List<ObrigacaoEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirObrigacao(e: ObrigacaoEntidade)
    @Update suspend fun atualizarObrigacao(e: ObrigacaoEntidade)

    @Query("SELECT * FROM pagamento WHERE id = :id") suspend fun pagamento(id: String): PagamentoEntidade?
    @Query("SELECT * FROM pagamento") suspend fun pagamentos(): List<PagamentoEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirPagamento(e: PagamentoEntidade)
    @Update suspend fun atualizarPagamento(e: PagamentoEntidade)

    @Query("SELECT * FROM obrigacao_ajuste WHERE id = :id") suspend fun ajuste(id: String): ObrigacaoAjusteEntidade?
    @Query("SELECT * FROM obrigacao_ajuste") suspend fun ajustes(): List<ObrigacaoAjusteEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirAjuste(e: ObrigacaoAjusteEntidade)
    @Update suspend fun atualizarAjuste(e: ObrigacaoAjusteEntidade)

    @Query("SELECT * FROM compra WHERE id = :id") suspend fun compra(id: String): CompraEntidade?
    @Query("SELECT * FROM compra") suspend fun compras(): List<CompraEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirCompra(e: CompraEntidade)
    @Update suspend fun atualizarCompra(e: CompraEntidade)

    @Query("SELECT * FROM pagamento_fatura WHERE id = :id") suspend fun pagamentoFatura(id: String): PagamentoFaturaEntidade?
    @Query("SELECT * FROM pagamento_fatura") suspend fun pagamentosFatura(): List<PagamentoFaturaEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirPagamentoFatura(e: PagamentoFaturaEntidade)
    @Update suspend fun atualizarPagamentoFatura(e: PagamentoFaturaEntidade)

    @Query("SELECT * FROM emprestimo WHERE id = :id") suspend fun emprestimo(id: String): EmprestimoEntidade?
    @Query("SELECT * FROM emprestimo") suspend fun emprestimos(): List<EmprestimoEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirEmprestimo(e: EmprestimoEntidade)
    @Update suspend fun atualizarEmprestimo(e: EmprestimoEntidade)

    @Query("SELECT * FROM pendencia_levada WHERE id = :id") suspend fun pendencia(id: String): PendenciaLevadaEntidade?
    @Query("SELECT * FROM pendencia_levada") suspend fun pendencias(): List<PendenciaLevadaEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirPendencia(e: PendenciaLevadaEntidade)
    @Update suspend fun atualizarPendencia(e: PendenciaLevadaEntidade)

    @Query("SELECT * FROM objetivo WHERE id = :id") suspend fun objetivo(id: String): ObjetivoEntidade?
    @Query("SELECT * FROM objetivo") suspend fun objetivos(): List<ObjetivoEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirObjetivo(e: ObjetivoEntidade)
    @Update suspend fun atualizarObjetivo(e: ObjetivoEntidade)

    @Query("SELECT * FROM movimento_reserva WHERE id = :id") suspend fun movimentoReserva(id: String): MovimentoReservaEntidade?
    @Query("SELECT * FROM movimento_reserva") suspend fun movimentosReserva(): List<MovimentoReservaEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirMovimentoReserva(e: MovimentoReservaEntidade)
    @Update suspend fun atualizarMovimentoReserva(e: MovimentoReservaEntidade)

    @Query("SELECT * FROM parte_caixinha WHERE id = :id") suspend fun parte(id: String): ParteCaixinhaEntidade?
    @Query("SELECT * FROM parte_caixinha") suspend fun partes(): List<ParteCaixinhaEntidade>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserirParte(e: ParteCaixinhaEntidade)
    @Update suspend fun atualizarParte(e: ParteCaixinhaEntidade)

    /** Linhas da auditoria na ordem em que foram gravadas (rowid), a partir de [depoisDe]. */
    @Query("SELECT rowid AS posicao, * FROM auditoria WHERE rowid > :depoisDe ORDER BY rowid LIMIT :limite")
    suspend fun auditoriaDesde(depoisDe: Long, limite: Int): List<AuditoriaNaOrdem>

    @Query("SELECT COALESCE(MAX(rowid), 0) FROM auditoria") suspend fun ultimaPosicaoDaAuditoria(): Long

    /** v0.11.2: muda a cada alteração gravada (o celular sincroniza logo depois de cada lançamento). */
    @Query("SELECT COALESCE(MAX(rowid), 0) FROM auditoria") fun observarUltimaPosicaoDaAuditoria(): kotlinx.coroutines.flow.Flow<Long>

    /** O maior atualizadoEm de todas as tabelas sincronizadas (o relógio da sincronização parte dele). */
    @Query(
        """SELECT MAX(m) FROM (
            SELECT MAX(atualizadoEm) AS m FROM conta UNION ALL SELECT MAX(atualizadoEm) FROM categoria
            UNION ALL SELECT MAX(atualizadoEm) FROM movimentacao UNION ALL SELECT MAX(atualizadoEm) FROM conta_fixa
            UNION ALL SELECT MAX(atualizadoEm) FROM obrigacao UNION ALL SELECT MAX(atualizadoEm) FROM pagamento
            UNION ALL SELECT MAX(atualizadoEm) FROM obrigacao_ajuste UNION ALL SELECT MAX(atualizadoEm) FROM compra
            UNION ALL SELECT MAX(atualizadoEm) FROM pagamento_fatura UNION ALL SELECT MAX(atualizadoEm) FROM emprestimo
            UNION ALL SELECT MAX(atualizadoEm) FROM pendencia_levada UNION ALL SELECT MAX(atualizadoEm) FROM objetivo
            UNION ALL SELECT MAX(atualizadoEm) FROM movimento_reserva UNION ALL SELECT MAX(atualizadoEm) FROM parte_caixinha
        )""",
    )
    suspend fun maiorAtualizadoEm(): Long?
}

/** Uma linha da auditoria com a sua posição de gravação (rowid do SQLite, sempre crescente). */
data class AuditoriaNaOrdem(val posicao: Long, @androidx.room.Embedded val registro: AuditoriaEntidade)

/** Como ler, gravar e comparar uma tabela sincronizada. [entidade] é o nome usado pelo [Auditor]. */
class TabelaSincronizada<T : Any>(
    val entidade: String,
    val serializador: KSerializer<T>,
    val id: (T) -> String,
    val atualizadoEm: (T) -> Long,
    val buscar: suspend SincronizacaoDao.(String) -> T?,
    val listar: suspend SincronizacaoDao.() -> List<T>,
    val inserir: suspend SincronizacaoDao.(T) -> Unit,
    val atualizar: suspend SincronizacaoDao.(T) -> Unit,
) {
    /** Grava o registro como está (insere se não existe, senão atualiza). Não confere quem vence. */
    suspend fun gravar(dao: SincronizacaoDao, r: T) {
        if (dao.buscar(id(r)) == null) dao.inserir(r) else dao.atualizar(r)
    }
}

object TabelasSincronizadas {
    // Em ordem de dependência (pais antes dos filhos), para importar uma tabela inteira.
    val todas: List<TabelaSincronizada<*>> = listOf(
        TabelaSincronizada(Auditor.CONTA, ContaEntidade.serializer(), { it.id }, { it.atualizadoEm }, { conta(it) }, { contas() }, { inserirConta(it) }, { atualizarConta(it) }),
        TabelaSincronizada(Auditor.CATEGORIA, CategoriaEntidade.serializer(), { it.id }, { it.atualizadoEm }, { categoria(it) }, { categorias() }, { inserirCategoria(it) }, { atualizarCategoria(it) }),
        TabelaSincronizada(Auditor.MOVIMENTACAO, MovimentacaoEntidade.serializer(), { it.id }, { it.atualizadoEm }, { movimentacao(it) }, { movimentacoes() }, { inserirMovimentacao(it) }, { atualizarMovimentacao(it) }),
        TabelaSincronizada(Auditor.CONTA_FIXA, ContaFixaEntidade.serializer(), { it.id }, { it.atualizadoEm }, { contaFixa(it) }, { contasFixas() }, { inserirContaFixa(it) }, { atualizarContaFixa(it) }),
        TabelaSincronizada(Auditor.COMPRA, CompraEntidade.serializer(), { it.id }, { it.atualizadoEm }, { compra(it) }, { compras() }, { inserirCompra(it) }, { atualizarCompra(it) }),
        TabelaSincronizada(Auditor.EMPRESTIMO, EmprestimoEntidade.serializer(), { it.id }, { it.atualizadoEm }, { emprestimo(it) }, { emprestimos() }, { inserirEmprestimo(it) }, { atualizarEmprestimo(it) }),
        TabelaSincronizada(Auditor.OBRIGACAO, ObrigacaoEntidade.serializer(), { it.id }, { it.atualizadoEm }, { obrigacao(it) }, { obrigacoes() }, { inserirObrigacao(it) }, { atualizarObrigacao(it) }),
        TabelaSincronizada(Auditor.PAGAMENTO, PagamentoEntidade.serializer(), { it.id }, { it.atualizadoEm }, { pagamento(it) }, { pagamentos() }, { inserirPagamento(it) }, { atualizarPagamento(it) }),
        TabelaSincronizada(Auditor.AJUSTE_OBRIGACAO, ObrigacaoAjusteEntidade.serializer(), { it.id }, { it.atualizadoEm }, { ajuste(it) }, { ajustes() }, { inserirAjuste(it) }, { atualizarAjuste(it) }),
        TabelaSincronizada(Auditor.PAGAMENTO_FATURA, PagamentoFaturaEntidade.serializer(), { it.id }, { it.atualizadoEm }, { pagamentoFatura(it) }, { pagamentosFatura() }, { inserirPagamentoFatura(it) }, { atualizarPagamentoFatura(it) }),
        TabelaSincronizada(Auditor.PENDENCIA_LEVADA, PendenciaLevadaEntidade.serializer(), { it.id }, { it.atualizadoEm }, { pendencia(it) }, { pendencias() }, { inserirPendencia(it) }, { atualizarPendencia(it) }),
        TabelaSincronizada(Auditor.OBJETIVO, ObjetivoEntidade.serializer(), { it.id }, { it.atualizadoEm }, { objetivo(it) }, { objetivos() }, { inserirObjetivo(it) }, { atualizarObjetivo(it) }),
        TabelaSincronizada(Auditor.MOVIMENTO_RESERVA, MovimentoReservaEntidade.serializer(), { it.id }, { it.atualizadoEm }, { movimentoReserva(it) }, { movimentosReserva() }, { inserirMovimentoReserva(it) }, { atualizarMovimentoReserva(it) }),
        TabelaSincronizada(Auditor.PARTE_CAIXINHA, ParteCaixinhaEntidade.serializer(), { it.id }, { it.atualizadoEm }, { parte(it) }, { partes() }, { inserirParte(it) }, { atualizarParte(it) }),
    )

    private val porEntidade = todas.associateBy { it.entidade }

    /** A tabela de uma linha da auditoria, ou null se ela não sincroniza (ex.: pré-registro, backup). */
    fun da(entidade: String): TabelaSincronizada<*>? = porEntidade[entidade]
}
