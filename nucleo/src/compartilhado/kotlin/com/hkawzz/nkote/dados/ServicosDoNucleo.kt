package com.hkawzz.nkote.dados

/**
 * v0.11 (ADR 0042): os mesmos repositórios e serviços do `AppContainer` do celular, sem nada
 * do Android. O app de PC lança por aqui (nenhuma regra é reescrita no PC), e os testes da JVM
 * montam os bancos fictícios por aqui.
 */
class ServicosDoNucleo(val banco: NkPayBanco, val relogio: Relogio = RelogioDoSistema) {
    val auditor = Auditor(banco.auditoriaDao(), relogio)
    val contas = ContaRepositorio(banco, auditor, relogio)
    val categorias = CategoriaRepositorio(banco, auditor, relogio)
    val movimentacoes = MovimentacaoRepositorio(banco, auditor, relogio)
    val contasFixas = ContaFixaRepositorio(banco, auditor, relogio)
    val obrigacoes = ObrigacaoRepositorio(banco, auditor, relogio)
    val pagamentos = PagamentoServico(banco, auditor, relogio)
    val compras = CompraServico(banco, auditor, relogio)
    val pagamentosCredito = PagamentoCreditoServico(banco, auditor, relogio)
    val objetivos = ObjetivoServico(banco, auditor, relogio)
    val prepararMes = PrepararMesServico(banco, auditor, relogio)
    val emprestimos = EmprestimoServico(banco, auditor, relogio)
}
