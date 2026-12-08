package com.hkawzz.nkote.dados

import androidx.sqlite.db.SupportSQLiteDatabase
import com.hkawzz.nkote.dominio.PartesCaixinha
import com.hkawzz.nkote.dominio.TipoMovimentacao
import java.time.LocalDate

// v0.10 (ADR 0039): parte da migração 8 → 9 que usa a API do SQLite do Android. Continua só
// no Android: o PC não migra bancos antigos, ele só abre bancos da versão atual.

private fun idDaLinhaNaMigracao(m: PartesCaixinha.Mov, i: Int) = "parte-${m.id}-$i"

/** A mesma conta, direto no SQLite, para a migração 8 → 9 (antes de o Room abrir o banco). */
fun recalcularPartesNoBanco(db: SupportSQLiteDatabase) {
    val caixinhas = mutableSetOf<String>()
    db.query("SELECT id FROM conta WHERE natureza = 'CAIXINHA'").use { while (it.moveToNext()) caixinhas += it.getString(0) }
    if (caixinhas.isEmpty()) return
    val movs = mutableListOf<PartesCaixinha.Mov>()
    db.query("SELECT id, tipo, data, valorCentavos, contaId, contaDestinoId, criadoEm FROM movimentacao WHERE excluidoEm IS NULL").use { c ->
        while (c.moveToNext()) {
            val conta = c.getString(4)
            val destino = if (c.isNull(5)) null else c.getString(5)
            if (conta !in caixinhas && destino !in caixinhas) continue
            movs += PartesCaixinha.Mov(c.getString(0), TipoMovimentacao.valueOf(c.getString(1)), LocalDate.parse(c.getString(2)), c.getLong(3), conta, destino, c.getLong(6))
        }
    }
    val criado = movs.associate { it.id to it.criadoEm }
    for (l in PartesCaixinha.recalcular(caixinhas, movs, ::idDaLinhaNaMigracao)) {
        val quando = criado[l.movimentacaoId] ?: 0
        db.execSQL(
            "INSERT INTO `parte_caixinha` (`id`, `caixinhaId`, `parteContaId`, `valorCentavos`, `movimentacaoId`, `grupoId`, `data`, `criadoEm`, `atualizadoEm`, `excluidoEm`) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NULL)",
            arrayOf<Any?>(l.id, l.caixinhaId, l.parteContaId, l.valor, l.movimentacaoId, l.grupoId, l.data.toString(), quando, quando),
        )
    }
}
