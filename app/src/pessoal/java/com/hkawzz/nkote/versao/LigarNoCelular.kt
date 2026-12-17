package com.hkawzz.nkote.versao

import android.content.Context
import androidx.room.Room
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.AoLigar
import com.hkawzz.nkote.dados.InfoDaBase
import com.hkawzz.nkote.dados.MotivoDaBase
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.PastaDeBackup
import com.hkawzz.nkote.dados.PastaDeSincronizacao
import com.hkawzz.nkote.dados.Sincronizador
import com.hkawzz.nkote.dados.nomeAntesDaEscolha
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * v0.13 (item 2, ADR 0047): ligar a sincronização no celular em qualquer ordem. A regra está no
 * Sincronizador (:nucleo); aqui ficam as partes do celular: onde guardar a cópia de antes, o banco
 * antigo copiado e as categorias do app depois de começar do zero.
 */
class LigarNoCelular(
    private val app: Context,
    private val c: AppContainer,
    private val s: Sincronizador,
    private val pasta: PastaDeSincronizacao,
    /** A pasta do backup automático (a cópia antes-da-escolha vai ao lado dos automáticos). */
    private val pastaDoBackup: suspend () -> PastaDeBackup? = { c.backupAutomatico.atual().pastaUri?.let { com.hkawzz.nkote.backup.PastaDoSeletor(app, it) } },
    private val bancoTemporario: () -> NkPayBanco = { Room.inMemoryDatabaseBuilder(app, NkPayBanco::class.java).build() },
) {
    /** Só lê: nada muda aqui nem na pasta. */
    suspend fun avaliar(): AoLigar = s.avaliarAoLigar("este celular", bancoTemporario, File(app.cacheDir, "ligar"))

    /** Publica os dados deste celular como a base da pasta (pasta vazia, "Ficar com os do celular" ou "Começar do zero"). */
    suspend fun publicar(motivo: String = MotivoDaBase.LIGAR): Sincronizador.Resultado {
        s.ligar("celular", motivo) { c.backup.exportar(it, marcarComoUltimo = false) }
        return s.sincronizar()
    }

    /** O celular sem dados recebe os do PC sem perguntar (nada a perder, mas fica a cópia "antes de restaurar"). */
    suspend fun importar(info: InfoDaBase, bytes: ByteArray): Sincronizador.Resultado = s.importarNoLugar(info, bytes, c.backup, "celular")

    /** Os mesmos dados dos dois lados: só entra, sem trocar nada. */
    suspend fun entrar(info: InfoDaBase): Sincronizador.Resultado {
        s.entrar(info, "celular")
        s.prepararRelogio()
        return s.sincronizar()
    }

    /** "Ficar com os do PC": guarda os daqui e troca pelos da pasta. Devolve onde ficou a cópia. */
    suspend fun ficarComOsDaPasta(info: InfoDaBase, bytes: ByteArray): Pair<String, Sincronizador.Resultado> {
        val onde = guardarAntes()
        return onde to s.importarNoLugar(info, bytes, c.backup, "celular")
    }

    /** "Começar do zero nos dois": guarda os daqui, apaga, recria o padrão e publica a base vazia. */
    suspend fun comecarDoZero(): Pair<String, Sincronizador.Resultado> {
        val onde = guardarAntes()
        c.backup.zerar()
        c.categorias.garantirCategoriasIniciais()
        c.categorias.aplicarAparenciaSugerida()
        c.categorias.garantirJurosRecebidos()
        return onde to publicar(MotivoDaBase.ZERO)
    }

    /** A faixa "o outro aparelho começou de novo", confirmada: guarda os daqui e entra na base nova. */
    suspend fun aceitarBaseNova(): Pair<String, Sincronizador.Resultado> {
        val (info, bytes) = Sincronizador.baseMaisRecente(pasta) ?: error("A base nova ainda não chegou inteira pelo Drive. Espere alguns minutos e tente de novo.")
        return ficarComOsDaPasta(info, bytes)
    }

    /**
     * Antes de perder os dados: um `.nkote` completo (`antes-da-escolha-<data>.nkote`) na pasta do
     * backup automático (ou, sem ela, na pasta interna do app) e uma cópia do arquivo do banco em
     * `bancos-antigos/`. Nada disso é apagado depois. Devolve o texto de onde ficou.
     */
    suspend fun guardarAntes(): String {
        val nome = nomeAntesDaEscolha(c.relogio.agora())
        val naPasta = runCatching { pastaDoBackup()?.criar(nome)?.use { c.backup.exportar(it, marcarComoUltimo = false) } }.getOrNull() != null
        val onde = if (naPasta) {
            "$nome, na pasta do backup automático"
        } else {
            val interna = File(app.filesDir, "antes-da-escolha").apply { mkdirs() }
            File(interna, nome).outputStream().use { c.backup.exportar(it, marcarComoUltimo = false) }
            "$nome, na pasta interna do app (antes-da-escolha)"
        }
        copiarBancoAntigo()
        return onde
    }

    /** O Room não deixa renomear o banco aberto: o arquivo é copiado depois de um checkpoint do WAL. */
    private fun copiarBancoAntigo() {
        val arquivo = app.getDatabasePath(NkPayBanco.NOME_ARQUIVO)
        if (!arquivo.exists()) return
        runCatching { c.banco.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() } }
        val pasta = File(app.filesDir, "bancos-antigos").apply { mkdirs() }
        arquivo.copyTo(File(pasta, "nkote-antigo-${carimbo.format(Instant.ofEpochMilli(c.relogio.agora()).atZone(ZoneId.systemDefault()))}.db"), overwrite = false)
    }

    private companion object {
        val carimbo: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
    }
}
