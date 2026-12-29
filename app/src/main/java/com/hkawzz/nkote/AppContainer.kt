package com.hkawzz.nkote

import android.app.Application
import android.content.Context
import com.hkawzz.nkote.dados.BackupServico
import com.hkawzz.nkote.dados.ContaFixaRepositorio
import com.hkawzz.nkote.dados.ObrigacaoRepositorio
import com.hkawzz.nkote.dados.paraDominio
import com.hkawzz.nkote.dominio.VisaoAPagar
import kotlinx.coroutines.flow.map
import com.hkawzz.nkote.dados.RegistroDeBackup
import com.hkawzz.nkote.dados.RegistroDeBackupEmMemoria
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import com.hkawzz.nkote.dados.AuditoriaRepositorio
import com.hkawzz.nkote.dados.Auditor
import com.hkawzz.nkote.dados.CategoriaRepositorio
import com.hkawzz.nkote.dados.ContaRepositorio
import com.hkawzz.nkote.dados.MovimentacaoRepositorio
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.criar
import com.hkawzz.nkote.dados.Relogio
import com.hkawzz.nkote.dados.RelogioDoSistema
import com.hkawzz.nkote.dominio.VisaoFinanceira
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Injeção de dependência manual: este objeto cria os repositórios UMA vez
 * e os entrega para quem precisar. Sem Hilt/Dagger (docs/decisoes/0001-stack.md).
 */
