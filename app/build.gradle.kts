plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    // Capturas de tela geradas na JVM (sem celular), para revisar o visual.
    alias(libs.plugins.roborazzi)
}

// Room grava o esquema de cada versão do banco em app/schemas/ (versionado no Git).
// É com esses arquivos que as migrações são escritas e testadas: uma atualização do
// app nunca pode apagar os dados. Ver docs/decisoes/0008-banco-de-dados.md.
// v0.10 (ADR 0039): o banco agora é declarado no módulo :nucleo, que grava o esquema aqui.

// ---------------------------------------------------------------------------
// Versão do app
//
// O CI passa a versão a partir da tag (ex.: tag v0.1.0 -> -PnkpayVersion=0.1.0).
// O versionCode é derivado dela: MAIOR * 10000 + MENOR * 100 + CORREÇÃO.
//   0.0.1 -> 1    0.1.0 -> 100    1.2.3 -> 10203
// Assim ele sempre cresce junto com a versão, e o Android aceita a atualização.
// Ver docs/decisoes/0004-versao-derivada-da-tag.md.
// ---------------------------------------------------------------------------
val nkpayVersion: String = (findProperty("nkpayVersion") as String?) ?: "0.0.0-dev"

fun versionCodeFrom(version: String): Int {
    val match = Regex("""^(\d+)\.(\d+)\.(\d+)""").find(version) ?: return 1
    val (major, minor, patch) = match.destructured
    require(minor.toInt() < 100 && patch.toInt() < 100) { "Menor e correção precisam ser < 100" }
    return maxOf(1, major.toInt() * 10000 + minor.toInt() * 100 + patch.toInt())
}

// ---------------------------------------------------------------------------
// Assinatura de release
//
// A keystore NUNCA fica no repositório. No CI, o release.yml decodifica o
// GitHub Secret em um arquivo temporário e preenche estas variáveis de ambiente.
// Sem elas, o APK de release sai sem assinatura (e não pode ser instalado),
// o que é intencional: nunca usamos a chave de debug para distribuir.
// Ver docs/decisoes/0003-assinatura-e-releases.md.
// ---------------------------------------------------------------------------
val keystoreFile: String? = System.getenv("NKPAY_KEYSTORE_FILE")

