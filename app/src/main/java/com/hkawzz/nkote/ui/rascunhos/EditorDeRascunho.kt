package com.hkawzz.nkote.ui.rascunhos

import com.hkawzz.nkote.rascunhos.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID

/**
 * PC 0.3.0; no celular desde a v0.13 (ADR 0053), igual ao do PC: o estado de um rascunho aberto. Toda mudança passa por aqui, e cada gesto (um traço, um
 * arrasto, uma passada de borracha, uma sessão de digitação) vira UM passo de desfazer.
 *
 * O desfazer guarda a lista de itens inteira de antes de cada passo: os itens são imutáveis, então
 * isso é barato e não tem como desfazer "pela metade".
 */
class EditorDeRascunho(inicial: Rascunho, private val agora: () -> Long = System::currentTimeMillis, private val limite: Int = 300) {
    var rascunho by mutableStateOf(inicial)
        private set
    val itens: List<ItemDoRascunho> get() = rascunho.itens

    private val desfeitos = ArrayDeque<List<ItemDoRascunho>>()
    private val refeitos = ArrayDeque<List<ItemDoRascunho>>()
    /** O gesto em andamento: mudanças com a mesma chave viram um passo só (ex.: "mover:id"). */
    private var gesto: String? = null

    /** Muda a cada alteração que precisa ser salva (o salvamento automático observa). */
    var alteracoes by mutableIntStateOf(0)
        private set
    private var pilhas by mutableIntStateOf(0)
    val podeDesfazer: Boolean get() = pilhas.let { desfeitos.isNotEmpty() }
    val podeRefazer: Boolean get() = pilhas.let { refeitos.isNotEmpty() }

    var selecionado by mutableStateOf<String?>(null)

    fun item(id: String?): ItemDoRascunho? = id?.let { i -> itens.firstOrNull { it.id == i } }

    private fun mudar(novos: List<ItemDoRascunho>, chave: String? = null) {
        if (novos == itens) return
        if (chave == null || chave != gesto) {
            desfeitos.addLast(itens)
            if (desfeitos.size > limite) desfeitos.removeFirst()
        }
        refeitos.clear()
        gesto = chave
        rascunho = rascunho.copy(itens = novos, editadoEm = agora())
        alteracoes++
        pilhas++
    }

    /** Termina o gesto: a próxima mudança vira um passo novo de desfazer. */
    fun fimDoGesto() { gesto = null }

    fun adicionar(item: ItemDoRascunho) { mudar(itens + item); gesto = null }

    fun mover(id: String, dx: Float, dy: Float) {
        if (dx == 0f && dy == 0f) return
        mudar(itens.map { if (it.id == id) it.movido(dx, dy) else it }, "mover:$id")
    }

    fun apagar(id: String) {
        mudar(itens.filterNot { it.id == id })
        gesto = null
        if (selecionado == id) selecionado = null
    }

    /** Borracha: apaga cada traço em que encostar; uma passada inteira é um passo de desfazer. */
    fun apagarNaPassada(ids: Collection<String>) {
        if (ids.isEmpty()) return
        mudar(itens.filterNot { it.id in ids }, "borracha")
    }

    /** Digitação numa caixa de texto: tudo até sair da caixa é um passo de desfazer. */
    fun editarTexto(id: String, texto: String) {
        mudar(itens.map { if (it.id == id && it is CaixaDeTexto) it.copy(texto = texto) else it }, "texto:$id")
    }

    /** Ao sair de uma caixa: se ficou vazia, some (e, se acabou de nascer, nem deixa passo de desfazer). */
    fun terminarTexto(id: String) {
        gesto = null
        val caixa = item(id) as? CaixaDeTexto ?: return
        if (caixa.texto.isNotBlank()) return
        val sem = itens.filterNot { it.id == id }
        if (desfeitos.lastOrNull() == sem) {
            desfeitos.removeLast()
            rascunho = rascunho.copy(itens = sem)
            alteracoes++
            pilhas++
        } else {
            mudar(sem)
            gesto = null
        }
        if (selecionado == id) selecionado = null
    }

    fun fixar(id: String, valor: Long) {
        mudar(itens.map { if (it.id == id && it is CartaoDeNumero) it.copy(valorFixado = valor, fixadoEm = agora()) else it })
        gesto = null
    }

    fun soltar(id: String) {
        mudar(itens.map { if (it.id == id && it is CartaoDeNumero) it.copy(valorFixado = null, fixadoEm = null) else it })
        gesto = null
    }

    fun desfazer(): Boolean {
        val antes = desfeitos.removeLastOrNull() ?: return false
        refeitos.addLast(itens)
        voltarPara(antes)
        return true
    }

    fun refazer(): Boolean {
        val depois = refeitos.removeLastOrNull() ?: return false
        desfeitos.addLast(itens)
        voltarPara(depois)
        return true
    }

    private fun voltarPara(lista: List<ItemDoRascunho>) {
        gesto = null
        rascunho = rascunho.copy(itens = lista, editadoEm = agora())
        if (item(selecionado) == null) selecionado = null
        alteracoes++
        pilhas++
    }

    /** Grade de pontos ligada ou não (não entra no desfazer). */
    fun trocarGrade() { rascunho = rascunho.copy(grade = !rascunho.grade); alteracoes++ }

    /** Rolagem e zoom: vão junto no próximo salvamento, mas sozinhos não pedem um (nem gastam versões). */
    fun mudarVisao(v: VisaoDaFolha) { rascunho = rascunho.copy(visao = v) }

    /** O nome mudou fora daqui (renomear na lista). */
    fun renomeado(nome: String) { rascunho = rascunho.copy(nome = nome) }

    companion object {
        fun novoId(): String = UUID.randomUUID().toString().take(12)
    }
}
