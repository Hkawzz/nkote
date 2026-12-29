package com.hkawzz.nkote.rascunhos

import kotlin.math.max

/** Um retângulo na folha (nas unidades dela, não em pixels da tela). */
data class AreaDaFolha(val x: Float, val y: Float, val largura: Float, val altura: Float) {
    val direita: Float get() = x + largura
    val base: Float get() = y + altura
    fun cruza(o: AreaDaFolha) = x < o.direita && o.x < direita && y < o.base && o.y < base
    fun contem(o: AreaDaFolha) = o.x >= x && o.y >= y && o.direita <= direita && o.base <= base
}

/**
 * v1.0.0 (item 6, ADR 0060): onde entra um item novo, igual no celular e no PC. Sempre DENTRO do que
 * está à vista ([vista]), sem mexer na posição nem no zoom da folha:
 * 1. logo abaixo do item selecionado, se ele está à vista e há lugar (senão, ao lado dele);
 * 2. senão, no lugar livre mais perto do meio da vista;
 * 3. com a vista cheia, no meio, um pouco deslocado a cada [insercao], para não esconder o anterior.
 * Um item maior que a vista (zoom alto) entra com o canto de cima à esquerda à vista.
 */
fun lugarParaInserir(
    vista: AreaDaFolha,
    largura: Float,
    altura: Float,
    ocupados: List<AreaDaFolha>,
    selecionado: AreaDaFolha?,
    insercao: Int = 0,
): Pair<Float, Float> {
    fun dentro(x: Float, y: Float) = AreaDaFolha(
        x.coerceIn(vista.x, max(vista.x, vista.direita - largura)),
        y.coerceIn(vista.y, max(vista.y, vista.base - altura)),
        largura, altura,
    )
    fun livre(a: AreaDaFolha) = vista.contem(a) && ocupados.none { it.cruza(a) }

    if (selecionado != null && selecionado.cruza(vista)) {
        val abaixo = AreaDaFolha(selecionado.x, selecionado.base + ESPACO_ENTRE_ITENS, largura, altura)
        val aoLado = AreaDaFolha(selecionado.direita + ESPACO_ENTRE_ITENS, selecionado.y, largura, altura)
        listOf(abaixo, dentro(abaixo.x, abaixo.y), aoLado).firstOrNull(::livre)?.let { return it.x to it.y }
    }
    val meio = dentro(vista.x + (vista.largura - largura) / 2, vista.y + (vista.altura - altura) / 2)
    if (livre(meio)) return meio.x to meio.y
    // Os lugares possíveis, do mais perto do meio para o mais longe.
    val passoX = largura / 2 + ESPACO_ENTRE_ITENS
    val passoY = altura / 2 + ESPACO_ENTRE_ITENS
    val lugares = (-PASSOS..PASSOS).flatMap { i -> (-PASSOS..PASSOS).map { j -> dentro(meio.x + i * passoX, meio.y + j * passoY) } }
    lugares.filter(::livre).minByOrNull { (it.x - meio.x).let { d -> d * d } + (it.y - meio.y).let { d -> d * d } }?.let { return it.x to it.y }
    val desvio = (vista.largura / 40) * (insercao % 6)
    return dentro(meio.x + desvio, meio.y + desvio).let { it.x to it.y }
}

private const val ESPACO_ENTRE_ITENS = 12f
private const val PASSOS = 8
