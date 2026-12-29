package com.hkawzz.nkote.ui.rascunhos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.hkawzz.nkote.rascunhos.AreaDaFolha
import com.hkawzz.nkote.rascunhos.lugarParaInserir
import com.hkawzz.nkote.rascunhos.CaixaDeTexto
import com.hkawzz.nkote.rascunhos.Calculadora
import com.hkawzz.nkote.rascunhos.CartaoDeNumero
import com.hkawzz.nkote.rascunhos.ItemDoRascunho
import com.hkawzz.nkote.rascunhos.Seta
import com.hkawzz.nkote.rascunhos.Traco
import com.hkawzz.nkote.rascunhos.VisaoDaFolha
import java.math.BigDecimal
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// v0.13 (item 8, ADR 0053): a folha dos rascunhos no celular. As mesmas regras do PC (0.3.0): o que
// um toque acerta, como um traço é desenhado, o "=" das contas. Só o jeito de mexer muda (toque).

/** As 3 espessuras da caneta (e da seta), iguais às do PC. */
val ESPESSURAS = listOf(2f to "Fina", 4f to "Média", 8f to "Grossa")
const val LARGURA_DO_MARCA_TEXTO = 18f
const val ESPACO_DA_GRADE = 24f
const val ZOOM_MINIMO = 0.25f
const val ZOOM_MAXIMO = 4f

fun distanciaAoSegmento(p: Offset, a: Offset, b: Offset): Float {
    val ab = b - a
    val l2 = ab.x * ab.x + ab.y * ab.y
    if (l2 == 0f) return (p - a).getDistance()
    val t = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / l2).coerceIn(0f, 1f)
    return (p - (a + ab * t)).getDistance()
}

fun pontosDe(t: Traco): List<Offset> = t.pontos.chunked(2).filter { it.size == 2 }.map { Offset(it[0], it[1]) }

fun tocaTraco(t: Traco, p: Offset, tolerancia: Float): Boolean {
    val pts = pontosDe(t)
    if (pts.isEmpty()) return false
    val raio = (if (t.marcaTexto) LARGURA_DO_MARCA_TEXTO else t.espessura) / 2 + tolerancia
    if (pts.size == 1) return (p - pts[0]).getDistance() <= raio
    return pts.zipWithNext().any { (a, b) -> distanciaAoSegmento(p, a, b) <= raio }
}

fun tocaSeta(s: Seta, p: Offset, tolerancia: Float): Boolean =
    distanciaAoSegmento(p, Offset(s.x1, s.y1), Offset(s.x2, s.y2)) <= s.espessura / 2 + tolerancia

/** O retângulo de um item na folha ([tamanhos]: medida das caixas de texto e dos cartões). */
fun limitesDe(item: ItemDoRascunho, tamanhos: Map<String, Size>): Rect = when (item) {
    is Traco -> pontosDe(item).ifEmpty { listOf(Offset.Zero) }.let { pts ->
        val m = (if (item.marcaTexto) LARGURA_DO_MARCA_TEXTO else item.espessura) / 2
        Rect(pts.minOf { it.x } - m, pts.minOf { it.y } - m, pts.maxOf { it.x } + m, pts.maxOf { it.y } + m)
    }
    is Seta -> Rect(min(item.x1, item.x2) - 12, min(item.y1, item.y2) - 12, max(item.x1, item.x2) + 12, max(item.y1, item.y2) + 12)
    is CaixaDeTexto -> (tamanhos[item.id] ?: item.texto.lines().let { l -> Size(max(40f, l.maxOf { it.length } * 10.5f + 12f), l.size * 26f + 6f) })
        .let { Rect(Offset(item.x, item.y), it) }
    is CartaoDeNumero -> (tamanhos[item.id] ?: Size(max(220f, item.rotulo.length * 8f + 70f), 72f)).let { Rect(Offset(item.x, item.y), it) }
}

/** O item de cima que está em [p] (caixas e cartões ficam por cima dos desenhos). */
fun itemEm(itens: List<ItemDoRascunho>, p: Offset, tamanhos: Map<String, Size>, tolerancia: Float): ItemDoRascunho? =
    itens.lastOrNull { (it is CaixaDeTexto || it is CartaoDeNumero) && limitesDe(it, tamanhos).contains(p) }
        ?: itens.lastOrNull { (it is Traco && tocaTraco(it, p, tolerancia)) || (it is Seta && tocaSeta(it, p, tolerancia)) }

/** O que a borracha apaga em [p]: traços e setas (caixas e cartões só pelo "Apagar"). */
fun apagaveisEm(itens: List<ItemDoRascunho>, p: Offset, tolerancia: Float): List<String> =
    itens.filter { (it is Traco && tocaTraco(it, p, tolerancia)) || (it is Seta && tocaSeta(it, p, tolerancia)) }.map { it.id }

/**
 * O botão "=": escreve o resultado da conta da linha onde está o cursor. null se a linha não é conta
 * (ou já tem o resultado certo); [Calculadora.Botao.DivisaoPorZero] não muda nada.
 */
fun resultadoNaLinhaDoCursor(campo: TextFieldValue): Pair<Calculadora.Botao, TextFieldValue?>? {
    val texto = campo.text
    val cursor = campo.selection.end.coerceIn(0, texto.length)
    val inicio = if (cursor == 0) 0 else texto.lastIndexOf('\n', cursor - 1) + 1
    val fim = texto.indexOf('\n', cursor).let { if (it < 0) texto.length else it }
    return when (val b = Calculadora.botaoDaLinha(texto.substring(inicio, fim)) ?: return null) {
        is Calculadora.Botao.Calcular -> b to TextFieldValue(texto.replaceRange(inicio, fim, b.novaLinha), TextRange(inicio + b.novaLinha.length))
        Calculadora.Botao.DivisaoPorZero -> b to null
    }
}

