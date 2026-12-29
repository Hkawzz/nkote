package com.hkawzz.nkote.ui.rascunhos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dados.Visoes
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.rascunhos.ArquivosDeRascunho
import com.hkawzz.nkote.rascunhos.CaixaDeTexto
import com.hkawzz.nkote.rascunhos.Calculadora
import com.hkawzz.nkote.rascunhos.CartaoDeNumero
import com.hkawzz.nkote.rascunhos.CoresDoRascunho
import com.hkawzz.nkote.rascunhos.EntradaDeRascunho
import com.hkawzz.nkote.rascunhos.ItemDoRascunho
import com.hkawzz.nkote.rascunhos.LeituraDeRascunho
import com.hkawzz.nkote.rascunhos.NumeroDoApp
import com.hkawzz.nkote.rascunhos.NumerosDoApp
import com.hkawzz.nkote.rascunhos.SalvamentoAutomatico
import com.hkawzz.nkote.rascunhos.Seta
import com.hkawzz.nkote.rascunhos.SimboloDoNumero
import com.hkawzz.nkote.rascunhos.TomDoNumero
import com.hkawzz.nkote.rascunhos.Traco
import com.hkawzz.nkote.rascunhos.textoEditado
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.LocalSimulando
import com.hkawzz.nkote.ui.componentes.NkCard
import com.hkawzz.nkote.ui.componentes.NkEstadoVazio
import com.hkawzz.nkote.ui.componentes.NkIconeComFundo
import com.hkawzz.nkote.ui.componentes.Subtela
import com.hkawzz.nkote.ui.componentes.aparenciaDaConta
import com.hkawzz.nkote.ui.componentes.corOuLilas
import com.hkawzz.nkote.ui.icones.IconesNk
import com.hkawzz.nkote.ui.theme.Espaco
import com.hkawzz.nkote.ui.theme.EstiloValor
import com.hkawzz.nkote.ui.theme.Fundo
import com.hkawzz.nkote.ui.theme.Lilas
import com.hkawzz.nkote.ui.theme.LilasClaro
import com.hkawzz.nkote.ui.theme.RaioV2
import com.hkawzz.nkote.ui.theme.RosaDespesa
import com.hkawzz.nkote.ui.theme.Roxo
import com.hkawzz.nkote.ui.theme.Superficies
import com.hkawzz.nkote.ui.theme.TextoPrincipal
import com.hkawzz.nkote.ui.theme.TextoSecundario
import com.hkawzz.nkote.ui.theme.VerdeEntrada
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

// v0.13 (item 8, ADR 0053): Rascunhos no celular. O mesmo formato do PC (um JSON por rascunho), as
// mesmas ferramentas e o mesmo "=" das contas. Um dedo desenha com a ferramenta escolhida; dois dedos
// movem a folha e dão zoom (25% a 400%); a caneta (stylus) desenha e a ponta de borracha apaga.
// Nada daqui toca no dinheiro: sem banco, sem auditoria, sem sincronização.

private val AMARELO = Color(CoresDoRascunho.AMARELO)

enum class Ferramenta(val nome: String) {
    SELECIONAR("Selecionar e mover"),
    CANETA("Caneta"),
    MARCA_TEXTO("Marca-texto"),
    BORRACHA("Borracha"),
    TEXTO("Texto"),
    SETA("Seta e linha"),
    ;

    val icone: ImageVector
        get() = when (this) {
            SELECIONAR -> IconesDosRascunhos.selecionar
            CANETA -> IconesDosRascunhos.caneta
            MARCA_TEXTO -> IconesDosRascunhos.marcaTexto
            BORRACHA -> IconesDosRascunhos.borracha
            TEXTO -> IconesDosRascunhos.texto
            SETA -> IconesDosRascunhos.seta
        }
}

/** Marcas para os testes. */
const val TAG_FOLHA = "folha-rascunho"
fun tagDaFerramenta(f: Ferramenta) = "ferramenta-${f.name.lowercase()}"

data class Pincel(val ferramenta: Ferramenta, val cor: Long, val espessura: Float, val ponta: Boolean)

// ----------------------------------------------------------------- números do app

/** Os números que o "Inserir número" oferece, das mesmas visões das telas (null enquanto carrega). */
@Composable
fun numerosDoApp(container: AppContainer): List<NumeroDoApp>? {
    val v by container.visao.collectAsState()
    val a by container.visaoAPagar.collectAsState()
    val c by container.visaoCredito.collectAsState()
    val e by container.visaoEmprestimos.collectAsState()
    return remember(v, a, c, e) {
        val f = v; val p = a; val cr = c; val em = e
        if (f == null || p == null || cr == null || em == null) null
        else runCatching { NumerosDoApp.lista(Visoes(f, p, cr, em), container.relogio.hoje()) }.getOrNull()
    }
}

