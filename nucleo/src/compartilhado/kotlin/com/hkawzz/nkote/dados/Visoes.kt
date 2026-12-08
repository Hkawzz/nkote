package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.VisaoAPagar
import com.hkawzz.nkote.dominio.VisaoCredito
import com.hkawzz.nkote.dominio.VisaoEmprestimos
import com.hkawzz.nkote.dominio.VisaoFinanceira
import com.hkawzz.nkote.dominio.VisaoObjetivos
import kotlinx.coroutines.flow.first

/**
 * v0.10 (ADR 0039): todas as "fotos" do banco de uma vez, montadas com as MESMAS consultas
 * que o app Android observa (AppContainer). É o que o app de PC mostra, e o que os testes de
 * paridade comparam entre Android e JVM.
 */
data class Visoes(
    val financeira: VisaoFinanceira,
    val aPagar: VisaoAPagar,
    val credito: VisaoCredito,
    val emprestimos: VisaoEmprestimos,
)

/** Lê o banco uma vez e monta as visões (nada é gravado). */
suspend fun NkPayBanco.carregarVisoes(relogio: Relogio): Visoes {
    val auditor = Auditor(auditoriaDao(), relogio)
    val contas = ContaRepositorio(this, auditor, relogio).observar().first()
    val categorias = CategoriaRepositorio(this, auditor, relogio).observar().first()
    val movs = MovimentacaoRepositorio(this, auditor, relogio).observar().first()
    val objetivos = objetivoDao().observarValidos().first().map { it.paraDominio() }
    val reservas = movimentoReservaDao().observarValidos().first().map { it.paraDominio() }
    val partes = parteCaixinhaDao().observarValidas().first().map { it.paraDominio() }
    val financeira = VisaoFinanceira(contas, categorias, movs, VisaoObjetivos(objetivos, reservas, contas, movs, partes))
    val aPagar = VisaoAPagar(
        ContaFixaRepositorio(this, auditor, relogio).observar().first(),
        ObrigacaoRepositorio(this, auditor, relogio).observar().first(),
        pagamentoDao().observarValidos().first().map { it.paraDominio() },
        ajusteObrigacaoDao().observarValidos().first().map { it.paraDominio() },
        pendenciaLevadaDao().observarValidas().first().map { it.paraDominio() },
    )
    val credito = VisaoCredito(
        contas, movs, aPagar.obrigacoes.filter { it.ehParcela }, aPagar.pagamentos, aPagar.ajustes,
        pagamentoFaturaDao().observarValidos().first().map { it.paraDominio() },
        compraDao().observarValidas().first().map { it.paraDominio() },
    )
    val emprestimos = VisaoEmprestimos(contas, movs, emprestimoDao().observarValidos().first().map { it.paraDominio() }, aPagar.obrigacoes, aPagar.pagamentos, aPagar.ajustes)
    return Visoes(financeira, aPagar, credito, emprestimos)
}
