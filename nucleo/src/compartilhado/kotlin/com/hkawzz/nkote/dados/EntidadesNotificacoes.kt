package com.hkawzz.nkote.dados

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

// =====================================================================================
// v0.9 (banco 10, item 10, ADR 0037): pré-registros vindos das notificações dos bancos.
// As tabelas existem nas DUAS versões (pessoal e play), para os backups serem os mesmos;
// na play elas ficam vazias. Nada aqui mexe em saldo: só a aprovação cria movimentação.
// =====================================================================================

/** Um pré-registro (caixa de entrada do sino). Status: PENDENTE, APROVADO, IGNORADO, CONCILIADO. */
@Serializable
@Entity(tableName = "pre_registro", indices = [Index("status"), Index("chave")])
data class PreRegistroEntidade(
    @PrimaryKey val id: String,
    /** MERCADO_PAGO | BRADESCO (o banco da primeira notificação). */
    val banco: String,
    /** O modelo que casou (ex.: bradesco-pix-enviado). */
    val modelo: String,
    /** ENTRADA | SAIDA | ENTRADA_PROPRIA | SAIDA_PROPRIA (da primeira notificação). */
    val sentido: String,
    /** ENTRADA | DESPESA | TRANSFERENCIA */
    val tipoSugerido: String,
    val valorCentavos: Long,
    val contraparte: String?,
    /** Horário da notificação (milissegundos). */
    val quando: Long,
    /** Conta da entrada/despesa, ou a ORIGEM da transferência (vazia = escolher ao aprovar). */
    val contaOrigemId: String?,
    /** Só na transferência: o destino (vazio = escolher ao aprovar). */
    val contaDestinoId: String?,
    val categoriaId: String?,
    val descricao: String,
    val status: String,
    /** Pacote + id/tag + texto: a mesma notificação reapresentada é tratada uma vez só. */
    val chave: String,
    /** Pareamento: a notificação do outro banco que formou esta transferência. */
    val chavePar: String?,
    val bancoPar: String?,
    /** A movimentação criada (aprovado) ou já lançada à mão (conciliado). */
    val movimentacaoId: String?,
    val criadoEm: Long,
    val atualizadoEm: Long,
    val excluidoEm: Long?,
)

/** Configuração geral (uma linha só): o nome do titular como aparece nos bancos. */
@Serializable
@Entity(tableName = "configuracao_notificacoes")
data class ConfiguracaoNotificacoesEntidade(
    @PrimaryKey val id: String,
    val titular: String?,
    val atualizadoEm: Long,
) {
    companion object { const val UNICA = "unica" }
}

/** Um banco: ligado ou não, a conta e o cartão do NKote ligados a ele, e os pacotes aceitos. */
@Serializable
@Entity(tableName = "banco_notificacoes")
data class BancoNotificacoesEntidade(
    /** MERCADO_PAGO | BRADESCO */
    @PrimaryKey val banco: String,
    val ativo: Boolean,
    val contaId: String?,
    val cartaoId: String?,
    /** Pacotes aceitos, separados por vírgula (vazio = os oficiais). */
    val pacotes: String?,
    val atualizadoEm: Long,
)

/** Uma notificação de banco permitido que não casou com nenhum modelo. NÃO vai no backup. */
@Entity(tableName = "notificacao_nao_reconhecida", indices = [Index("chave")])
data class NotificacaoNaoReconhecidaEntidade(
    @PrimaryKey val id: String,
    val pacote: String,
    val titulo: String,
    val texto: String,
    val quando: Long,
    val chave: String,
)

@Dao
interface PreRegistroDao {
    @Query("SELECT * FROM pre_registro WHERE excluidoEm IS NULL AND status = 'PENDENTE' ORDER BY quando DESC, id DESC")
    fun observarPendentes(): Flow<List<PreRegistroEntidade>>

    @Query("SELECT * FROM pre_registro WHERE excluidoEm IS NULL AND status = 'PENDENTE' ORDER BY quando DESC, id DESC")
    suspend fun pendentes(): List<PreRegistroEntidade>

    /** v0.12: as tratadas (aprovadas, ignoradas, conciliadas) mudadas desde [desde], da mais recente para a mais antiga. */
    @Query("SELECT * FROM pre_registro WHERE excluidoEm IS NULL AND status != 'PENDENTE' AND atualizadoEm >= :desde ORDER BY atualizadoEm DESC, id DESC")
    fun observarTratadas(desde: Long): Flow<List<PreRegistroEntidade>>

    @Query("SELECT * FROM pre_registro WHERE id = :id") suspend fun buscar(id: String): PreRegistroEntidade?
    @Query("SELECT COUNT(*) FROM pre_registro WHERE chave = :chave OR chavePar = :chave") suspend fun contarChave(chave: String): Int
    @Query("SELECT movimentacaoId FROM pre_registro WHERE movimentacaoId IS NOT NULL AND excluidoEm IS NULL") suspend fun movimentacoesLigadas(): List<String>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserir(p: PreRegistroEntidade)
    @Update suspend fun atualizar(p: PreRegistroEntidade)
}

@Dao
interface ConfiguracaoNotificacoesDao {
    @Query("SELECT * FROM configuracao_notificacoes WHERE id = 'unica'") fun observar(): Flow<ConfiguracaoNotificacoesEntidade?>
    @Query("SELECT * FROM configuracao_notificacoes WHERE id = 'unica'") suspend fun buscar(): ConfiguracaoNotificacoesEntidade?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun salvar(c: ConfiguracaoNotificacoesEntidade)

    @Query("SELECT * FROM banco_notificacoes ORDER BY banco") fun observarBancos(): Flow<List<BancoNotificacoesEntidade>>
    @Query("SELECT * FROM banco_notificacoes ORDER BY banco") suspend fun bancos(): List<BancoNotificacoesEntidade>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun salvarBanco(b: BancoNotificacoesEntidade)
}

@Dao
interface NaoReconhecidaDao {
    @Query("SELECT * FROM notificacao_nao_reconhecida ORDER BY quando DESC, id DESC") fun observar(): Flow<List<NotificacaoNaoReconhecidaEntidade>>
    @Query("SELECT COUNT(*) FROM notificacao_nao_reconhecida WHERE chave = :chave") suspend fun contarChave(chave: String): Int
    @Query("SELECT COUNT(*) FROM notificacao_nao_reconhecida") suspend fun contarTodas(): Int
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun inserir(n: NotificacaoNaoReconhecidaEntidade)
    @Query("DELETE FROM notificacao_nao_reconhecida WHERE id = :id") suspend fun apagar(id: String)
    /** Apaga as de mais de 30 dias e deixa só as [manter] mais recentes. */
    @Query("DELETE FROM notificacao_nao_reconhecida WHERE quando < :limite OR id NOT IN (SELECT id FROM notificacao_nao_reconhecida ORDER BY quando DESC, id DESC LIMIT :manter)")
    suspend fun limpar(limite: Long, manter: Int)
}