val NumeroDoApp.icone: ImageVector
    get() = when (simbolo) {
        SimboloDoNumero.CARTEIRA -> IconesNk.de("carteira")
        SimboloDoNumero.POUPANCA -> IconesNk.de("dinheiro")
        SimboloDoNumero.PRESENTE -> IconesNk.de("presente")
        SimboloDoNumero.CONTA -> conta?.let { aparenciaDaConta(it).first } ?: IconesNk.de("carteira")
        SimboloDoNumero.CALENDARIO -> Icons.Rounded.DateRange
        SimboloDoNumero.PAGO -> Icons.Rounded.CheckCircle
        SimboloDoNumero.ALERTA -> Icons.Rounded.Warning
        SimboloDoNumero.DEVO -> IconesDosRascunhos.seta
        SimboloDoNumero.ME_DEVEM -> Icons.Rounded.KeyboardArrowDown
        SimboloDoNumero.CARTAO -> IconesNk.de("cartao")
        SimboloDoNumero.ENTRADAS -> IconesNk.de("crescimento")
        SimboloDoNumero.SAIDAS -> Icons.Rounded.KeyboardArrowDown
        SimboloDoNumero.RESULTADO -> IconesDosRascunhos.numero
        SimboloDoNumero.CAIXINHA -> IconesNk.de(objetivo?.icone ?: "estrela")
    }

val NumeroDoApp.cor: Color
    get() = when (tom) {
        TomDoNumero.LILAS -> Lilas
        TomDoNumero.VERDE -> VerdeEntrada
        TomDoNumero.ROSA -> RosaDespesa
        TomDoNumero.PROPRIO -> conta?.let { aparenciaDaConta(it).second } ?: objetivo?.let { corOuLilas(it.cor) } ?: Lilas
    }

// ----------------------------------------------------------------- a lista

@Composable
fun RascunhosTela(aoVoltar: () -> Unit, aoAbrir: (String) -> Unit) {
    val container = LocalContainer.current
    val simulando = LocalSimulando.current
    val arquivos = container.rascunhos
    val escopo = rememberCoroutineScope()
    val mudou by container.rascunhosMudaram.collectAsState()
    var geracao by remember { mutableIntStateOf(0) }
    var entradas by remember { mutableStateOf<List<EntradaDeRascunho>?>(null) }
    var renomeando by remember { mutableStateOf<EntradaDeRascunho?>(null) }
    var naoAbre by remember { mutableStateOf<EntradaDeRascunho?>(null) }
    val hoje = container.relogio.hoje()

    LaunchedEffect(mudou, geracao) {
        entradas = withContext(Dispatchers.IO) { runCatching { arquivos.listar() }.getOrDefault(emptyList()) }
    }

    fun excluir(e: EntradaDeRascunho) {
        escopo.launch {
            val ex = withContext(Dispatchers.IO) { arquivos.excluir(e.id) }
            geracao++
            container.desfazer.oferecer("“${e.nome}” foi para os excluídos") {
                if (withContext(Dispatchers.IO) { rascunhos.desfazer(ex) }) { rascunhosMudaram.value++; Resultado.Sucesso(Unit) }
                else Resultado.Falha("já existe um rascunho no lugar dele")
            }
        }
    }

    Subtela(
        "Rascunhos", aoVoltar,
        botaoFlutuante = if (simulando) null else {
            {
                ExtendedFloatingActionButton(
                    text = { Text("Novo rascunho") },
                    icon = { Icon(Icons.Rounded.Add, null) },
                    onClick = { escopo.launch { val r = withContext(Dispatchers.IO) { arquivos.novo() }; aoAbrir(r.id) } },
                )
            }
        },
    ) { modifier ->
        val lista = entradas
        when {
            simulando -> NkEstadoVazio(
                IconesDosRascunhos.caneta, "Os rascunhos ficam fora da simulação",
                "A simulação mexe só nos números. Encerre a simulação para abrir os seus rascunhos.", modifier,
            )
            lista == null -> Box(modifier.fillMaxSize())
            lista.isEmpty() -> NkEstadoVazio(
                IconesDosRascunhos.caneta, "Nenhum rascunho ainda",
                "Uma folha para desenhar, escrever e fazer contas com os números do app. Nada daqui muda o seu dinheiro, e os rascunhos vão junto no backup.",
                modifier,
            )
            else -> LazyColumn(
                modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Espaco.m, end = Espaco.m, top = Espaco.xs, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(Espaco.xs),
            ) {
                items(lista, key = { it.id }) { e ->
                    LinhaDoRascunho(
                        e, if (e.problema == null) textoEditado(e.editadoEm, hoje) else "Não abre",
                        aoAbrir = { if (e.problema == null) aoAbrir(e.id) else naoAbre = e },
                        aoRenomear = { renomeando = e },
                        aoDuplicar = { escopo.launch { withContext(Dispatchers.IO) { arquivos.duplicar(e.id) }; geracao++ } },
                        aoExcluir = { excluir(e) },
                    )
                }
            }
        }
    }

    renomeando?.let { alvo ->
        var nome by remember(alvo.id) { mutableStateOf(alvo.nome) }
        AlertDialog(
            onDismissRequest = { renomeando = null },
            title = { Text("Renomear") },
            text = { OutlinedTextField(nome, { nome = it }, singleLine = true, label = { Text("Nome") }) },
            confirmButton = {
                TextButton(onClick = {
                    renomeando = null
                    escopo.launch { withContext(Dispatchers.IO) { arquivos.renomear(alvo.id, nome) }; geracao++ }
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { renomeando = null }) { Text("Cancelar") } },
        )
    }
    naoAbre?.let { alvo ->
        AlertDialog(
            onDismissRequest = { naoAbre = null },
            title = { Text("Este rascunho não abre") },
            text = { Text(alvo.problema.orEmpty()) },
            confirmButton = { TextButton(onClick = { naoAbre = null }) { Text("Entendi") } },
        )
    }
}

@Composable
private fun LinhaDoRascunho(
    e: EntradaDeRascunho,
    subtitulo: String,
    aoAbrir: () -> Unit,
    aoRenomear: () -> Unit,
    aoDuplicar: () -> Unit,
    aoExcluir: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    NkCard(aoClicar = aoAbrir) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NkIconeComFundo(if (e.problema == null) IconesDosRascunhos.caneta else Icons.Rounded.Warning, if (e.problema == null) Lilas else AMARELO, tamanho = 40.dp)
            Spacer(Modifier.width(Espaco.s))
            Column(Modifier.weight(1f)) {
                Text(e.nome, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitulo, style = MaterialTheme.typography.bodySmall, color = if (e.problema == null) TextoSecundario else AMARELO)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Mais opções de ${e.nome}") }
                DropdownMenu(menu, { menu = false }) {
                    if (e.problema == null) {
                        DropdownMenuItem({ Text("Renomear") }, { menu = false; aoRenomear() })
                        DropdownMenuItem({ Text("Duplicar") }, { menu = false; aoDuplicar() })
                    }
                    DropdownMenuItem({ Text("Excluir", color = RosaDespesa) }, { menu = false; aoExcluir() })
                }
            }
        }
    }
}

