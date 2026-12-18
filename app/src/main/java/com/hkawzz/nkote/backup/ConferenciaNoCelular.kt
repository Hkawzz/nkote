package com.hkawzz.nkote.backup

import android.content.Context
import androidx.room.Room
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.ConferenciaDeBackup
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.ResultadoDaConferencia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * v0.13 (item 6, ADR 0051): a conferência do backup no celular, em todas as versões. Confere o
 * backup mais novo da pasta do backup automático uma vez por semana (ao abrir a Início e depois de
 * cada backup automático) e quando o dono toca "Conferir agora". O último resultado fica guardado
 * (fora do banco: nada de migração) e aparece em Mais → Backup; se deu problema, também na Início.
 */
object ConferenciaNoCelular {
    private const val ARQUIVO = "conferencia_backup"
    private const val CHAVE = "ultima"
    private val _ultima = MutableStateFlow<ResultadoDaConferencia?>(null)
    @Volatile private var carregada = false
    private val umaPorVez = Mutex()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)

    fun ultima(context: Context): StateFlow<ResultadoDaConferencia?> {
        if (!carregada) {
            carregada = true
            _ultima.value = prefs(context).getString(CHAVE, null)?.let {
                runCatching { ResultadoDaConferencia.json.decodeFromString(ResultadoDaConferencia.serializer(), it) }.getOrNull()
            }
        }
        return _ultima
    }

    /** "Conferir agora". Nunca lança. */
    suspend fun conferirAgora(context: Context, container: AppContainer): ResultadoDaConferencia = umaPorVez.withLock {
        withContext(Dispatchers.IO) {
            val uri = container.backupAutomatico.atual().pastaUri
            val r = if (uri == null) {
                ResultadoDaConferencia("", null, container.relogio.agora(), ResultadoDaConferencia.Situacao.SEM_BACKUP, listOf("Escolha a pasta do backup automático para o app conferir."))
            } else {
                val app = context.applicationContext
                ConferenciaDeBackup(container.relogio, { Room.inMemoryDatabaseBuilder(app, NkPayBanco::class.java).build() }, File(app.cacheDir, "conferir"))
                    .conferirOMaisNovo(PastaDoSeletor(app, uri))
            }
            guardar(context, r)
            r
        }
    }

    /** Uma vez por semana (e só com a pasta escolhida). */
    suspend fun conferirSePreciso(context: Context, container: AppContainer) {
        if (container.backupAutomatico.atual().pastaUri == null) return
        if (ConferenciaDeBackup.precisaConferir(ultima(context).value?.conferidoEm, container.relogio.agora())) conferirAgora(context, container)
    }

    private fun guardar(context: Context, r: ResultadoDaConferencia) {
        prefs(context).edit().putString(CHAVE, ResultadoDaConferencia.json.encodeToString(ResultadoDaConferencia.serializer(), r)).apply()
        carregada = true
        _ultima.value = r
    }

    /** Só para os testes. */
    internal fun esquecer(context: Context) {
        prefs(context).edit().clear().commit()
        carregada = false
        _ultima.value = null
    }
}
