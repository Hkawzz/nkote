package com.hkawzz.nkote.dados

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

// DAOs: as consultas SQL. Só os repositórios chamam os DAOs, nunca as telas,
// para que toda alteração passe pela auditoria.

@Dao
interface ContaDao {
    @Query("SELECT * FROM conta WHERE excluidoEm IS NULL ORDER BY arquivadaEm IS NOT NULL, ordem, nome COLLATE NOCASE")
    fun observarTodas(): Flow<List<ContaEntidade>>

    /** v0.9 (item 5): a maior posição usada (-1 sem contas). Conta nova vai para o fim. */
    @Query("SELECT COALESCE(MAX(ordem), -1) FROM conta")
    suspend fun maiorOrdem(): Long

    @Query("SELECT * FROM conta WHERE id = :id")
    suspend fun buscar(id: String): ContaEntidade?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun inserir(conta: ContaEntidade)

    @Update
    suspend fun atualizar(conta: ContaEntidade)

    @Query(
        """SELECT COUNT(*) FROM movimentacao
           WHERE excluidoEm IS NULL AND (contaId = :contaId OR contaDestinoId = :contaId)""",
    )
    suspend fun contarMovimentacoes(contaId: String): Int
}

@Dao
interface CategoriaDao {
    @Query("SELECT * FROM categoria WHERE excluidoEm IS NULL ORDER BY arquivadaEm IS NOT NULL, nome COLLATE NOCASE")
    fun observarTodas(): Flow<List<CategoriaEntidade>>

    @Query("SELECT * FROM categoria WHERE id = :id")
    suspend fun buscar(id: String): CategoriaEntidade?

    @Query("SELECT COUNT(*) FROM categoria")
    suspend fun contarTodas(): Int

    /** Categorias (inclusive arquivadas, sem as excluídas) ainda sem aparência (v0.4). */
    @Query("SELECT * FROM categoria WHERE excluidoEm IS NULL AND (icone IS NULL OR icone = '') ORDER BY criadoEm, id")
    suspend fun semAparencia(): List<CategoriaEntidade>

    @Query("SELECT * FROM categoria WHERE codigoSistema = :codigo LIMIT 1")
    suspend fun buscarPorCodigo(codigo: String): CategoriaEntidade?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun inserir(categoria: CategoriaEntidade)

    @Update
    suspend fun atualizar(categoria: CategoriaEntidade)
}

@Dao
interface MovimentacaoDao {
    // v0.12 (ADR 0045): no mesmo dia, da hora mais recente para a mais antiga; as sem hora no fim do dia.
    @Query("SELECT * FROM movimentacao WHERE excluidoEm IS NULL ORDER BY data DESC, hora IS NULL, hora DESC, criadoEm DESC")
    fun observarTodas(): Flow<List<MovimentacaoEntidade>>

    @Query("SELECT * FROM movimentacao WHERE id = :id")
    suspend fun buscar(id: String): MovimentacaoEntidade?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun inserir(movimentacao: MovimentacaoEntidade)

    @Update
    suspend fun atualizar(movimentacao: MovimentacaoEntidade)
}

@Dao
interface AuditoriaDao {
    @Query("SELECT * FROM auditoria ORDER BY quando DESC, id DESC")
    fun observarTodas(): Flow<List<AuditoriaEntidade>>

    @Query("SELECT * FROM auditoria WHERE id = :id")
    suspend fun buscar(id: String): AuditoriaEntidade?

    @Query("SELECT * FROM auditoria ORDER BY quando DESC, id DESC")
    suspend fun listarTodas(): List<AuditoriaEntidade>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun inserir(registro: AuditoriaEntidade)
}

/**
 * Usado só pelo backup: lê TUDO (inclusive o que foi excluído logicamente, para o
 * backup ser completo) e substitui tudo de uma vez na restauração.
 */
