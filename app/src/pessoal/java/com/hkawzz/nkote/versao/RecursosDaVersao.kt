package com.hkawzz.nkote.versao

import android.content.ClipData
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.hkawzz.nkote.dados.EdicaoPreRegistro
import com.hkawzz.nkote.dados.PreRegistroEntidade
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dominio.BancoNotificacao
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.NotificacoesBancos
import com.hkawzz.nkote.dominio.TipoMovimentacao
import com.hkawzz.nkote.ui.Formatos
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.Rotas
import com.hkawzz.nkote.ui.componentes.CampoData
import com.hkawzz.nkote.ui.componentes.CampoDinheiro
import com.hkawzz.nkote.ui.componentes.CampoEscolha
import com.hkawzz.nkote.ui.componentes.EscolhaSegmentada
import com.hkawzz.nkote.ui.componentes.NkBotaoPrimario
import com.hkawzz.nkote.ui.componentes.NkBotaoSecundario
import com.hkawzz.nkote.ui.componentes.NkCabecalhoSecao
import com.hkawzz.nkote.ui.componentes.NkCampo
import com.hkawzz.nkote.ui.componentes.NkCard
import com.hkawzz.nkote.ui.componentes.NkDivisor
import com.hkawzz.nkote.ui.componentes.NkListItem
import com.hkawzz.nkote.ui.componentes.NkValor
import com.hkawzz.nkote.ui.componentes.Opcao
import com.hkawzz.nkote.ui.componentes.Subtela
import com.hkawzz.nkote.ui.theme.Espaco
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * v0.9 (item 10, ADR 0037): versão PESSOAL. O sino dos pré-registros (na Início), as telas de
 * aprovação e Mais → Notificações dos bancos. O serviço que lê as notificações é o
 * LeitorDeNotificacoes, declarado só no manifesto desta versão.
 */
object RecursosDaVersao {
    const val LE_NOTIFICACOES = true
    const val ROTA_SINO = "pre-registros"
    private const val ROTA_EDITAR = "pre-registro/{id}"
    private const val ROTA_CONFIG = "mais/notificacoes-bancos"
    private const val ROTA_NAO_RECONHECIDAS = "mais/nao-reconhecidas"

    val itensMais: List<Pair<String, String>> = listOf(ROTA_CONFIG to "Notificações dos bancos")

    /** O sino, com o número de pendentes. */
    @Composable
    fun Sino(aoAbrir: () -> Unit) {
        val pendentes by LocalContainer.current.notificacoes.observarPendentes().collectAsState(initial = emptyList())
        IconButton(onClick = aoAbrir) {
            BadgedBox(badge = { if (pendentes.isNotEmpty()) Badge { Text("${pendentes.size}") } }) {
                Icon(Icons.Rounded.Notifications, contentDescription = "Pré-registros (${pendentes.size})")
            }
        }
    }

    /** v0.11 (ADR 0043): Mais → Backup → "Sincronizar com o PC" (substitui a cópia para o PC da v0.10). */
    @Composable
    fun SecaoComputador() = SecaoSincronizacaoPessoal()

    /** v0.11 (ADR 0043): sincroniza ao abrir, ao ir para segundo plano e a cada 15 min. */
    fun aoIniciarApp(app: android.app.Application) = SincronizacaoPessoal.iniciar(app)

    fun registrarRotas(construtor: NavGraphBuilder, nav: NavHostController) = with(construtor) {
        composable(ROTA_SINO) { PreRegistrosTela(aoVoltar = { nav.popBackStack() }, aoEditar = { nav.navigate("pre-registro/$it") }) }
        composable(ROTA_EDITAR, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
            PreRegistroTela(e.arguments?.getString("id").orEmpty(), aoVoltar = { nav.popBackStack() })
        }
        composable(ROTA_CONFIG) { NotificacoesBancosTela(aoVoltar = { nav.popBackStack() }, aoNaoReconhecidas = { nav.navigate(ROTA_NAO_RECONHECIDAS) }) }
        composable(ROTA_NAO_RECONHECIDAS) {
            NaoReconhecidasTela(aoVoltar = { nav.popBackStack() }, aoLancar = { valor -> nav.navigate(Rotas.movimentacaoForm(valor = valor)) })
        }
    }
}