class AppContainer(
    val banco: NkPayBanco,
    val relogio: Relogio = RelogioDoSistema,
    private val escopo: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    pastaCopias: File = File(System.getProperty("java.io.tmpdir"), "nkpay-copias"),
    registroBackup: RegistroDeBackup = RegistroDeBackupEmMemoria(),
    /** v0.8: avisos de uma vez só (ex.: a mensagem da conversão V3). Não é dado financeiro. */
    val avisos: AvisosDoApp = AvisosEmMemoria(),
    /** v0.13 (item 8, ADR 0053): a pasta dos rascunhos. null = uma pasta temporária (testes e simulação). */
    private val pastaDosRascunhos: File? = null,
) {
    /** Muda quando um rascunho volta fora da tela (o "Desfazer" de excluir), para a lista se redesenhar. */
    val rascunhosMudaram = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** v0.13 (item 8, ADR 0053): os rascunhos, no mesmo formato do PC. Fora do banco; vão dentro do backup. */
    val rascunhos: com.hkawzz.nkote.rascunhos.ArquivosDeRascunho by lazy {
        com.hkawzz.nkote.rascunhos.ArquivosDeRascunho(pastaDosRascunhos ?: java.nio.file.Files.createTempDirectory("nkote-rascunhos").toFile())
    }

    /**
     * Se o banco for fechado com uma leitura em andamento (acontece nos testes, que fecham o
     * banco ao terminar), a visão mantém o último valor e para de ler, em vez de derrubar o
     * processo. v1.0.0 (item 10): com o banco já fechado, qualquer erro da leitura é engolido
     * (o SQLite fechado lança tipos diferentes conforme o momento); antes só o
     * IllegalStateException era, e os outros escapavam e derrubavam o teste seguinte, que
     * nada tinha a ver. Com o banco aberto, qualquer erro que não seja esse continua sendo lançado.
     */
    private fun semBanco(e: Throwable) {
        if (e !is IllegalStateException && banco.isOpen) throw e
    }

    /**
     * v1.0.0 (item 10): para as visões e só depois fecha o banco. Nenhuma consulta fica viva
     * para ler (ou reabrir) um banco fechado. Os testes usam isto no lugar de `banco.close()`.
     */
    suspend fun fechar() {
        escopo.coroutineContext[kotlinx.coroutines.Job]?.cancelAndJoin()
        banco.close()
    }

    private val auditor = Auditor(banco.auditoriaDao(), relogio)

    val contas = ContaRepositorio(banco, auditor, relogio)
    val categorias = CategoriaRepositorio(banco, auditor, relogio)
    val movimentacoes = MovimentacaoRepositorio(banco, auditor, relogio)
    val auditoria = AuditoriaRepositorio(banco)
    /** v0.9 (item 10, ADR 0037): pré-registros das notificações dos bancos (usados só na versão pessoal). */
    val notificacoes = com.hkawzz.nkote.dados.NotificacoesServico(banco, auditor, relogio, movimentacoes)
    // v0.8 (V3): restaurar um backup da v0.7 dá caixinhas zeradas aos objetivos antigos.
    val backup = BackupServico(
        banco, relogio, BuildConfig.VERSION_NAME, pastaCopias, registroBackup,
        aposRestaurar = { objetivos.converterObjetivosAntigos() },
        rascunhosParaBackup = { rascunhos.paraBackup() },
    )

    /**
     * Contas + categorias + movimentações, sempre atualizadas. Qualquer alteração no
     * banco gera uma visão nova, e todas as telas que a observam se redesenham.
     * É `null` até a primeira leitura do banco terminar.
     */
    val visao: StateFlow<VisaoFinanceira?> =
        combine(
            contas.observar(), categorias.observar(), movimentacoes.observar(),
            // v0.7: objetivos e movimentos de reserva (o Guardado do Saldo disponível).
            banco.objetivoDao().observarValidos().map { l -> l.map { it.paraDominio() } },
            // v0.9 (item 7): movimentos de reserva da v0.7 e as partes das caixinhas.
            combine(
                banco.movimentoReservaDao().observarValidos().map { l -> l.map { it.paraDominio() } },
                banco.parteCaixinhaDao().observarValidas().map { l -> l.map { it.paraDominio() } },
            ) { mov, partes -> mov to partes },
        ) { c, cat, m, obj, (mov, partes) ->
            // v0.8: as caixinhas vêm das contas; os movimentos de reserva da v0.7 ficam só para leitura.
            VisaoFinanceira(c, cat, m, com.hkawzz.nkote.dominio.VisaoObjetivos(obj, mov, c, m, partes))
        }.catch { semBanco(it) }.stateIn(escopo, SharingStarted.Eagerly, null)

    // --- Contas a pagar (v0.3) ---
    val contasFixas = ContaFixaRepositorio(banco, auditor, relogio)
    val obrigacoes = ObrigacaoRepositorio(banco, auditor, relogio)
    val pagamentos = com.hkawzz.nkote.dados.PagamentoServico(banco, auditor, relogio)

    /** Contas fixas + obrigações + pagamentos e ajustes válidos, sempre atualizados. */
    val visaoAPagar: StateFlow<VisaoAPagar?> =
        combine(
            contasFixas.observar(),
            obrigacoes.observar(),
            banco.pagamentoDao().observarValidos().map { l -> l.map { it.paraDominio() } },
            banco.ajusteObrigacaoDao().observarValidos().map { l -> l.map { it.paraDominio() } },
            banco.pendenciaLevadaDao().observarValidas().map { l -> l.map { it.paraDominio() } },
        ) { f, o, p, a, l -> VisaoAPagar(f, o, p, a, l) }
            .catch { semBanco(it) }.stateIn(escopo, SharingStarted.Eagerly, null)

    // --- Cartões e crediários (v0.4) ---
    val compras = com.hkawzz.nkote.dados.CompraServico(banco, auditor, relogio)
    val pagamentosCredito = com.hkawzz.nkote.dados.PagamentoCreditoServico(banco, auditor, relogio)
    /** v0.8 (V2): backup automático (a regra; o WorkManager fica no pacote backup). */
    val backupAutomatico = com.hkawzz.nkote.dados.BackupAutomaticoServico(banco, relogio, backup)

    /** v0.7: objetivos e reservas (regra 6F). */
    val objetivos = com.hkawzz.nkote.dados.ObjetivoServico(banco, auditor, relogio)
    /** v0.6: Preparar próximo mês (regra 7.6). */
    val prepararMes = com.hkawzz.nkote.dados.PrepararMesServico(banco, auditor, relogio)

    // --- Empréstimos (v0.5) ---
    val emprestimos = com.hkawzz.nkote.dados.EmprestimoServico(banco, auditor, relogio)
    /** v0.13 (item 7, ADR 0052): a última ação que pode ser desfeita (a barra "Desfazer"). */
    val desfazer = com.hkawzz.nkote.ui.Desfazedor()

    /** Contas, movimentações, empréstimos, parcelas, pagamentos e ajustes, sempre atualizados. */
    val visaoEmprestimos: StateFlow<com.hkawzz.nkote.dominio.VisaoEmprestimos?> =
        combine(visao, visaoAPagar, banco.emprestimoDao().observarValidos().map { l -> l.map { it.paraDominio() } }) { v, a, e ->
            if (v == null || a == null) null
            else com.hkawzz.nkote.dominio.VisaoEmprestimos(v.contas, v.movimentacoes, e, a.obrigacoes, a.pagamentos, a.ajustes)
        }.catch { semBanco(it) }.stateIn(escopo, SharingStarted.Eagerly, null)

    /** Último filtro das Análises: só na memória, enquanto o app estiver aberto (nada é gravado). */
    val filtroAnalises = MutableStateFlow(com.hkawzz.nkote.dominio.FiltroPeriodo.MES_ATUAL)

    /** Contas, movimentações, parcelas, pagamentos, ajustes, abatimentos gerais e compras, sempre atualizados. */
    val visaoCredito: StateFlow<com.hkawzz.nkote.dominio.VisaoCredito?> =
        combine(
            combine(visao, visaoAPagar) { v, a -> v to a },
            banco.pagamentoFaturaDao().observarValidos().map { l -> l.map { it.paraDominio() } },
            banco.compraDao().observarValidas().map { l -> l.map { it.paraDominio() } },
        ) { (v, a), gerais, compras ->
            if (v == null || a == null) null
            else com.hkawzz.nkote.dominio.VisaoCredito(v.contas, v.movimentacoes, a.obrigacoes.filter { it.ehParcela }, a.pagamentos, a.ajustes, gerais, compras)
        }.catch { semBanco(it) }.stateIn(escopo, SharingStarted.Eagerly, null)
}

