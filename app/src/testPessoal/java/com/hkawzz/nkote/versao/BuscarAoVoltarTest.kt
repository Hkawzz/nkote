package com.hkawzz.nkote.versao

import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** v1.0.0 (item 9, ADR 0061): o app busca logo que volta para a tela, além do ciclo de 1 minuto. */
@RunWith(AndroidJUnit4::class)
class BuscarAoVoltarTest {
    private val dono = object : LifecycleOwner {
        val registro = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registro
    }
    private val escopo = MainScope()
    private val mudancas = MutableStateFlow(0)
    private var buscas = 0
    private fun passar(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @After fun fechar() { escopo.cancel(); SincronizacaoPessoal.buscando.value = 0 }

    @Test
    fun `busca ao abrir, a cada minuto e logo ao voltar`() {
        dono.registro.currentState = Lifecycle.State.CREATED
        escopo.launch { SincronizacaoPessoal.enquantoNaTela(dono, mudancas) { buscas++ } }
        passar(5_000)
        assertEquals("fora da tela, nada", 0, buscas)
        dono.registro.currentState = Lifecycle.State.STARTED
        passar(10); assertEquals("ao abrir", 1, buscas)
        passar(59_000); assertEquals(1, buscas)
        passar(2_000); assertEquals("o minuto", 2, buscas)
        dono.registro.currentState = Lifecycle.State.CREATED
        passar(300_000); assertEquals("em segundo plano, nada", 2, buscas)
        dono.registro.currentState = Lifecycle.State.STARTED
        passar(10); assertEquals("logo ao voltar, sem esperar o minuto", 3, buscas)
        mudancas.value = 1
        passar(2_100); assertEquals("2 s depois de um lançamento", 4, buscas)
    }

    @Test
    fun `o aviso de busca volta a zero mesmo com erro`() = runBlocking<Unit>(Dispatchers.Unconfined) {
        SincronizacaoPessoal.comAviso { assertEquals(1, SincronizacaoPessoal.buscando.value) }
        assertEquals(0, SincronizacaoPessoal.buscando.value)
        runCatching { SincronizacaoPessoal.comAviso { error("a pasta sumiu") } }
        runCatching { SincronizacaoPessoal.comAviso { throw CancellationException("saiu do app") } }
        assertEquals(0, SincronizacaoPessoal.buscando.value)
    }
}
