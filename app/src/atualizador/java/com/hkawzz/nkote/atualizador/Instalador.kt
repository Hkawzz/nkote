package com.hkawzz.nkote.atualizador

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/**
 * v0.13 (item 11): instala o APK baixado com o PackageInstaller do Android. A instalação sempre passa
 * pela confirmação do sistema ("Deseja atualizar este app?"); o NKote nunca instala nada sozinho.
 */
object Instalador {
    /** A última resposta do Android: null = nada pendente; texto = o que mostrar. */
    val resultado = MutableStateFlow<String?>(null)

    fun podeInstalar(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** A tela do Android "Instalar apps desconhecidos" já no NKote. */
    fun intentDaPermissao(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    fun instalar(context: Context, apk: File) {
        val instalador = context.packageManager.packageInstaller
        val parametros = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
        }
        val id = instalador.createSession(parametros)
        instalador.openSession(id).use { sessao ->
            sessao.openWrite("nkote.apk", 0, apk.length()).use { saida ->
                apk.inputStream().use { it.copyTo(saida) }
                sessao.fsync(saida)
            }
            val aviso = Intent(context, RespostaDaInstalacao::class.java).setPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            sessao.commit(PendingIntent.getBroadcast(context, id, aviso, flags).intentSender)
        }
        resultado.value = null
    }
}

/** Recebe a resposta do PackageInstaller: abre a confirmação do sistema ou diz o que houve. */
class RespostaDaInstalacao : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirmar = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else intent.getParcelableExtra(Intent.EXTRA_INTENT))
                confirmar?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { runCatching { context.startActivity(it) } }
            }
            PackageInstaller.STATUS_SUCCESS -> Instalador.resultado.value = "Atualizado."
            PackageInstaller.STATUS_FAILURE_ABORTED -> Instalador.resultado.value = "A atualização foi cancelada."
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                Instalador.resultado.value = "O Android recusou a atualização (assinatura ou versão diferente). Nada mudou."
            PackageInstaller.STATUS_FAILURE_BLOCKED ->
                Instalador.resultado.value = "O Android (ou o Play Protect) bloqueou a atualização. Nada mudou; instale o arquivo à mão."
            else -> Instalador.resultado.value = "A atualização não terminou (código $status). Nada mudou."
        }
    }
}
