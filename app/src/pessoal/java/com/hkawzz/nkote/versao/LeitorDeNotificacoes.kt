package com.hkawzz.nkote.versao

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.hkawzz.nkote.NkPayAplicacao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * v0.9 (item 10, ADR 0037): lê as notificações do Mercado Pago e do Bradesco (versão pessoal).
 * Pacote fora da lista dos bancos ligados é descartado na hora, sem ler título nem texto.
 * Resumos de grupo e notificações contínuas são ignorados. Nada sai do celular.
 */
class LeitorDeNotificacoes : NotificationListenerService() {
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn ?: return
        val app = applicationContext as? NkPayAplicacao ?: return
        val servico = app.container.notificacoes
        escopo.launch {
            // Primeiro o pacote: fora da lista, nada é lido nem gravado.
            if (n.packageName !in servico.pacotesPermitidos()) return@launch
            if (n.isOngoing || (n.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return@launch
            val extras = n.notification.extras
            val titulo = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val texto = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            if (titulo.isBlank() && texto.isBlank()) return@launch
            runCatching { servico.receber(n.packageName, "${n.id}|${n.tag}", titulo, texto, n.postTime) }
        }
    }

    override fun onDestroy() {
        escopo.cancel()
        super.onDestroy()
    }
}