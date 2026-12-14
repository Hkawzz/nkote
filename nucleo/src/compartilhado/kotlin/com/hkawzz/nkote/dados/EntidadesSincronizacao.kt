package com.hkawzz.nkote.dados

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// Tabelas novas do esquema versão 11 (v0.11): sincronização com o PC (ADR 0043).
// São de CADA aparelho: não sincronizam e não vão no backup (restaurar desliga a sincronização).

/** O estado da sincronização deste aparelho. Uma linha só (id = [UNICA]); sem linha = desligada. */
@Entity(tableName = "sincronizacao")
data class SincronizacaoEntidade(
    @PrimaryKey val id: String = UNICA,
    /** Este aparelho na pasta (ex.: "celular-1a2b3c4d"). Os lotes dele ficam em lotes/<dispositivoId>/. */
    val dispositivoId: String,
    /** A base de onde os dois aparelhos partiram. Lote de outra base é ignorado. */
    val baseId: String,
    val ligadaEm: Long,
    /** O número do último lote gravado por este aparelho. */
    val ultimoSeqEnviado: Long,
    /** Até onde a auditoria já foi para os lotes (rowid). */
    val ultimaPosicaoEnviada: Long,
    /** Um lote já montado (JSON) que ainda não chegou à pasta: é gravado de novo, igual, na próxima vez. */
    val lotePendente: String?,
    val ultimaSincronizacaoEm: Long?,
    /** OK | PAUSADA | FALHA (null = nunca rodou). */
    val ultimoResultado: String?,
    val ultimaMensagem: String?,
    /** Avisos de saldo negativo depois de sincronizar (JSON), mostrados até o saldo voltar. */
    val avisos: String?,
    val atualizadoEm: Long,
) {
    companion object {
        const val UNICA = "unica"
    }
}

/** Até que lote de cada outro aparelho este aparelho já aplicou. */
@Entity(tableName = "sinc_dispositivo")
data class SincDispositivoEntidade(
    @PrimaryKey val dispositivoId: String,
    val ultimoSeqAplicado: Long,
    val atualizadoEm: Long,
)

@Dao
interface EstadoDaSincronizacaoDao {
    @Query("SELECT * FROM sincronizacao WHERE id = 'unica'") fun observar(): Flow<SincronizacaoEntidade?>
    @Query("SELECT * FROM sincronizacao WHERE id = 'unica'") suspend fun buscar(): SincronizacaoEntidade?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun salvar(e: SincronizacaoEntidade)
    @Query("DELETE FROM sincronizacao") suspend fun desligar()

    @Query("SELECT * FROM sinc_dispositivo WHERE dispositivoId = :id") suspend fun dispositivo(id: String): SincDispositivoEntidade?
    @Query("SELECT * FROM sinc_dispositivo") suspend fun dispositivos(): List<SincDispositivoEntidade>
    /** v0.11.3: "Último lote recebido do PC" na tela da sincronização. */
    @Query("SELECT * FROM sinc_dispositivo") fun observarDispositivos(): Flow<List<SincDispositivoEntidade>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun salvarDispositivo(e: SincDispositivoEntidade)
    @Query("DELETE FROM sinc_dispositivo") suspend fun esquecerDispositivos()

    /** De que aparelho veio a última alteração de um registro (null = deste aparelho ou da base). */
    @Query("SELECT origemDispositivoId FROM auditoria WHERE entidade = :entidade AND entidadeId = :id ORDER BY rowid DESC LIMIT 1")
    suspend fun origemDaUltimaAlteracao(entidade: String, id: String): String?
}