/** O valor de um número do app como texto de conta: 123456 → "1.234,56". */
fun valorComoTexto(centavos: Long): String = Calculadora.formatar(BigDecimal.valueOf(centavos, 2))

/**
 * Rolagem e zoom da folha aberta, e o que está sendo desenhado agora. As posições da folha são em dp
 * (no PC, 1 px = 1 dp): o mesmo rascunho tem o mesmo tamanho nos dois. [densidade] = px por dp da tela.
 */
class EstadoDaFolha(visao: VisaoDaFolha, val densidade: Float = 1f) {
    var pan by mutableStateOf(Offset(visao.x, visao.y))
    var zoom by mutableFloatStateOf(visao.zoom.coerceIn(ZOOM_MINIMO, ZOOM_MAXIMO))
    var editando by mutableStateOf<String?>(null)
    var campo by mutableStateOf(TextFieldValue(""))
    val tracoAtual = mutableStateListOf<Offset>()
    var setaAtual by mutableStateOf<Pair<Offset, Offset>?>(null)
    val tamanhos = mutableStateMapOf<String, Size>()
    var tamanhoDaTela by mutableStateOf(Size(1080f, 1600f))
    var aviso by mutableStateOf<String?>(null)
    /** O valor de agora de cada número do app (para "Fixar este valor"). */
    var valorAtual by mutableStateOf<Map<String, Long>>(emptyMap())
    /** Pedido da barra ("Escrever") para abrir uma caixa de texto. */
    var pedirEdicao by mutableStateOf<String?>(null)
    private var insercoes by mutableIntStateOf(0)

    /** px da tela por unidade da folha. */
    val escala: Float get() = zoom * densidade

    fun paraFolha(p: Offset): Offset = (p - pan) / escala
    fun naTela(p: Offset): Offset = pan + p * escala
    fun visao() = VisaoDaFolha(pan.x, pan.y, zoom)

    /** Zoom (25% a 400%) mantendo parado o ponto da folha que está sob [ponto] (o meio dos dedos). */
    fun zoomEm(ponto: Offset, novo: Float) {
        val z = novo.coerceIn(ZOOM_MINIMO, ZOOM_MAXIMO)
        val mundo = paraFolha(ponto)
        zoom = z
        pan = ponto - mundo * (z * densidade)
    }

    /**
     * v1.0.0 (item 6, ADR 0060): onde entra um [cartao] novo, pela regra do :nucleo (a mesma do PC):
     * abaixo do item selecionado, se ele está à vista, ou no lugar livre mais perto do meio. A vista não muda.
     */
    fun lugarPara(cartao: CartaoDeNumero, itens: List<ItemDoRascunho>, selecionado: ItemDoRascunho?): Offset {
        fun area(r: Rect) = AreaDaFolha(r.left, r.top, r.width, r.height)
        val margem = 12f * densidade
        val de = paraFolha(Offset(margem, margem))
        // Embaixo ficam o estado do salvamento e o botão do zoom.
        val ate = paraFolha(Offset(tamanhoDaTela.width - margem, tamanhoDaTela.height - margem - 36f * densidade))
        val medida = limitesDe(cartao, tamanhos)
        val (x, y) = lugarParaInserir(
            AreaDaFolha(de.x, de.y, ate.x - de.x, ate.y - de.y), medida.width, medida.height,
            itens.filter { it is CaixaDeTexto || it is CartaoDeNumero }.map { area(limitesDe(it, tamanhos)) },
            selecionado?.let { area(limitesDe(it, tamanhos)) }, insercoes++,
        )
        return Offset(x, y)
    }
}

fun DrawScope.desenharGrade(pan: Offset, escala: Float, densidade: Float) {
    var passo = ESPACO_DA_GRADE * escala
    while (passo < 12f * densidade) passo *= 2
    val x0 = ((pan.x % passo) + passo) % passo
    val y0 = ((pan.y % passo) + passo) % passo
    val pontos = ArrayList<Offset>()
    var y = y0
    while (y < size.height) {
        var x = x0
        while (x < size.width) { pontos += Offset(x, y); x += passo }
        y += passo
    }
    drawPoints(pontos, PointMode.Points, Color.White.copy(alpha = 0.09f), strokeWidth = 2.4f * densidade, cap = StrokeCap.Round)
}

/** Traço suavizado: curvas pelos pontos médios. */
fun DrawScope.desenharTraco(pts: List<Offset>, cor: Color, espessura: Float, marcaTexto: Boolean) {
    if (pts.isEmpty()) return
    val c = if (marcaTexto) cor.copy(alpha = 0.35f) else cor
    if (pts.size == 1 || pts.all { it == pts[0] }) { drawCircle(c, espessura / 2, pts[0]); return }
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size - 1) {
            val meio = (pts[i] + pts[i + 1]) / 2f
            quadraticTo(pts[i].x, pts[i].y, meio.x, meio.y)
        }
        lineTo(pts.last().x, pts.last().y)
    }
    drawPath(path, c, style = Stroke(espessura, cap = if (marcaTexto) StrokeCap.Square else StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.desenharSeta(a: Offset, b: Offset, cor: Color, espessura: Float, ponta: Boolean) {
    drawLine(cor, a, b, espessura, StrokeCap.Round)
    if (!ponta || a == b) return
    val ang = atan2(b.y - a.y, b.x - a.x)
    val l = max(12f, espessura * 3.5f)
    for (s in listOf(-1, 1)) {
        val t = ang + Math.PI.toFloat() + s * 0.45f
        drawLine(cor, b, Offset(b.x + l * cos(t), b.y + l * sin(t)), espessura, StrokeCap.Round)
    }
}