// ----------------------------------------------------------------- um rascunho aberto

@Composable
fun RascunhoTela(id: String, aoVoltar: () -> Unit) {
    val container = LocalContainer.current
    val arquivos = container.rascunhos
    val leitura = remember(id) { arquivos.ler(id) }
    when (leitura) {
        is LeituraDeRascunho.Problema -> Subtela("Rascunho", aoVoltar) { m ->
            NkEstadoVazio(Icons.Rounded.Warning, "Este rascunho não abre", leitura.mensagem, m)
        }
        is LeituraDeRascunho.Ok -> {
            val editor = remember(id) { EditorDeRascunho(leitura.rascunho) }
            EditorDaFolha(editor, arquivos, numerosDoApp(container), aoVoltar)
        }
    }
}

@Composable
fun EditorDaFolha(e: EditorDeRascunho, arquivos: ArquivosDeRascunho, numeros: List<NumeroDoApp>?, aoVoltar: () -> Unit) {
    val escopo = rememberCoroutineScope()
    var ferramenta by remember { mutableStateOf(Ferramenta.CANETA) }
    var cor by remember { mutableStateOf(CoresDoRascunho.BRANCO) }
    var espessura by remember { mutableStateOf(ESPESSURAS[1].first) }
    var ponta by remember { mutableStateOf(true) }
    var numerosAbertos by remember { mutableStateOf(false) }
    var estadoSalvo by remember { mutableStateOf("Salvo") }
    val densidade = LocalDensity.current.density
    val folha = remember(e) { EstadoDaFolha(e.rascunho.visao, densidade) }

    // Salva 1 s depois de parar de mexer (gravando fora da linha da tela).
    val salvamento = remember(e) {
        SalvamentoAutomatico(CoroutineScope(escopo.coroutineContext + Dispatchers.IO)) {
            if (!arquivos.gravar(e.rascunho)) error("o arquivo deste rascunho não abriu, então não é sobrescrito")
        }
    }
    LaunchedEffect(e) {
        snapshotFlow { e.alteracoes }.collect { n -> if (n > 0) { estadoSalvo = "Salvando…"; salvamento.marcar() } }
    }
    LaunchedEffect(salvamento) {
        while (true) {
            kotlinx.coroutines.delay(400)
            estadoSalvo = when { salvamento.erro != null -> "Não salvou: ${salvamento.erro}"; salvamento.pendente -> "Salvando…"; else -> "Salvo" }
        }
    }
    // Ao sair da tela e ao ir para segundo plano, salva o que estiver pendente.
    val dono = LocalLifecycleOwner.current
    val salvamentoAtual by rememberUpdatedState(salvamento)
    DisposableEffect(dono) {
        val observador = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_STOP) salvamentoAtual.salvarAgora() }
        dono.lifecycle.addObserver(observador)
        onDispose { dono.lifecycle.removeObserver(observador); salvamentoAtual.salvarAgora() }
    }
    LaunchedEffect(folha) { snapshotFlow { folha.visao() }.collect { e.mudarVisao(it) } }

    fun pararDeEditar() {
        folha.editando?.let { e.terminarTexto(it) }
        folha.editando = null
    }
    fun calcular() {
        val id = folha.editando ?: return
        val (b, novo) = resultadoNaLinhaDoCursor(folha.campo) ?: return
        if (novo == null) { folha.aviso = if (b == Calculadora.Botao.DivisaoPorZero) "Não dá para dividir por zero" else null; return }
        folha.campo = novo
        e.editarTexto(id, novo.text)
    }
    fun inserir(n: NumeroDoApp) {
        val id = folha.editando
        if (id != null) {
            val v = folha.campo
            val t = valorComoTexto(n.valor)
            val novo = v.text.replaceRange(v.selection.min, v.selection.max, t)
            folha.campo = TextFieldValue(novo, TextRange(v.selection.min + t.length))
            e.editarTexto(id, novo)
        } else {
            val cartao = CartaoDeNumero(EditorDeRascunho.novoId(), 0f, 0f, n.chave, n.rotulo, n.valor)
            val p = folha.lugarPara(cartao, e.itens, e.item(e.selecionado))
            e.adicionar(cartao.copy(x = p.x, y = p.y))
            e.selecionado = cartao.id
            ferramenta = Ferramenta.SELECIONAR
        }
        numerosAbertos = false
    }

    Subtela(
        e.rascunho.nome, aoVoltar,
        acoes = {
            IconButton(onClick = { numerosAbertos = true }) { Icon(IconesDosRascunhos.numero, contentDescription = "Inserir número do app") }
            IconButton(onClick = { e.trocarGrade() }) {
                Icon(IconesDosRascunhos.grade, contentDescription = if (e.rascunho.grade) "Esconder a grade" else "Mostrar a grade", tint = if (e.rascunho.grade) Lilas else TextoSecundario)
            }
        },
    ) { modifier ->
        Column(modifier.fillMaxSize()) {
            BarraDeFerramentas(e, ferramenta, { pararDeEditar(); ferramenta = it })
            BarraDoPincel(
                e, folha, ferramenta, cor, { cor = it }, espessura, { espessura = it }, ponta, { ponta = it },
                aoCalcular = ::calcular, aoConcluir = ::pararDeEditar,
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Folha(e, folha, numeros, Pincel(ferramenta, cor, espessura, ponta), ::pararDeEditar, ::calcular)
                Row(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(Espaco.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        folha.aviso ?: "$estadoSalvo · dois dedos movem e dão zoom",
                        style = MaterialTheme.typography.labelSmall, color = if (folha.aviso != null) AMARELO else TextoSecundario,
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${(folha.zoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = TextoSecundario,
                        modifier = Modifier.clip(CircleShape).background(Superficies.card)
                            .clickable { folha.zoomEm(Offset(folha.tamanhoDaTela.width / 2, folha.tamanhoDaTela.height / 2), 1f) }
                            .semantics { contentDescription = "Zoom de ${(folha.zoom * 100).roundToInt()}%. Toque para voltar a 100%" }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
    if (numerosAbertos) ListaDeNumeros(numeros, paraTexto = folha.editando != null, aoEscolher = ::inserir, aoFechar = { numerosAbertos = false })
}

@Composable
private fun BarraDeFerramentas(e: EditorDeRascunho, ferramenta: Ferramenta, aoFerramenta: (Ferramenta) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Espaco.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (f in Ferramenta.entries) {
            val ativa = f == ferramenta
            IconButton(onClick = { aoFerramenta(f) }, modifier = Modifier.testTag(tagDaFerramenta(f))) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (ativa) Roxo else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) { Icon(f.icone, contentDescription = f.nome, tint = if (ativa) LilasClaro else TextoSecundario) }
            }
        }
        Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(24.dp).background(Superficies.elevada))
        IconButton(onClick = { e.desfazer() }, enabled = e.podeDesfazer) { Icon(IconesDosRascunhos.desfazer, contentDescription = "Desfazer") }
        IconButton(onClick = { e.refazer() }, enabled = e.podeRefazer) { Icon(IconesDosRascunhos.refazer, contentDescription = "Refazer") }
    }
}

/** A segunda linha: o que serve para a ferramenta (cores e espessura), o item selecionado ou a caixa em edição. */
@Composable
private fun BarraDoPincel(
    e: EditorDeRascunho,
    folha: EstadoDaFolha,
    ferramenta: Ferramenta,
    cor: Long, aoCor: (Long) -> Unit,
    espessura: Float, aoEspessura: (Float) -> Unit,
    ponta: Boolean, aoPonta: (Boolean) -> Unit,
    aoCalcular: () -> Unit,
    aoConcluir: () -> Unit,
) {
    val selecionado = e.item(e.selecionado)
    Row(
        Modifier.fillMaxWidth().height(48.dp).horizontalScroll(rememberScrollState()).padding(horizontal = Espaco.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espaco.xs),
    ) {
        when {
            folha.editando != null -> {
                val botao = resultadoNaLinhaDoCursor(folha.campo)
                FilterChip(
                    selected = false, enabled = botao != null, onClick = aoCalcular,
                    label = {
                        Text(
                            when (val b = botao?.first) {
                                is Calculadora.Botao.Calcular -> "= ${b.resultado}"
                                Calculadora.Botao.DivisaoPorZero -> "Não dá para dividir por zero"
                                null -> "= (escreva uma conta)"
                            },
                        )
                    },
                )
                TextButton(onClick = aoConcluir) { Text("Concluir") }
            }
            ferramenta == Ferramenta.SELECIONAR && selecionado != null -> {
                if (selecionado is CartaoDeNumero) {
                    if (selecionado.valorFixado == null) {
                        TextButton(onClick = { e.fixar(selecionado.id, folha.valorAtual[selecionado.chave] ?: selecionado.valorNaInsercao) }) { Text("Fixar este valor") }
                    } else {
                        TextButton(onClick = { e.soltar(selecionado.id) }) { Text("Voltar a atualizar sozinho") }
                    }
                }
                if (selecionado is CaixaDeTexto) TextButton(onClick = { folha.pedirEdicao = selecionado.id }) { Text("Escrever") }
                TextButton(onClick = { e.apagar(selecionado.id) }) {
                    Icon(Icons.Rounded.Delete, null, tint = RosaDespesa, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Apagar", color = RosaDespesa)
                }
            }
            ferramenta == Ferramenta.SELECIONAR -> Text("Toque num item para selecionar; arraste para mover.", style = MaterialTheme.typography.bodySmall, color = TextoSecundario)
            ferramenta == Ferramenta.BORRACHA -> Text("Passe o dedo nos traços e setas para apagar.", style = MaterialTheme.typography.bodySmall, color = TextoSecundario)
            else -> {
                for ((c, nome) in CoresDoRascunho.todas) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(Color(c))
                            .border(if (c == cor) 3.dp else 0.dp, if (c == cor) LilasClaro else Color.Transparent, CircleShape)
                            .clickable { aoCor(c) }.semantics { contentDescription = "Cor $nome" + if (c == cor) " (escolhida)" else "" },
                    )
                }
                if (ferramenta == Ferramenta.CANETA || ferramenta == Ferramenta.SETA) {
                    Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(24.dp).background(Superficies.elevada))
                    for ((valor, nome) in ESPESSURAS) {
                        FilterChip(selected = valor == espessura, onClick = { aoEspessura(valor) }, label = { Text(nome) })
                    }
                }
                if (ferramenta == Ferramenta.SETA) FilterChip(selected = ponta, onClick = { aoPonta(!ponta) }, label = { Text("Com ponta") })
            }
        }
    }
}

