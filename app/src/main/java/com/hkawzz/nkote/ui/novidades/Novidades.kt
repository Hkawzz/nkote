package com.hkawzz.nkote.ui.novidades

import android.content.Context
import com.hkawzz.nkote.novidades.LeitorDeNovidades
import com.hkawzz.nkote.novidades.Novidades

// v0.13 (item 10, ADR 0055): o leitor e a decisão estão no :nucleo (com.hkawzz.nkote.novidades).

/** As novidades que vieram no APK (null se não há). */
fun LeitorDeNovidades.doApp(context: Context, flavor: String): Novidades? =
        runCatching { context.assets.open("novidades.md").use { it.readBytes().decodeToString() } }.getOrNull()
            ?.let { ler(it, flavor) }?.takeIf { !it.vazia }

/** O que já foi visto (preferências do aparelho; não é dado financeiro e não vai no backup). */
class MarcasDaAbertura(context: Context) {
    private val prefs = context.getSharedPreferences("abertura", Context.MODE_PRIVATE)
    val primeiroUsoVisto: Boolean get() = prefs.getBoolean("primeiro_uso_visto", false)
    val novidadesVistas: String? get() = prefs.getString("novidades_vistas", null)
    fun marcarPrimeiroUso(versao: String) = prefs.edit().putBoolean("primeiro_uso_visto", true).putString("novidades_vistas", versao).apply()
    fun marcarNovidades(versao: String) = prefs.edit().putBoolean("primeiro_uso_visto", true).putString("novidades_vistas", versao).apply()
    fun marcarQueTemDados() = prefs.edit().putBoolean("primeiro_uso_visto", true).apply()
}