private val horario = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
private fun quando(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(horario)

private fun rotuloDoTipo(p: PreRegistroEntidade) = when (p.tipoSugerido) {
    TipoMovimentacao.ENTRADA.name -> "Entrada"
    TipoMovimentacao.DESPESA.name -> "Despesa"
    else -> "Transferência"
}

private fun rotuloDoBanco(b: String) = runCatching { BancoNotificacao.valueOf(b).rotulo }.getOrDefault(b)

/** O sino: os pré-registros pendentes, do mais recente para o mais antigo. */
@Composable
fun PreRegistrosTela(aoVoltar: () -> Unit, aoEditar: (String) -> Unit) {
    val container = LocalContainer.current
    val pendentes by container.notificacoes.observarPendentes().collectAsState(initial = emptyList())
    val visao by container.visao.collectAsState()
    val escopo = rememberCoroutineScope()
    var mensagem by remember { mutableStateOf<String?>(null) }
    /** "Já lançado?": os candidatos de cada pré-registro, abertos na própria tela (sem diálogo). */
    val jaLancados = remember { mutableStateMapOf<String, List<Movimentacao>>() }

    Subtela(titulo = "Pré-registros", aoVoltar = aoVoltar) { modifier ->
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = Espaco.xs), verticalArrangement = Arrangement.spacedBy(Espaco.s)) {
            Text(
                "Vindos das notificações dos bancos. Nada muda no saldo até você aprovar.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Espaco.l),
            )
            mensagem?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = Espaco.l)) }
            if (pendentes.isEmpty()) Text("Nenhum pré-registro pendente.", modifier = Modifier.padding(Espaco.l))
            for (p in pendentes) {
                NkCard {
                    Column(Modifier.padding(Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xxs)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.descricao, style = MaterialTheme.typography.titleSmall)
                                val contas = listOfNotNull(p.contaOrigemId, p.contaDestinoId).mapNotNull { visao?.conta(it)?.nome }.joinToString(" → ")
                                Text(
                                    "${rotuloDoTipo(p)} · ${rotuloDoBanco(p.banco)}${p.bancoPar?.let { " + " + rotuloDoBanco(it) } ?: ""} · ${quando(p.quando)}" +
                                        (if (contas.isNotEmpty()) " · $contas" else ""),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            NkValor(p.valorCentavos)
                        }
                        val candidatos = jaLancados[p.id]
                        if (candidatos == null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.xs)) {
                                TextButton(onClick = {
                                    escopo.launch {
                                        val ja = container.notificacoes.possiveisLancados(p.id)
                                        if (ja.isNotEmpty()) { jaLancados[p.id] = ja; return@launch }
                                        when (val r = container.notificacoes.aprovar(p.id)) {
                                            is Resultado.Sucesso -> mensagem = null
                                            is Resultado.Falha -> { mensagem = r.mensagem; aoEditar(p.id) }
                                        }
                                    }
                                }) { Text("Aprovar") }
                                TextButton(onClick = { aoEditar(p.id) }) { Text("Editar") }
                                TextButton(onClick = { escopo.launch { container.notificacoes.ignorar(p.id) } }) { Text("Ignorar") }
                            }
                        } else {
                            Text("Já lançado? Há lançamento parecido:", style = MaterialTheme.typography.labelLarge)
                            for (m in candidatos) {
                                NkListItem(
                                    titulo = m.descricao.ifBlank { "Sem descrição" },
                                    subtitulo = "${Formatos.data(m.data)} · ${visao?.conta(m.contaId)?.nome.orEmpty()}",
                                    fim = { TextButton(onClick = { escopo.launch { container.notificacoes.conciliar(p.id, m.id); jaLancados.remove(p.id) } }) { Text("É este") } },
                                )
                            }
                            TextButton(onClick = {
                                escopo.launch {
                                    jaLancados.remove(p.id)
                                    (container.notificacoes.aprovar(p.id) as? Resultado.Falha)?.let { mensagem = it.mensagem; aoEditar(p.id) }
                                }
                            }) { Text("Criar mesmo assim") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(Espaco.l))
        }
    }
}