private enum class Modo { TRACAR, APAGAR, SETA, MOVER, ROLAR, TOCAR_TEXTO, TRANSFORMAR }

@Composable
private fun Folha(
    e: EditorDeRascunho,
    folha: EstadoDaFolha,
    numeros: List<NumeroDoApp>?,
    pincel: Pincel,
    aoPararDeEditar: () -> Unit,
    aoCalcular: () -> Unit,
) {
    val atual by rememberUpdatedState(pincel)
    val pararDeEditar by rememberUpdatedState(aoPararDeEditar)
    LaunchedEffect(numeros) { folha.valorAtual = numeros.orEmpty().associate { it.chave to it.valor } }

    fun editar(id: String) {
        val c = e.item(id) as? CaixaDeTexto ?: return
        folha.editando = id
        folha.campo = TextFieldValue(c.texto, TextRange(c.texto.length))
        e.selecionado = id
    }
    LaunchedEffect(folha.pedirEdicao) { folha.pedirEdicao?.let { pararDeEditar(); editar(it); folha.pedirEdicao = null } }

    Box(
        Modifier.fillMaxSize().clipToBounds().background(Fundo)
            .onSizeChanged { folha.tamanhoDaTela = Size(it.width.toFloat(), it.height.toFloat()) }
            .testTag(TAG_FOLHA)
            .pointerInput(e) {
                awaitEachGesture {
                    val primeiro = awaitFirstDown(requireUnconsumed = false)
                    val tipo = primeiro.type
                    val daCaneta = tipo == PointerType.Stylus || tipo == PointerType.Eraser
                    val inicio = primeiro.position
                    val w0 = folha.paraFolha(inicio)
                    // Um toque na caixa em edição é dela (cursor, seleção do texto).
                    val emEdicao = folha.editando?.let { e.item(it) }
                    if (emEdicao != null && limitesDe(emEdicao, folha.tamanhos).inflate(8f).contains(w0)) return@awaitEachGesture
                    folha.aviso = null
                    val tol = 10f / folha.zoom
                    var ultimo = inicio
                    var movendo: String? = null
                    var andou = false
                    var modo: Modo? = when {
                        tipo == PointerType.Eraser -> Modo.APAGAR
                        else -> when (atual.ferramenta) {
                            Ferramenta.CANETA, Ferramenta.MARCA_TEXTO -> Modo.TRACAR
                            Ferramenta.BORRACHA -> Modo.APAGAR
                            Ferramenta.SETA -> Modo.SETA
                            Ferramenta.TEXTO -> Modo.TOCAR_TEXTO
                            Ferramenta.SELECIONAR -> {
                                val alvo = itemEm(e.itens, w0, folha.tamanhos, tol)
                                if (alvo != null) { movendo = alvo.id; Modo.MOVER } else Modo.ROLAR
                            }
                        }
                    }
                    if (modo != Modo.TOCAR_TEXTO && modo != Modo.ROLAR) pararDeEditar()
                    when (modo) {
                        Modo.TRACAR -> { folha.tracoAtual.clear(); folha.tracoAtual += w0 }
                        Modo.APAGAR -> e.apagarNaPassada(apagaveisEm(e.itens, w0, tol * 2))
                        Modo.SETA -> folha.setaAtual = w0 to w0
                        else -> {}
                    }
                    val jaSelecionado = movendo != null && movendo == e.selecionado
                    if (modo == Modo.MOVER) e.selecionado = movendo
                    if (modo == Modo.ROLAR) e.selecionado = null
                    primeiro.consume()

                    fun cancelarODesenho() {
                        folha.tracoAtual.clear()
                        folha.setaAtual = null
                        e.fimDoGesto()
                    }

                    while (true) {
                        val ev = awaitPointerEvent()
                        val ativos = ev.changes.filter { it.pressed && (!daCaneta || it.type == tipo) }
                        if (ativos.isEmpty()) break
                        if (!daCaneta && ativos.size >= 2) {
                            // Dois dedos: mover e dar zoom. O traço que tinha começado é deixado de lado.
                            if (modo != Modo.TRANSFORMAR) { cancelarODesenho(); modo = Modo.TRANSFORMAR }
                            val z = ev.calculateZoom()
                            val pan = ev.calculatePan()
                            val centro = ev.calculateCentroid(useCurrent = true)
                            if (centro.isSpecified()) folha.zoomEm(centro, folha.zoom * z)
                            folha.pan += pan
                            ev.changes.forEach { it.consume() }
                            continue
                        }
                        if (modo == Modo.TRANSFORMAR) { ev.changes.forEach { it.consume() }; continue }
                        val ch = ativos.first()
                        val p = ch.position
                        val delta = p - ultimo
                        ultimo = p
                        if ((p - inicio).getDistance() > viewConfiguration.touchSlop) andou = true
                        val w = folha.paraFolha(p)
                        when (modo) {
                            Modo.TRACAR -> if ((w - folha.tracoAtual.last()).getDistance() * folha.escala >= 1.5f) folha.tracoAtual += w
                            Modo.APAGAR -> e.apagarNaPassada(apagaveisEm(e.itens, w, tol * 2))
                            Modo.SETA -> folha.setaAtual = folha.setaAtual?.first?.let { it to w }
                            Modo.MOVER -> if (andou) movendo?.let { e.mover(it, delta.x / folha.escala, delta.y / folha.escala) }
                            Modo.ROLAR -> folha.pan += delta
                            else -> {}
                        }
                        ch.consume()
                    }
                    when (modo) {
                        Modo.TRACAR -> {
                            val pts = folha.tracoAtual.toList().let { if (it.size == 1) it + it[0] else it }
                            if (pts.isNotEmpty()) {
                                val marca = atual.ferramenta == Ferramenta.MARCA_TEXTO
                                e.adicionar(Traco(EditorDeRascunho.novoId(), pts.flatMap { listOf(it.x, it.y) }, atual.cor, if (marca) LARGURA_DO_MARCA_TEXTO else atual.espessura, marca))
                            }
                            folha.tracoAtual.clear()
                        }
                        Modo.SETA -> {
                            folha.setaAtual?.let { (a, b) ->
                                if ((b - a).getDistance() * folha.escala > 8f) e.adicionar(Seta(EditorDeRascunho.novoId(), a.x, a.y, b.x, b.y, atual.cor, atual.espessura, atual.ponta))
                            }
                            folha.setaAtual = null
                        }
                        Modo.TOCAR_TEXTO -> if (!andou) {
                            val alvo = itemEm(e.itens, w0, folha.tamanhos, tol) as? CaixaDeTexto
                            pararDeEditar()
                            if (alvo != null) editar(alvo.id)
                            else {
                                val nova = CaixaDeTexto(EditorDeRascunho.novoId(), w0.x, w0.y - 12f, "", atual.cor)
                                e.adicionar(nova); editar(nova.id)
                            }
                        }
                        // Tocar de novo numa caixa já selecionada abre para escrever.
                        Modo.MOVER -> { e.fimDoGesto(); if (!andou && jaSelecionado && e.item(movendo) is CaixaDeTexto) { pararDeEditar(); editar(movendo!!) } }
                        Modo.APAGAR -> e.fimDoGesto()
                        Modo.ROLAR -> if (!andou) pararDeEditar()
                        else -> {}
                    }
                }
            },
    ) {
        DesenhoDaFolha(e.itens, folha, e.rascunho.grade, e.selecionado, pincel)
        ItensSobreAFolha(e, folha, numeros, aoCalcular)
    }
}

