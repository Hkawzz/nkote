package com.hkawzz.nkote.ui.novidades

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hkawzz.nkote.ui.componentes.NkIconeComFundo
import com.hkawzz.nkote.ui.icones.IconesNk
import com.hkawzz.nkote.ui.theme.Espaco
import com.hkawzz.nkote.ui.theme.Fundo
import com.hkawzz.nkote.ui.theme.LocalAnimacoesReduzidas
import com.hkawzz.nkote.ui.theme.Lilas
import com.hkawzz.nkote.ui.theme.Movimento
import com.hkawzz.nkote.ui.theme.RaioV2
import com.hkawzz.nkote.ui.theme.Superficies
import com.hkawzz.nkote.ui.theme.TextoSecundario
import com.hkawzz.nkote.novidades.Novidades
import kotlinx.coroutines.launch

// v0.13 (item 10, ADR 0055): as telas de boas-vindas (primeiro uso) e a folha de Novidades.

private data class PaginaDoPrimeiroUso(val icone: ImageVector, val titulo: String, val texto: String)

private val paginas = listOf(
    PaginaDoPrimeiroUso(
        IconesNk.de("carteira"), "Seu dinheiro, do seu jeito",
        "O NKote organiza contas, gastos e o que você tem para pagar. Funciona sem internet e sem login: tudo fica só neste celular.",
    ),
    PaginaDoPrimeiroUso(
        IconesNk.de("banco"), "Comece pelas contas",
        "Cadastre onde o seu dinheiro está: banco, carteira, vale-refeição. O Início mostra o saldo disponível, o que dá para gastar sem mexer no que você guardou.",
    ),
    PaginaDoPrimeiroUso(
        IconesNk.de("recibo"), "Contas, cartões e caixinhas",
        "Em A pagar ficam as contas do mês. Em Mais, os cartões, crediários e empréstimos. As caixinhas separam dinheiro para os seus objetivos.",
    ),
    PaginaDoPrimeiroUso(
        Icons.Rounded.Lock, "Guarde um backup",
        "Como nada sai do celular, o backup é o seu seguro. Em Mais → Backup, ligue o backup automático numa pasta (o Google Drive, por exemplo).",
    ),
)

const val TAG_PRIMEIRO_USO = "primeiro-uso"

/** 4 telas de boas-vindas. [aoRestaurar]: "Já tenho um backup" (abre Mais → Backup). */
@Composable
fun PrimeiroUsoTela(aoTerminar: () -> Unit, aoRestaurar: () -> Unit) {
    val estado = rememberPagerState { paginas.size }
    val escopo = rememberCoroutineScope()
    val reduzidas = LocalAnimacoesReduzidas.current
    val ultima = estado.currentPage == paginas.lastIndex
    fun irPara(p: Int) = escopo.launch {
        if (reduzidas) estado.scrollToPage(p)
        else estado.animateScrollToPage(p, animationSpec = Movimento.spec(Movimento.LONGA, Movimento.PADRAO, false))
    }
    androidx.compose.material3.Surface(color = Fundo, contentColor = MaterialTheme.colorScheme.onBackground) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().testTag(TAG_PRIMEIRO_USO)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Espaco.xs), horizontalArrangement = Arrangement.End) {
            if (!ultima) TextButton(onClick = aoTerminar) { Text("Pular", color = TextoSecundario) } else Spacer(Modifier.height(48.dp))
        }
        HorizontalPager(estado, Modifier.weight(1f)) { i ->
            val p = paginas[i]
            Column(
                Modifier.fillMaxSize().padding(horizontal = Espaco.xl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                NkIconeComFundo(p.icone, Lilas, tamanho = 96.dp)
                Spacer(Modifier.height(Espaco.l))
                Text(p.titulo, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Espaco.s))
                Text(p.texto, style = MaterialTheme.typography.bodyLarge, color = TextoSecundario, textAlign = TextAlign.Center)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = Espaco.m)
                .semantics { contentDescription = "Tela ${estado.currentPage + 1} de ${paginas.size}" },
            horizontalArrangement = Arrangement.Center,
        ) {
            repeat(paginas.size) { i ->
                Box(
                    Modifier.padding(horizontal = 4.dp).size(if (i == estado.currentPage) 10.dp else 8.dp).clip(CircleShape)
                        .background(if (i == estado.currentPage) Lilas else Superficies.elevada),
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = Espaco.l, vertical = Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
            if (ultima) {
                Button(onClick = aoTerminar, modifier = Modifier.fillMaxWidth()) { Text("Começar") }
                OutlinedButton(onClick = aoRestaurar, modifier = Modifier.fillMaxWidth()) { Text("Já tenho um backup") }
            } else {
                Button(onClick = { irPara(estado.currentPage + 1) }, modifier = Modifier.fillMaxWidth()) { Text("Próximo") }
            }
        }
    }
    }
}

/** A folha "Novidades da versão X". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovidadesFolha(novidades: Novidades, aoFechar: () -> Unit) {
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = aoFechar, sheetState = estado, containerColor = Superficies.elevada, contentColor = MaterialTheme.colorScheme.onSurface) {
        LazyColumn(
            Modifier.fillMaxWidth().padding(horizontal = Espaco.l).testTag("novidades"),
            verticalArrangement = Arrangement.spacedBy(Espaco.xs),
        ) {
            item {
                Text("Novidades da versão ${novidades.versao}", style = MaterialTheme.typography.titleLarge)
                novidades.data?.let { d ->
                    val dataBr = runCatching { java.time.LocalDate.parse(d).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(d)
                    Text(dataBr, style = MaterialTheme.typography.bodySmall, color = TextoSecundario)
                }
            }
            if (novidades.avisos.isNotEmpty()) item {
                Column(
                    Modifier.fillMaxWidth().padding(top = Espaco.xs).clip(RaioV2.formaCard).background(Superficies.card).padding(Espaco.m),
                    verticalArrangement = Arrangement.spacedBy(Espaco.xxs),
                ) { for (a in novidades.avisos) Text(a, style = MaterialTheme.typography.bodyMedium) }
            }
            for (s in novidades.secoes) {
                item { Text(s.titulo, style = MaterialTheme.typography.titleMedium, color = Lilas, modifier = Modifier.padding(top = Espaco.s)) }
                for (i in s.itens) item {
                    Column {
                        Row { Text("•  ", color = Lilas); Text(i.texto, style = MaterialTheme.typography.bodyMedium) }
                        for (sub in i.subitens) Row(Modifier.padding(start = Espaco.l, top = 2.dp)) {
                            Text("–  ", color = TextoSecundario)
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = TextoSecundario)
                        }
                    }
                }
            }
            item {
                Button(onClick = aoFechar, modifier = Modifier.fillMaxWidth().padding(vertical = Espaco.l)) { Text("Entendi") }
            }
        }
    }
}
