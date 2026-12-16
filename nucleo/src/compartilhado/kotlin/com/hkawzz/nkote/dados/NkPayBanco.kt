package com.hkawzz.nkote.dados

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * O banco de dados do app (SQLite, via Room).
 *
 * - exportSchema = true: o esquema de cada versão vai para app/schemas/ (no Git).
 * - v0.10 (ADR 0039): esta declaração mora no módulo :nucleo, usado pelo app Android e pelo
 *   app de PC. O esquema (e o identityHash) não muda.
 * - NUNCA usar fallbackToDestructiveMigration: isso apagaria os dados reais quando
 *   a versão do banco mudasse. Cada mudança de versão precisa de uma migração
 *   escrita à mão e testada. Ver docs/decisoes/0008-banco-de-dados.md.
 */
@Database(
    entities = [
        // Versão 1
        ContaEntidade::class, CategoriaEntidade::class, MovimentacaoEntidade::class, AuditoriaEntidade::class,
        // Versão 2 (v0.3): só tabelas novas; as da versão 1 não mudam.
        ContaFixaEntidade::class, ObrigacaoEntidade::class, PagamentoEntidade::class, ObrigacaoAjusteEntidade::class,
        // Versão 3 (v0.4): compras e abatimentos de fatura; categoria ganha icone e cor (ADR 0014).
        CompraEntidade::class, PagamentoFaturaEntidade::class,
        // Versão 4 (v0.5): empréstimos; obrigacao ganha emprestimoId (ADR 0020).
        EmprestimoEntidade::class,
        // Versão 5 (v0.6): pendências levadas; compra ganha valorOriginalCentavos (ADR 0024).
        PendenciaLevadaEntidade::class,
        // Versão 6 (v0.7): objetivos e movimentos de reserva; só tabelas novas (ADR 0028).
        ObjetivoEntidade::class, MovimentoReservaEntidade::class,
        // Versão 7 (v0.8): objetivo ganha contaCaixinhaId; configuração do backup automático (ADR 0033).
        ConfiguracaoBackupEntidade::class,
        // Versão 9 (v0.9): partes das caixinhas.
        ParteCaixinhaEntidade::class,
        // Versão 10 (v0.9): pré-registros das notificações dos bancos (vazias na versão play).
        PreRegistroEntidade::class, ConfiguracaoNotificacoesEntidade::class, BancoNotificacoesEntidade::class, NotificacaoNaoReconhecidaEntidade::class,
        // Versão 11 (v0.11): sincronização com o PC; auditoria ganha origemDispositivoId (ADR 0043).
        SincronizacaoEntidade::class, SincDispositivoEntidade::class,
    ],
    version = NkPayBanco.VERSAO,
    exportSchema = true,
)
abstract class NkPayBanco : RoomDatabase() {
    abstract fun contaDao(): ContaDao
    abstract fun categoriaDao(): CategoriaDao
    abstract fun movimentacaoDao(): MovimentacaoDao
    abstract fun auditoriaDao(): AuditoriaDao
    abstract fun backupDao(): BackupDao
    abstract fun contaFixaDao(): ContaFixaDao
    abstract fun obrigacaoDao(): ObrigacaoDao
    abstract fun pagamentoDao(): PagamentoDao
    abstract fun ajusteObrigacaoDao(): AjusteObrigacaoDao
    abstract fun compraDao(): CompraDao
    abstract fun pagamentoFaturaDao(): PagamentoFaturaDao
    abstract fun emprestimoDao(): EmprestimoDao
    abstract fun pendenciaLevadaDao(): PendenciaLevadaDao
    abstract fun objetivoDao(): ObjetivoDao
    abstract fun movimentoReservaDao(): MovimentoReservaDao
    abstract fun configuracaoBackupDao(): ConfiguracaoBackupDao
    abstract fun parteCaixinhaDao(): ParteCaixinhaDao
    abstract fun preRegistroDao(): PreRegistroDao
    abstract fun configuracaoNotificacoesDao(): ConfiguracaoNotificacoesDao
    abstract fun naoReconhecidaDao(): NaoReconhecidaDao
    /** v0.11 (ADR 0042): leitura e gravação genéricas das tabelas sincronizadas. */
    abstract fun sincronizacaoDao(): SincronizacaoDao
    abstract fun estadoDaSincronizacaoDao(): EstadoDaSincronizacaoDao

    companion object {
        /** Versão do esquema. Também vai no manifesto de cada backup. */
        /** v0.12 (ADR 0045): 12 = a hora da movimentação. */
        const val VERSAO = 12
        const val NOME_ARQUIVO = "nk-pay.db"
        // A criação no Android (com a cópia antes de migrar) fica em androidMain (BancoAndroid.kt).
    }
}
