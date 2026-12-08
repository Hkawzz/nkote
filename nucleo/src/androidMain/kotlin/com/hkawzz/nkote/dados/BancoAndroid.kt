package com.hkawzz.nkote.dados

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction as transacaoDoRoom

// v0.10 (ADR 0039): o que o :nucleo precisa do Android. O resto do código do banco é o mesmo
// do app de PC (src/compartilhado).

/** Uma transação do banco (no Android, a do room-ktx, como sempre foi). */
suspend fun <R> NkPayBanco.withTransaction(bloco: suspend () -> R): R = transacaoDoRoom { bloco() }

/** Cria o banco do app Android: guarda uma cópia antes de qualquer migração e aplica as migrações. */
fun NkPayBanco.Companion.criar(context: Context): NkPayBanco {
    val app = context.applicationContext
    // Antes de qualquer migração, guarda uma cópia do arquivo do banco como está.
    copiarAntesDeMigrar(
        arquivoBanco = app.getDatabasePath(NkPayBanco.NOME_ARQUIVO),
        pastaCopias = java.io.File(app.filesDir, "copias-antes-de-migrar"),
        versaoAtual = NkPayBanco.VERSAO,
        agora = System.currentTimeMillis(),
    )
    return Room.databaseBuilder(app, NkPayBanco::class.java, NkPayBanco.NOME_ARQUIVO)
        .addMigrations(*MIGRACOES)
        .build()
}