private fun Offset.isSpecified() = this != Offset.Unspecified && x.isFinite() && y.isFinite()

@Composable
private fun DesenhoDaFolha(itens: List<ItemDoRascunho>, folha: EstadoDaFolha, grade: Boolean, selecionado: String?, pincel: Pincel) {
    Canvas(Modifier.fillMaxSize()) {
        val escala = folha.escala
        if (grade) desenharGrade(folha.pan, escala, folha.densidade)
        translate(folha.pan.x, folha.pan.y) {
            scale(escala, escala, Offset.Zero) {
                for (it in itens) when (it) {
                    is Traco -> desenharTraco(pontosDe(it), Color(it.cor), it.espessura, it.marcaTexto)
                    is Seta -> desenharSeta(Offset(it.x1, it.y1), Offset(it.x2, it.y2), Color(it.cor), it.espessura, it.ponta)
                    else -> {}
                }
                if (folha.tracoAtual.isNotEmpty()) {
                    val marca = pincel.ferramenta == Ferramenta.MARCA_TEXTO
                    desenharTraco(folha.tracoAtual, Color(pincel.cor), if (marca) LARGURA_DO_MARCA_TEXTO else pincel.espessura, marca)
                }
                folha.setaAtual?.let { (a, b) -> desenharSeta(a, b, Color(pincel.cor), pincel.espessura, pincel.ponta) }
                itens.firstOrNull { it.id == selecionado && (it is Traco || it is Seta) }?.let { s ->
                    val r = limitesDe(s, folha.tamanhos).inflate(6f / folha.zoom)
                    drawRect(Lilas, r.topLeft, r.size, style = Stroke(1.5f / folha.zoom, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f / folha.zoom, 4f / folha.zoom))))
                }
            }
        }
    }
}

