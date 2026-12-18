package com.hkawzz.nkote.atualizador

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Um arquivo da Release do GitHub. */
data class ArquivoDaRelease(val oferta: Oferta, val endereco: String)

/** v0.13 (item 11): lê as respostas das duas fontes. Nada aqui usa a internet ou a pasta. */
object Leituras {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * A resposta de `GET /repos/Hkawzz/nkote/releases/latest`: a tag vX.Y.Z e o arquivo `NKote-vX.Y.Z.apk`
     * (nunca um "-pessoal"). O SHA-256 vem do campo `digest` ("sha256:…") quando o GitHub informa.
     */
    fun daRelease(texto: String): ArquivoDaRelease? {
        val raiz = json.parseToJsonElement(texto).jsonObject
        if (raiz["draft"]?.jsonPrimitive?.contentOrNull == "true" || raiz["prerelease"]?.jsonPrimitive?.contentOrNull == "true") return null
        val tag = raiz["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
        val versao = tag.removePrefix("v")
        val codigo = Versoes.codigoDe(versao) ?: return null
        val nome = "NKote-v$versao.apk"
        val arquivo = (raiz["assets"] as? JsonArray)?.map { it.jsonObject }?.firstOrNull { it["name"]?.jsonPrimitive?.contentOrNull == nome } ?: return null
        val endereco = arquivo["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return null
        if (!endereco.startsWith("https://github.com/Hkawzz/nkote/releases/download/")) return null
        val digest = arquivo["digest"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase()
        return ArquivoDaRelease(Oferta(versao, codigo, nome, digest, arquivo["size"]?.jsonPrimitive?.longOrNull), endereco)
    }

    /**
     * O `versao.json` da pasta "atualizacoes" (versão pessoal):
     * `{"versao":"0.13.0","versionCode":1300,"apk":"NKote-v0.13.0-pessoal.apk","sha256":"…","tamanho":123}`.
     * O SHA-256 é obrigatório. Lança com a mensagem do problema.
     */
    fun doVersaoJson(texto: String): Oferta {
        val raiz: JsonObject = runCatching { json.parseToJsonElement(texto).jsonObject }.getOrElse { error("O versao.json não é um JSON válido.") }
        val versao = raiz["versao"]?.jsonPrimitive?.contentOrNull ?: error("O versao.json não diz a versão.")
        val codigo = Versoes.codigoDe(versao) ?: error("A versão \"$versao\" do versao.json não segue o formato X.Y.Z.")
        raiz["versionCode"]?.jsonPrimitive?.intOrNull?.let { if (it != codigo) error("O versionCode do versao.json ($it) não é o da versão $versao ($codigo).") }
        val apk = raiz["apk"]?.jsonPrimitive?.contentOrNull ?: error("O versao.json não diz o nome do APK.")
        if (apk.contains('/') || apk.contains('\\') || apk.contains("..") || !apk.endsWith(".apk")) error("O nome do APK no versao.json não é válido.")
        val sha = raiz["sha256"]?.jsonPrimitive?.contentOrNull?.lowercase()
        if (sha == null || !Regex("^[0-9a-f]{64}$").matches(sha)) error("O versao.json não tem o SHA-256 do APK.")
        return Oferta(versao, codigo, apk, sha, raiz["tamanho"]?.jsonPrimitive?.longOrNull)
    }
}