android {
    namespace = "com.hkawzz.nkote"
    // As bibliotecas do Compose atuais exigem compilar contra o Android 37.2 (API 37, versão menor 2).
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        // ATENÇÃO: o applicationId é permanente. Trocar faz o celular instalar outro app.
        // v0.8 (ADR 0030): trocado de com.nkpay.app para com.hkawzz.nkote, a única janela antes da Play.
        applicationId = "com.hkawzz.nkote"
        minSdk = 26
        targetSdk = 37
        versionCode = versionCodeFrom(nkpayVersion)
        versionName = nkpayVersion

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreFile != null) {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("NKPAY_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("NKPAY_KEY_ALIAS")
                keyPassword = System.getenv("NKPAY_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            // Permite ter a versão de desenvolvimento instalada ao lado da oficial,
            // sem tocar nos dados reais.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    // v0.9 (item 10, ADR 0037) e v0.13 (item 11, ADR 0041): três versões com o MESMO applicationId,
    // a mesma assinatura e o mesmo banco.
    // pessoal: só do dono (notificações dos bancos, sincronização e atualizador pela pasta do Drive).
    // github: o APK das Releases (amigos). Sem notificações nem sincronização; atualizador pelas Releases.
    // play: o AAB da Play. Sem notificações, sincronização, atualizador, internet nem permissão de instalar.
    flavorDimensions += "distribuicao"
    productFlavors {
        create("pessoal") { dimension = "distribuicao" }
        create("github") { dimension = "distribuicao" }
        create("play") { dimension = "distribuicao" }
    }
    sourceSets {
        // src/atualizador: o atualizador (pessoal e github). src/semSincronizacao: o que a play e a github
        // têm no lugar da sincronização e das notificações (nada).
        getByName("pessoal") { kotlin.srcDir("src/atualizador/java") }
        getByName("github") { kotlin.srcDirs("src/atualizador/java", "src/semSincronizacao/java") }
        getByName("play") { kotlin.srcDir("src/semSincronizacao/java") }
        getByName("testPessoal") { kotlin.srcDir("src/testAtualizador/java") }
        getByName("testGithub") { kotlin.srcDir("src/testAtualizador/java") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        // Necessário para os testes do banco (Robolectric) rodarem na JVM, sem emulador.
        unitTests.isIncludeAndroidResources = true
        // v0.10 (ADR 0039): onde o teste de paridade grava o .nkote fictício para o :nucleo abrir na JVM.
        unitTests.all { it.systemProperty("paridade.pasta", layout.buildDirectory.dir("paridade").get().asFile.path) }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    // v0.10 (ADR 0040): saber quando o app vai para segundo plano (cópia para o PC, versão pessoal).
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)
    // v0.10 (ADR 0039): regras, banco (Room) e backup vêm do módulo compartilhado.
    implementation(project(":nucleo"))
    implementation(libs.kotlinx.serialization.json)
    // v0.8: backup automático em segundo plano (ADR 0034). Não usa internet.
    implementation(libs.androidx.work.runtime.ktx)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.androidx.room.testing)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}

// v0.13 (item 10, ADR 0055): a folha "Novidades da versão X" sai do CHANGELOG. O APK leva só a seção
// da versão (ou a primeira, num build de desenvolvimento); o app tira o que é só de outra versão.
abstract class GerarNovidades : DefaultTask() {
    @get:InputFile abstract val changelog: RegularFileProperty
    @get:Input abstract val versao: Property<String>
    @get:OutputDirectory abstract val saida: DirectoryProperty

    @TaskAction fun gerar() {
        val linhas = changelog.get().asFile.readLines(Charsets.UTF_8)
        val cabecalhos = linhas.withIndex().filter { it.value.startsWith("## [") }
        val escolhido = cabecalhos.firstOrNull { it.value.startsWith("## [${versao.get()}]") } ?: cabecalhos.firstOrNull()
        val texto = if (escolhido == null) "" else {
            val fim = cabecalhos.firstOrNull { it.index > escolhido.index }?.index ?: linhas.size
            linhas.subList(escolhido.index, fim).joinToString("\n").trim() + "\n"
        }
        val pasta = saida.get().asFile
        pasta.mkdirs()
        pasta.resolve("novidades.md").writeText(texto, Charsets.UTF_8)
    }
}

val gerarNovidades = tasks.register<GerarNovidades>("gerarNovidades") {
    changelog.set(rootProject.layout.projectDirectory.file("CHANGELOG.md"))
    versao.set(nkpayVersion)
    saida.set(layout.buildDirectory.dir("generated/novidades"))
}

androidComponents {
    onVariants { variante -> variante.sources.assets?.addGeneratedSourceDirectory(gerarNovidades, GerarNovidades::saida) }
}

// v0.9 (item 10, ADR 0037): falha se o manifesto final da versão Play pedir acesso às notificações.
// v0.13 (item 11, ADR 0041): também a do GitHub (sem notificações); e a play sem internet nem permissão de instalar.
val verificarManifestoPlay by tasks.registering {
    group = "verification"
    description = "Confere os manifestos das versões play e github: sem notificações; a play também sem internet e sem instalar apps."
    dependsOn("processPlayReleaseMainManifest", "processPlayDebugMainManifest", "processGithubReleaseMainManifest", "processGithubDebugMainManifest")
    val pasta = layout.buildDirectory.dir("intermediates")
    doLast {
        fun manifestos(versao: String) = pasta.get().asFile.walkTopDown()
            .filter { it.name == "AndroidManifest.xml" && it.path.contains("merged_manifest") && it.path.contains(versao, ignoreCase = true) }
            .toList().also { check(it.isNotEmpty()) { "Manifesto mesclado da versão $versao não encontrado." } }
        val play = manifestos("play")
        val github = manifestos("github")
        for (m in play + github) {
            check(!m.readText().contains("BIND_NOTIFICATION_LISTENER_SERVICE")) { "A versão pede BIND_NOTIFICATION_LISTENER_SERVICE: ${m.path}" }
        }
        for (m in play) {
            val t = m.readText()
            check(!t.contains("REQUEST_INSTALL_PACKAGES")) { "A versão play pede REQUEST_INSTALL_PACKAGES: ${m.path}" }
            check(!t.contains("android.permission.INTERNET")) { "A versão play pede INTERNET: ${m.path}" }
            check(!t.contains("RespostaDaInstalacao")) { "A versão play tem o receptor do atualizador: ${m.path}" }
        }
        println("Manifestos conferidos (play ${play.size}, github ${github.size}): sem notificações; a play sem internet e sem instalar apps.")
    }
}

// v0.10.1 (ADR 0041): as versões play e github não podem ter as telas nem o trabalho da cópia para o PC,
// nem o leitor de notificações. v0.13 (item 11): a play também não tem o atualizador, e a github não tem
// o atualizador pela pasta do Drive (que é da pessoal). Confere as classes compiladas do app.
val verificarClassesPlay by tasks.registering {
    group = "verification"
    description = "Confere as classes das versões play e github: sem sincronização nem notificações; a play sem atualizador."
    dependsOn("compilePlayDebugKotlin", "compileGithubDebugKotlin")
    val play = layout.buildDirectory.dir("intermediates/built_in_kotlinc/playDebug/compilePlayDebugKotlin/classes")
    val github = layout.buildDirectory.dir("intermediates/built_in_kotlinc/githubDebug/compileGithubDebugKotlin/classes")
    doLast {
        val soDaPessoal = listOf("CopiaParaPc", "Sincronizacao", "SincronizacaoPessoal", "PastaDaSincronizacaoAndroid", "LeitorDeNotificacoes", "RecursosDaVersaoKt", "NotificacoesBancosTela", "PreRegistro")
        fun conferir(nome: String, pasta: java.io.File, proibidas: List<String>) {
            val classes = pasta.walkTopDown().filter { it.extension == "class" }.toList()
            check(classes.isNotEmpty()) { "Classes compiladas da versão $nome não encontradas." }
            // Um nome com "/" é um pacote (procurado no caminho); os outros, no nome da classe.
            val achadas = classes.filter { c ->
                val caminho = c.invariantSeparatorsPath
                proibidas.any { p -> if ("/" in p) caminho.contains(p) else c.name.contains(p) }
            }
            check(achadas.isEmpty()) { "A versão $nome contém classes que não são dela: ${achadas.map { it.name }}" }
            println("Classes da versão $nome conferidas (${classes.size}).")
        }
        conferir("play", play.get().asFile, soDaPessoal + listOf("com/hkawzz/nkote/atualizador/", "FonteDoGithub", "FonteDaPasta", "Instalador"))
        conferir("github", github.get().asFile, soDaPessoal + listOf("FonteDaPasta"))
    }
}