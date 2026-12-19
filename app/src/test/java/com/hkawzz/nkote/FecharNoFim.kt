package com.hkawzz.nkote

import com.hkawzz.nkote.dados.NkPayBanco
import kotlinx.coroutines.runBlocking
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * v1.0.0 (item 10): fecha containers e bancos do teste **depois** de a tela sair.
 *
 * Um `@After fun fechar() = banco.close()` roda antes de a regra do Compose desmontar a tela,
 * e uma tela que ainda lê o banco (a Início lê a configuração do backup) recebia
 * "connection is closed". Declare esta regra por fora da regra do Compose:
 *
 * ```
 * @get:Rule(order = 0) val fim = FecharNoFim()
 * @get:Rule(order = 1) val regra = createComposeRule()
 * ```
 *
 * O container para as visões antes de fechar o banco ([AppContainer.fechar]). Fecha na ordem
 * inversa da que foi registrado.
 */
class FecharNoFim : TestRule {
    private val acoes = mutableListOf<suspend () -> Unit>()

    fun container(c: AppContainer): AppContainer = c.also { acoes += { it.fechar() } }
    fun banco(b: NkPayBanco): NkPayBanco = b.also { acoes += { it.close() } }
    fun depois(acao: suspend () -> Unit) { acoes += acao }

    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            try {
                base.evaluate()
            } finally {
                runBlocking { acoes.asReversed().forEach { runCatching { it() } } }
                acoes.clear()
            }
        }
    }
}