/** Editar um pré-registro antes de aprovar: tipo, contas, categoria, descrição, valor e data. */
@Composable
fun PreRegistroTela(id: String, aoVoltar: () -> Unit) {
    val container = LocalContainer.current
    val visao by container.visao.collectAsState()
    val pendentes by container.notificacoes.observarPendentes().collectAsState(initial = null)
    val escopo = rememberCoroutineScope()
    var edicao by remember { mutableStateOf<EdicaoPreRegistro?>(null) }
    var valorTexto by remember { mutableStateOf("0,00") }
    var erro by remember { mutableStateOf<String?>(null) }
    val p = pendentes?.firstOrNull { it.id == id }
    LaunchedEffect(p?.id) { if (p != null && edicao == null) { edicao = container.notificacoes.sugestao(p); valorTexto = Dinheiro.formatarSemSimbolo(p.valorCentavos) } }

    Subtela(titulo = "Pré-registro", aoVoltar = aoVoltar) { modifier ->
        val v = visao ?: return@Subtela
        val e = edicao ?: return@Subtela
        val contas = v.contas.filter { it.ehMeioDePagamento && !it.arquivada || it.natureza == Natureza.CARTAO && !it.arquivada }
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Espaco.l, vertical = Espaco.xs), verticalArrangement = Arrangement.spacedBy(Espaco.s)) {
            EscolhaSegmentada(
                listOf(Opcao(TipoMovimentacao.ENTRADA, "Entrada"), Opcao(TipoMovimentacao.DESPESA, "Despesa"), Opcao(TipoMovimentacao.TRANSFERENCIA, "Transferência")),
                e.tipo, { edicao = e.copy(tipo = it) },
            )
            CampoEscolha(if (e.tipo == TipoMovimentacao.TRANSFERENCIA) "De" else "Conta", contas.map { Opcao<String?>(it.id, it.nome) }, e.contaOrigemId, { edicao = e.copy(contaOrigemId = it) })
            if (e.tipo == TipoMovimentacao.TRANSFERENCIA) {
                CampoEscolha("Para", v.contas.filter { it.ehMeioDePagamento && !it.arquivada }.map { Opcao<String?>(it.id, it.nome) }, e.contaDestinoId, { edicao = e.copy(contaDestinoId = it) })
            } else {
                CampoEscolha(
                    "Categoria", listOf(Opcao<String?>(null, "Sem categoria")) + v.categorias.filter { !it.arquivada }.map { Opcao<String?>(it.id, it.nome) },
                    e.categoriaId, { edicao = e.copy(categoriaId = it) }, textoVazio = "Sem categoria",
                )
            }
            NkCampo("Descrição", e.descricao, { edicao = e.copy(descricao = it) })
            CampoDinheiro("Valor", valorTexto, { valorTexto = it })
            CampoData("Data", e.data, { edicao = e.copy(data = it) })
            erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            NkBotaoPrimario("Salvar e aprovar", {
                val final = e.copy(valor = Dinheiro.ler(valorTexto) ?: 0)
                escopo.launch {
                    container.notificacoes.editar(id, final)
                    when (val r = container.notificacoes.aprovar(id, final)) {
                        is Resultado.Sucesso -> aoVoltar()
                        is Resultado.Falha -> erro = r.mensagem
                    }
                }
            })
            NkBotaoSecundario("Salvar sem aprovar", {
                escopo.launch {
                    when (val r = container.notificacoes.editar(id, e.copy(valor = Dinheiro.ler(valorTexto) ?: 0))) {
                        is Resultado.Sucesso -> aoVoltar()
                        is Resultado.Falha -> erro = r.mensagem
                    }
                }
            })
            Spacer(Modifier.height(Espaco.l))
        }
    }
}