@Dao
interface BackupDao {
    @Query("SELECT * FROM conta ORDER BY criadoEm, id") suspend fun contas(): List<ContaEntidade>
    @Query("SELECT * FROM categoria ORDER BY criadoEm, id") suspend fun categorias(): List<CategoriaEntidade>
    @Query("SELECT * FROM movimentacao ORDER BY criadoEm, id") suspend fun movimentacoes(): List<MovimentacaoEntidade>
    @Query("SELECT * FROM auditoria ORDER BY quando, id") suspend fun auditoria(): List<AuditoriaEntidade>
    @Query("SELECT * FROM conta_fixa ORDER BY criadoEm, id") suspend fun contasFixas(): List<ContaFixaEntidade>
    @Query("SELECT * FROM obrigacao ORDER BY criadoEm, id") suspend fun obrigacoes(): List<ObrigacaoEntidade>
    @Query("SELECT * FROM pagamento ORDER BY criadoEm, id") suspend fun pagamentos(): List<PagamentoEntidade>
    @Query("SELECT * FROM obrigacao_ajuste ORDER BY criadoEm, id") suspend fun ajustesDeObrigacao(): List<ObrigacaoAjusteEntidade>
    @Query("SELECT * FROM compra ORDER BY criadoEm, id") suspend fun compras(): List<CompraEntidade>
    @Query("SELECT * FROM pagamento_fatura ORDER BY criadoEm, id") suspend fun pagamentosDeFatura(): List<PagamentoFaturaEntidade>
    @Query("SELECT * FROM emprestimo ORDER BY criadoEm, id") suspend fun emprestimos(): List<EmprestimoEntidade>
    @Query("SELECT * FROM pendencia_levada ORDER BY criadoEm, id") suspend fun pendenciasLevadas(): List<PendenciaLevadaEntidade>
    @Query("SELECT * FROM objetivo ORDER BY criadoEm, id") suspend fun objetivos(): List<ObjetivoEntidade>
    @Query("SELECT * FROM movimento_reserva ORDER BY criadoEm, id") suspend fun movimentosReserva(): List<MovimentoReservaEntidade>
    @Query("SELECT * FROM parte_caixinha ORDER BY criadoEm, id") suspend fun partesCaixinha(): List<ParteCaixinhaEntidade>
    @Query("SELECT * FROM pre_registro ORDER BY criadoEm, id") suspend fun preRegistros(): List<PreRegistroEntidade>
    @Query("SELECT * FROM configuracao_notificacoes") suspend fun configuracoesNotificacoes(): List<ConfiguracaoNotificacoesEntidade>
    @Query("SELECT * FROM banco_notificacoes") suspend fun bancosNotificacoes(): List<BancoNotificacoesEntidade>

    // A ordem importa por causa das chaves estrangeiras: primeiro quem aponta, depois quem é apontado.
    @Query("DELETE FROM pendencia_levada") suspend fun apagarPendenciasLevadas()
    @Query("DELETE FROM parte_caixinha") suspend fun apagarPartesCaixinha()
    @Query("DELETE FROM pre_registro") suspend fun apagarPreRegistros()
    @Query("DELETE FROM configuracao_notificacoes") suspend fun apagarConfiguracoesNotificacoes()
    @Query("DELETE FROM banco_notificacoes") suspend fun apagarBancosNotificacoes()
    @Query("DELETE FROM movimento_reserva") suspend fun apagarMovimentosReserva()
    @Query("DELETE FROM objetivo") suspend fun apagarObjetivos()
    @Query("DELETE FROM emprestimo") suspend fun apagarEmprestimos()
    @Query("DELETE FROM pagamento_fatura") suspend fun apagarPagamentosDeFatura()
    @Query("DELETE FROM compra") suspend fun apagarCompras()
    @Query("DELETE FROM obrigacao_ajuste") suspend fun apagarAjustesDeObrigacao()
    @Query("DELETE FROM pagamento") suspend fun apagarPagamentos()
    @Query("DELETE FROM obrigacao") suspend fun apagarObrigacoes()
    @Query("DELETE FROM conta_fixa") suspend fun apagarContasFixas()
    @Query("DELETE FROM movimentacao") suspend fun apagarMovimentacoes()
    @Query("DELETE FROM conta") suspend fun apagarContas()
    @Query("DELETE FROM categoria") suspend fun apagarCategorias()
    @Query("DELETE FROM auditoria") suspend fun apagarAuditoria()
    @Query("DELETE FROM sincronizacao") suspend fun apagarSincronizacao()
    @Query("DELETE FROM sinc_dispositivo") suspend fun apagarSincDispositivos()

    @Insert suspend fun inserirContas(lista: List<ContaEntidade>)
    @Insert suspend fun inserirCategorias(lista: List<CategoriaEntidade>)
    @Insert suspend fun inserirMovimentacoes(lista: List<MovimentacaoEntidade>)
    @Insert suspend fun inserirAuditoria(lista: List<AuditoriaEntidade>)
    @Insert suspend fun inserirContasFixas(lista: List<ContaFixaEntidade>)
    @Insert suspend fun inserirObrigacoes(lista: List<ObrigacaoEntidade>)
    @Insert suspend fun inserirPagamentos(lista: List<PagamentoEntidade>)
    @Insert suspend fun inserirAjustesDeObrigacao(lista: List<ObrigacaoAjusteEntidade>)
    @Insert suspend fun inserirCompras(lista: List<CompraEntidade>)
    @Insert suspend fun inserirPagamentosDeFatura(lista: List<PagamentoFaturaEntidade>)
    @Insert suspend fun inserirEmprestimos(lista: List<EmprestimoEntidade>)
    @Insert suspend fun inserirPendenciasLevadas(lista: List<PendenciaLevadaEntidade>)
    @Insert suspend fun inserirObjetivos(lista: List<ObjetivoEntidade>)
    @Insert suspend fun inserirMovimentosReserva(lista: List<MovimentoReservaEntidade>)
    @Insert suspend fun inserirPartesCaixinha(lista: List<ParteCaixinhaEntidade>)
    @Insert suspend fun inserirPreRegistros(lista: List<PreRegistroEntidade>)
    @Insert suspend fun inserirConfiguracoesNotificacoes(lista: List<ConfiguracaoNotificacoesEntidade>)
    @Insert suspend fun inserirBancosNotificacoes(lista: List<BancoNotificacoesEntidade>)
}