private val estiloDoTexto @Composable get() = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp)

@Composable
private fun BoxScope.ItensSobreAFolha(e: EditorDeRascunho, folha: EstadoDaFolha, numeros: List<NumeroDoApp>?, aoCalcular: () -> Unit) {
    for (item in e.itens) {
        if (item !is CaixaDeTexto && item !is CartaoDeNumero) continue
        val (x, y) = when (item) { is CaixaDeTexto -> item.x to item.y; is CartaoDeNumero -> item.x to item.y; else -> 0f to 0f }
        androidx.compose.runtime.key(item.id) {
            Box(
                Modifier
                    .offset { IntOffset((folha.pan.x + x * folha.escala).roundToInt(), (folha.pan.y + y * folha.escala).roundToInt()) }
                    .graphicsLayer { scaleX = folha.zoom; scaleY = folha.zoom; transformOrigin = TransformOrigin(0f, 0f) }
                    .onSizeChanged { folha.tamanhos[item.id] = Size(it.width / folha.densidade, it.height / folha.densidade) }.testTag("item-${item.id}"),
            ) {
                when (item) {
                    is CaixaDeTexto ->
                        if (item.id == folha.editando) CampoDoTexto(item, folha.campo) { v -> folha.campo = v; e.editarTexto(item.id, v.text) }
                        else TextoNaFolha(item, item.id == e.selecionado)
                    is CartaoDeNumero -> CartaoNaFolha(item, numeros?.let { NumerosDoApp.valorDe(item.chave, it) }, numeros != null, item.id == e.selecionado)
                    else -> {}
                }
            }
        }
    }
}