/** Guarda a data do último backup exportado nas preferências do app (não é dado financeiro). */
class RegistroDeBackupNasPreferencias(context: Context) : RegistroDeBackup {
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    override val ultimo = MutableStateFlow(prefs.getLong("ultimo", 0L).takeIf { it > 0 })
    override fun marcar(quando: Long) {
        prefs.edit().putLong("ultimo", quando).apply()
        ultimo.value = quando
    }
}

/** v0.8: avisos que aparecem uma vez só (guardados nas preferências; não é dado financeiro). */
interface AvisosDoApp {
    val conversaoV3Vista: kotlinx.coroutines.flow.StateFlow<Boolean>
    fun marcarConversaoV3Vista()
}

class AvisosEmMemoria(inicial: Boolean = false) : AvisosDoApp {
    override val conversaoV3Vista = MutableStateFlow(inicial)
    override fun marcarConversaoV3Vista() { conversaoV3Vista.value = true }
}

class AvisosNasPreferencias(context: Context) : AvisosDoApp {
    private val prefs = context.getSharedPreferences("avisos", Context.MODE_PRIVATE)
    override val conversaoV3Vista = MutableStateFlow(prefs.getBoolean("conversao_v3", false))
    override fun marcarConversaoV3Vista() {
        prefs.edit().putBoolean("conversao_v3", true).apply()
        conversaoV3Vista.value = true
    }
}

class NkPayAplicacao : Application() {
    lateinit var container: AppContainer
        private set
    /** v0.13 (item 5, ADR 0050): o modo simulação (o [container] continua sendo o app de verdade). */
    lateinit var simulacoes: com.hkawzz.nkote.simulacao.Simulacoes
        private set

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(
            banco = NkPayBanco.criar(this),
            // v0.11 (ADR 0043): o relógio nunca volta (max(agora, maior atualizadoEm visto + 1)).
            relogio = com.hkawzz.nkote.dados.RelogioDaSincronizacao(RelogioDoSistema),
            pastaCopias = File(filesDir, "copias-de-seguranca"),
            registroBackup = RegistroDeBackupNasPreferencias(this),
            avisos = AvisosNasPreferencias(this),
            pastaDosRascunhos = File(filesDir, "rascunhos"),
        )
        simulacoes = com.hkawzz.nkote.simulacao.Simulacoes(this, container)
        // Uma simulação que ficou aberta volta antes da primeira tela (nunca se mostra o app real por engano).
        runCatching { simulacoes.abrirSeExistir() }
        // v0.10 (ADR 0040): só na versão pessoal, a cópia para o PC ao ir para segundo plano.
        com.hkawzz.nkote.versao.RecursosDaVersao.aoIniciarApp(this)
        // Primeira abertura: cria as categorias sugeridas (só age se faltarem).
        // v0.4: categorias que vieram da v0.3 sem ícone recebem a aparência sugerida (auditada).
        escopo.launch {
            (container.relogio as com.hkawzz.nkote.dados.RelogioDaSincronizacao).viu(container.banco.sincronizacaoDao().maiorAtualizadoEm() ?: 0)
            container.categorias.garantirCategoriasIniciais()
            container.categorias.aplicarAparenciaSugerida()
            container.categorias.garantirJurosRecebidos() // v0.5
            container.objetivos.converterObjetivosAntigos() // v0.8 (V3): caixinhas zeradas, nenhum saldo muda
            // v0.8 (V2): mantém a série automática agendada, se a pasta já foi escolhida.
            container.backupAutomatico.atual().takeIf { it.pastaUri != null }?.let {
                com.hkawzz.nkote.backup.AgendadorDeBackup.agendar(this@NkPayAplicacao, it.frequencia)
            }
        }
    }
}
