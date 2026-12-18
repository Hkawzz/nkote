package com.hkawzz.nkote.novidades

// v0.13 (item 10, ADR 0055): "Novidades da versão X", montada da seção da versão no CHANGELOG.md
// (o build põe só essa seção no programa). Cada versão do app mostra só o que é dela. O celular e o PC usam este leitor.

data class ItemDasNovidades(val texto: String, val subitens: List<String> = emptyList())
data class SecaoDasNovidades(val titulo: String, val itens: List<ItemDasNovidades>)
data class Novidades(val versao: String, val data: String?, val avisos: List<String>, val secoes: List<SecaoDasNovidades>) {
    val vazia: Boolean get() = avisos.isEmpty() && secoes.isEmpty()
}

object LeitorDeNovidades {
    /**
     * "Só na versão pessoal", "(versão do GitHub)", "Só na versão da Play", "Só na versão da demonstração"…
     * O que não tem marca é de todas. O celular usa "pessoal", "github" e "play"; o PC, "pessoal" e "demo".
     */
    private val MARCA = Regex("""(?i)(^só na versão (pessoal|do github|da play|da demonstração))|(\((só na )?versão (pessoal|do github|da play|da demonstração)\))""")
    private val CABECALHO = Regex("""^## \[([^\]]+)\](?:\s*-\s*(\S+))?""")

    /** A versão a que o texto pertence ("pessoal", "do github" ou "da play"), ou null se é de todas. */
    fun versaoDoTexto(texto: String): String? {
        val m = MARCA.find(texto.trim()) ?: return null
        return (m.groups[2] ?: m.groups[5])!!.value.lowercase()
    }

    private fun marcaDoFlavor(flavor: String) = when (flavor) {
        "pessoal" -> "pessoal"
        "github" -> "do github"
        "demo" -> "da demonstração"
        else -> "da play"
    }

    private fun serve(texto: String, flavor: String): Boolean = versaoDoTexto(texto).let { it == null || it == marcaDoFlavor(flavor) }

    /** Tira a marcação do Markdown que o app não desenha: **negrito**, `código` e [links](...). */
    fun limpar(texto: String): String = texto
        .replace(Regex("""\[([^\]]+)\]\([^)]*\)"""), "$1")
        .replace("**", "")
        .replace("`", "")
        .trim()

    /** null se não há seção de versão no texto. [flavor]: "pessoal", "github" ou "play". */
    fun ler(md: String, flavor: String): Novidades? {
        val linhas = md.lines()
        val cab = linhas.firstNotNullOfOrNull { CABECALHO.find(it) } ?: return null
        val avisos = mutableListOf<String>()
        val secoes = mutableListOf<Pair<String, MutableList<ItemDasNovidades>>>()
        var ignorandoItem = false
        for (bruta in linhas.dropWhile { !it.startsWith("## [") }.drop(1)) {
            if (bruta.isBlank()) continue
            val recuo = bruta.length - bruta.trimStart().length
            val linha = bruta.trim()
            when {
                linha.startsWith("## ") -> break
                linha.startsWith("### ") -> { secoes += limpar(linha.removePrefix("### ")) to mutableListOf(); ignorandoItem = false }
                linha.startsWith(">") -> {
                    val t = limpar(linha.removePrefix(">"))
                    if (t.isNotEmpty() && serve(t, flavor)) avisos += t
                }
                linha.startsWith("- ") && recuo >= 2 -> {
                    val itens = secoes.lastOrNull()?.second ?: continue
                    val t = limpar(linha.removePrefix("- "))
                    if (ignorandoItem || itens.isEmpty() || !serve(t, flavor)) continue
                    val ultimo = itens.removeAt(itens.lastIndex)
                    itens += ultimo.copy(subitens = ultimo.subitens + t)
                }
                linha.startsWith("- ") -> {
                    val t = limpar(linha.removePrefix("- "))
                    ignorandoItem = !serve(t, flavor)
                    if (ignorandoItem) continue
                    if (secoes.isEmpty()) secoes += "Novo" to mutableListOf()
                    secoes.last().second += ItemDasNovidades(t)
                }
                else -> {
                    // Texto solto: antes das seções vira aviso; dentro de uma seção, um item.
                    val t = limpar(linha)
                    if (!serve(t, flavor)) continue
                    if (secoes.isEmpty()) avisos += t else secoes.last().second += ItemDasNovidades(t)
                }
            }
        }
        return Novidades(
            versao = cab.groupValues[1],
            data = cab.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() },
            avisos = avisos,
            secoes = secoes.filter { it.second.isNotEmpty() }.map { (t, i) -> SecaoDasNovidades(t, i) },
        )
    }
}

/** O que aparece ao abrir o app. */
enum class Abertura { PRIMEIRO_USO, NOVIDADES, NADA }

/**
 * Primeiro uso: só num app sem contas que nunca mostrou as telas de boas-vindas. Quem atualiza (já tem
 * dados) vê as Novidades uma vez por versão. Quem acabou de passar pelo primeiro uso não vê as Novidades.
 */
fun decidirAbertura(primeiroUsoVisto: Boolean, novidadesVistas: String?, versao: String, temDados: Boolean, temNovidades: Boolean): Abertura = when {
    !primeiroUsoVisto && !temDados -> Abertura.PRIMEIRO_USO
    temNovidades && novidadesVistas != versao -> Abertura.NOVIDADES
    else -> Abertura.NADA
}

