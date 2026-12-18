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

    // v0.9 (item 10, ADR 0037): duas versões com o MESMO applicationId e o mesmo banco.
    // pessoal: APK das Releases (e o app de debug), com a leitura das notificações dos bancos.
    // play: AAB para a Play, SEM o serviço de notificações, a permissão, o sino e as telas disso.
    flavorDimensions += "distribuicao"
    productFlavors {
        create("pessoal") { dimension = "distribuicao" }
        create("play") { dimension = "distribuicao" }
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
val verificarManifestoPlay by tasks.registering {
    group = "verification"
    description = "Confere que a versão play não tem o serviço nem a permissão de leitura de notificações."
    dependsOn("processPlayReleaseMainManifest", "processPlayDebugMainManifest")
    val pasta = layout.buildDirectory.dir("intermediates")
    doLast {
        val manifestos = pasta.get().asFile.walkTopDown()
            .filter { it.name == "AndroidManifest.xml" && it.path.contains("merged_manifest") && it.path.contains("play", ignoreCase = true) }
            .toList()
        check(manifestos.isNotEmpty()) { "Manifesto mesclado da versão play não encontrado." }
        for (m in manifestos) {
            check(!m.readText().contains("BIND_NOTIFICATION_LISTENER_SERVICE")) { "A versão play pede BIND_NOTIFICATION_LISTENER_SERVICE: ${m.path}" }
        }
        println("Manifesto da versão play conferido (${manifestos.size} arquivo(s)): sem leitura de notificações.")
    }
}

// v0.10.1 (ADR 0041): a versão play (a do GitHub e a da Play) não pode ter as telas nem o trabalho
// da cópia para o PC, nem o leitor de notificações. Confere as classes compiladas do app.
val verificarClassesPlay by tasks.registering {
    group = "verification"
    description = "Confere que a versão play não contém as classes da sincronização/cópia para o PC nem do leitor de notificações."
    dependsOn("compilePlayDebugKotlin")
    val pasta = layout.buildDirectory.dir("intermediates/built_in_kotlinc/playDebug/compilePlayDebugKotlin/classes")
    doLast {
        val classes = pasta.get().asFile.walkTopDown().filter { it.extension == "class" }.toList()
        check(classes.isNotEmpty()) { "Classes compiladas da versão play não encontradas." }
        val proibidas = listOf("CopiaParaPc", "Sincronizacao", "SincronizacaoPessoal", "PastaDaSincronizacaoAndroid", "LeitorDeNotificacoes", "RecursosDaVersaoKt", "NotificacoesBancosTela", "PreRegistro")
        val achadas = classes.filter { c -> proibidas.any { c.name.contains(it) } }
        check(achadas.isEmpty()) { "A versão play contém classes só da pessoal: ${achadas.map { it.name }}" }
        println("Classes da versão play conferidas (${classes.size}): sem cópia para o PC nem leitor de notificações.")
    }
}