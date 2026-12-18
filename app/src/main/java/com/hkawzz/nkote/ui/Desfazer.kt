package com.hkawzz.nkote.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.ContaRepositorio
import com.hkawzz.nkote.dados.Resultado
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * v0.13 (item 7, ADR 0052): o "Desfazer" do celular, igual ao do PC. Depois de salvar, a barra
 * de baixo mostra o que foi feito e "Desfazer" por 8 segundos. Desfazer chama o serviço de
 * sempre (excluir o que foi criado, voltar o que foi editado, desfazer o pagamento), então tudo
 * passa pelas mesmas regras e fica na auditoria. Só a última ação pode ser desfeita.
 */
class Desfazedor {
    data class Oferta(val id: Long, val texto: String, val acao: suspend AppContainer.() -> Resultado<*>)

    private val _oferta = MutableStateFlow<Oferta?>(null)
    val oferta: StateFlow<Oferta?> = _oferta
    private var n = 0L

    fun oferecer(texto: String, acao: suspend AppContainer.() -> Resultado<*>) {
        _oferta.value = Oferta(++n, texto, acao)
    }

    /** Se [r] deu certo, oferece desfazer com [acao] (que recebe o valor do resultado, ex.: o id criado). */
    fun <T> seDeuCerto(r: Resultado<T>, texto: String, acao: (T) -> suspend AppContainer.() -> Resultado<*>) {
        if (r is Resultado.Sucesso) oferecer(texto, acao(r.valor))
    }

    fun encerrar(id: Long) {
        if (_oferta.value?.id == id) _oferta.value = null
    }

    companion object {
        const val DURACAO_MS = 8_000L
    }
}

/** A marca da barra nos testes (para separar o "Desfazer" dela do das telas). */
const val TAG_BARRA_DESFAZER = "barra-desfazer"

/** Criar uma conta e desfazer: some se não tem nada; se já tem movimentação, é arquivada (como no PC). */
suspend fun AppContainer.desfazerCriacaoDeConta(id: String): Resultado<*> =
    when (contas.excluir(id)) {
        ContaRepositorio.ResultadoExclusao.Excluida, ContaRepositorio.ResultadoExclusao.NaoEncontrada -> Resultado.Sucesso(Unit)
        else -> contas.arquivar(id)
    }

/** A barra do "Desfazer" (fica no Scaffold de fora, então sobrevive à volta da tela do formulário). */
@Composable
fun BarraDeDesfazer(container: AppContainer, host: SnackbarHostState) {
    // Um efeito só, que não reinicia quando a oferta é limpa: senão o desfazer seria cancelado no meio.
    // Uma oferta nova substitui a que está na tela (collectLatest).
    LaunchedEffect(container) {
        container.desfazer.oferta.filterNotNull().collectLatest { o ->
            val r = withTimeoutOrNull(Desfazedor.DURACAO_MS) {
                host.showSnackbar(o.texto, actionLabel = "Desfazer", withDismissAction = true, duration = SnackbarDuration.Indefinite)
            }
            container.desfazer.encerrar(o.id)
            if (r != SnackbarResult.ActionPerformed) return@collectLatest
            val resposta = withContext(NonCancellable) {
                runCatching { o.acao(container) }.getOrElse { Resultado.Falha(it.message ?: "Não foi possível desfazer.") }
            }
            host.showSnackbar(
                when (resposta) {
                    is Resultado.Falha -> "Não deu para desfazer: ${resposta.mensagem}"
                    else -> "Desfeito"
                },
                duration = SnackbarDuration.Short,
            )
        }
    }
}
