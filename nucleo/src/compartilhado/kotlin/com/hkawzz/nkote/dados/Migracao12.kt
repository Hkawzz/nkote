package com.hkawzz.nkote.dados

/**
 * 11 → 12 (v0.12, ADR 0045): a movimentação ganha a coluna `hora` (minutos desde a
 * meia-noite), vazia em todas as linhas que já existem. Nenhum valor muda.
 *
 * O SQL mora aqui (código compartilhado) porque, a partir do banco 12, o PC também migra o
 * banco dele (ADR 0043, "Consequências"). O Android aplica pelo `MIGRACAO_11_12`
 * (androidMain) e o PC pelo `MIGRACOES_JVM` (jvmMain). SQL copiado do esquema 12 do Room.
 */
object Migracao11Para12 {
    val SQL: List<String> = listOf(
        "ALTER TABLE `movimentacao` ADD COLUMN `hora` INTEGER",
    )
}