@Composable
private fun TextoNaFolha(c: CaixaDeTexto, selecionado: Boolean) {
    Text(
        c.texto, style = estiloDoTexto, color = Color(c.cor),
        modifier = Modifier.let { if (selecionado) it.border(1.5.dp, Lilas, RoundedCornerShape(4.dp)) else it }.padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
private fun CampoDoTexto(c: CaixaDeTexto, valor: TextFieldValue, aoMudar: (TextFieldValue) -> Unit) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(c.id) { runCatching { foco.requestFocus() } }
    BasicTextField(
        valor, aoMudar,
        textStyle = estiloDoTexto.copy(color = Color(c.cor)),
        cursorBrush = SolidColor(Lilas),
        modifier = Modifier.focusRequester(foco).widthIn(min = 32.dp).testTag("campo-do-rascunho")
            .border(1.5.dp, Lilas.copy(alpha = 0.7f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

/** "Saldo disponível · R$ 1.234,56", com o ícone e a cor de onde o número vem (igual ao PC). */
@Composable
fun CartaoNaFolha(c: CartaoDeNumero, numero: NumeroDoApp?, temDados: Boolean, selecionado: Boolean) {
    val valor = c.valorFixado ?: numero?.valor ?: c.valorNaInsercao
    val cor = numero?.cor ?: TextoSecundario
    val forma = RoundedCornerShape(14.dp)
    Row(
        Modifier.clip(forma).background(Superficies.card).border(if (selecionado) 1.5.dp else 1.dp, if (selecionado) Lilas else cor.copy(alpha = 0.35f), forma)
            .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NkIconeComFundo(numero?.icone ?: IconesDosRascunhos.numero, cor, tamanho = 32.dp)
        Column {
            Text(c.rotulo, style = MaterialTheme.typography.labelMedium, color = TextoSecundario, maxLines = 1)
            Text(Dinheiro.formatar(valor), style = EstiloValor.lista.copy(fontWeight = FontWeight.SemiBold), color = if (valor < 0) RosaDespesa else TextoPrincipal)
            val fixadoEm = c.fixadoEm
            when {
                fixadoEm != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(IconesDosRascunhos.fixar, null, tint = TextoSecundario, modifier = Modifier.size(12.dp))
                    Text(" fixado em ${quandoFixou(fixadoEm)}", style = MaterialTheme.typography.labelSmall, color = TextoSecundario)
                }
                numero == null && temDados -> Text("não está mais no app (valor de quando entrou)", style = MaterialTheme.typography.labelSmall, color = AMARELO)
            }
        }
    }
}

private fun quandoFixou(millis: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM HH:mm"))

// ----------------------------------------------------------------- inserir número

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListaDeNumeros(numeros: List<NumeroDoApp>?, paraTexto: Boolean, aoEscolher: (NumeroDoApp) -> Unit, aoFechar: () -> Unit) {
    var busca by remember { mutableStateOf("") }
    val achados = remember(numeros, busca) { numeros?.let { NumerosDoApp.buscar(it, busca) }.orEmpty() }
    ModalBottomSheet(onDismissRequest = aoFechar, containerColor = Superficies.elevada) {
        Column(Modifier.padding(horizontal = Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
            Text("Inserir número do app", style = MaterialTheme.typography.titleMedium)
            Text(
                if (paraTexto) "Entra como texto na caixa, pronto para uma conta." else "Vira um cartão na folha, que se atualiza quando os dados mudam.",
                style = MaterialTheme.typography.bodySmall, color = TextoSecundario,
            )
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(Superficies.card).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = TextoSecundario, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Espaco.xs))
                Box(Modifier.weight(1f)) {
                    if (busca.isEmpty()) Text("Buscar (ex.: fatura, caixinha)", color = TextoSecundario, style = MaterialTheme.typography.bodyMedium)
                    BasicTextField(
                        busca, { busca = it }, singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextoPrincipal), cursorBrush = SolidColor(Lilas),
                        modifier = Modifier.fillMaxWidth().testTag("busca-de-numeros"),
                    )
                }
            }
            if (numeros == null) Text("Carregando os números…", color = TextoSecundario)
            else if (achados.isEmpty()) Text("Nenhum número com “$busca”.", color = TextoSecundario)
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = Espaco.l)) {
                for (g in NumerosDoApp.grupos) {
                    val doGrupo = achados.filter { it.grupo == g }
                    if (doGrupo.isEmpty()) continue
                    item(key = "g-$g") {
                        Text(g, style = MaterialTheme.typography.labelLarge, color = Lilas, modifier = Modifier.padding(top = Espaco.s, bottom = 2.dp, start = 4.dp))
                    }
                    items(doGrupo, key = { it.chave }) { n ->
                        Row(
                            Modifier.fillMaxWidth().clip(RaioV2.formaIcone).clickable { aoEscolher(n) }.padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            NkIconeComFundo(n.icone, n.cor, tamanho = 32.dp)
                            Text(n.rotulo, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(Dinheiro.formatar(n.valor), style = EstiloValor.pequeno, color = if (n.valor < 0) RosaDespesa else TextoPrincipal)
                        }
                    }
                }
            }
        }
    }
}