/** Mais → Notificações dos bancos: ativação, bateria, bancos, contas ligadas, titular e pacotes. */
@Composable
fun NotificacoesBancosTela(aoVoltar: () -> Unit, aoNaoReconhecidas: () -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val visao by container.visao.collectAsState()
    val config by container.notificacoes.observarConfiguracao().collectAsState(initial = null)
    val bancos by container.notificacoes.observarBancos().collectAsState(initial = emptyList())
    val naoReconhecidas by container.notificacoes.observarNaoReconhecidas().collectAsState(initial = emptyList())
    val escopo = rememberCoroutineScope()
    var titular by remember(config) { mutableStateOf(config?.titular.orEmpty()) }

    Subtela(titulo = "Notificações dos bancos", aoVoltar = aoVoltar) { modifier ->
        val v = visao ?: return@Subtela
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Espaco.l, vertical = Espaco.xs), verticalArrangement = Arrangement.spacedBy(Espaco.s)) {
            Text(
                "O NKote lê apenas as notificações do Mercado Pago e do Bradesco e transforma cada dinheiro que entra ou sai num pré-registro no sino (Início). " +
                    "Tudo fica no celular: nada é enviado para lugar nenhum. Nada muda no saldo até você aprovar. Dá para desligar a qualquer momento.",
                style = MaterialTheme.typography.bodySmall,
            )
            NkBotaoSecundario("Abrir “Acesso a notificações”", { runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } })
            Text("Em celulares Samsung, libere o NKote da economia de bateria para as notificações chegarem: Configurações → Aplicativos → NKote → Bateria → Sem restrições.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }) { Text("Abrir otimização de bateria") }

            NkCampo("Seu nome como aparece nos bancos", titular, { titular = it }, ajuda = "Usado para reconhecer Pix para você mesmo (vira transferência).")
            NkBotaoSecundario("Salvar nome", { escopo.launch { container.notificacoes.salvarTitular(titular) } })

            val proprias = v.contas.filter { it.natureza == Natureza.PROPRIO && !it.arquivada }
            val cartoes = v.contas.filter { it.natureza == Natureza.CARTAO && !it.arquivada }
            for (b in BancoNotificacao.entries) {
                val atual = bancos.firstOrNull { it.banco == b.name }
                var pacotes by remember(atual) { mutableStateOf(atual?.pacotes.orEmpty()) }
                NkCabecalhoSecao(b.rotulo)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ler as notificações do ${b.rotulo}", modifier = Modifier.weight(1f))
                    Switch(checked = atual?.ativo == true, onCheckedChange = { liga -> escopo.launch { container.notificacoes.salvarBanco(b, liga, atual?.contaId, atual?.cartaoId, atual?.pacotes) } })
                }
                CampoEscolha(
                    "Conta do NKote", listOf(Opcao<String?>(null, "Escolher")) + proprias.map { Opcao<String?>(it.id, it.nome) }, atual?.contaId,
                    { c -> escopo.launch { container.notificacoes.salvarBanco(b, atual?.ativo == true, c, atual?.cartaoId, atual?.pacotes) } }, textoVazio = "Escolher",
                )
                CampoEscolha(
                    "Cartão deste banco (opcional)", listOf(Opcao<String?>(null, "Nenhum")) + cartoes.map { Opcao<String?>(it.id, it.nome) }, atual?.cartaoId,
                    { c -> escopo.launch { container.notificacoes.salvarBanco(b, atual?.ativo == true, atual?.contaId, c, atual?.pacotes) } }, textoVazio = "Nenhum",
                )
                NkCampo("Pacote do app (avançado)", pacotes, { pacotes = it }, ajuda = "Vazio = o oficial (${b.pacotesPadrao.joinToString()}). Mude só se o do seu celular for outro.")
                TextButton(onClick = { escopo.launch { container.notificacoes.salvarBanco(b, atual?.ativo == true, atual?.contaId, atual?.cartaoId, pacotes) } }) { Text("Salvar pacote") }
            }
            NkDivisor()
            NkBotaoSecundario("Não reconhecidas (${naoReconhecidas.size})", aoNaoReconhecidas)
            Spacer(Modifier.height(Espaco.l))
        }
    }
}

/** Notificações de banco que não casaram com nenhum modelo: ver, apagar, copiar, compartilhar e lançar. */
@Composable
fun NaoReconhecidasTela(aoVoltar: () -> Unit, aoLancar: (Long?) -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val lista by container.notificacoes.observarNaoReconhecidas().collectAsState(initial = emptyList())
    val escopo = rememberCoroutineScope()
    Subtela(titulo = "Não reconhecidas", aoVoltar = aoVoltar) { modifier ->
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = Espaco.xs), verticalArrangement = Arrangement.spacedBy(Espaco.s)) {
            Text(
                "Avisos dos bancos que o NKote ainda não sabe ler. Não mexem no saldo e não vão no backup. Ficam as últimas 200, por até 30 dias. " +
                    "Copie e mande os textos ao analista para virarem modelos novos.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Espaco.l),
            )
            if (lista.isEmpty()) Text("Nenhuma por enquanto.", modifier = Modifier.padding(Espaco.l))
            for (n in lista) {
                val textoCompleto = "${n.titulo}\n${n.texto}"
                NkCard {
                    Column(Modifier.padding(Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xxs)) {
                        Text(n.titulo, style = MaterialTheme.typography.titleSmall)
                        Text(n.texto, style = MaterialTheme.typography.bodyMedium)
                        Text("${quando(n.quando)} · ${n.pacote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row {
                            TextButton(onClick = {
                                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("Notificação", textoCompleto))
                            }) { Text("Copiar") }
                            TextButton(onClick = {
                                runCatching {
                                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, textoCompleto), "Compartilhar"))
                                }
                            }) { Text("Compartilhar") }
                            TextButton(onClick = { escopo.launch { container.notificacoes.apagarNaoReconhecida(n.id) } }) { Text("Apagar") }
                        }
                        TextButton(onClick = { aoLancar(NotificacoesBancos.primeiroValor(textoCompleto)) }) { Text("Lançar a partir desta") }
                    }
                }
            }
            Spacer(Modifier.height(Espaco.l))
        }
    }
}
