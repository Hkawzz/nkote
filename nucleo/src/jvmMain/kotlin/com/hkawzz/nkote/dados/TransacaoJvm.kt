package com.hkawzz.nkote.dados

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection

// v0.10 (ADR 0039): o que o :nucleo precisa na JVM (app de PC e testes de regra na JVM).

/** Uma transação do banco (na JVM, a transação imediata da API multiplataforma do Room). */
suspend fun <R> NkPayBanco.withTransaction(bloco: suspend () -> R): R =
    useWriterConnection { conexao -> conexao.immediateTransaction { bloco() } }