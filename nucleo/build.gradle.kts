// v0.10 (ADR 0039): o núcleo do NKote, usado pelo app Android e pelo app de PC.
// Regras, cálculos, banco (Room multiplataforma) e backup. Sem tela e sem dados reais.
// O código compartilhado fica em src/compartilhado e é compilado para os dois alvos.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

room {
    // O esquema continua em app/schemas (no Git), como antes: os testes de migração leem de lá.
    schemaDirectory("$rootDir/app/schemas")
}

kotlin {
    androidLibrary {
        namespace = "com.hkawzz.nkote.nucleo"
        compileSdk = 37
        minSdk = 26
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    // Mesmo alvo de bytecode do app (Java 17), compilando com o JDK 21 instalado.
    jvm { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

    sourceSets {
        androidMain { kotlin.srcDir("src/compartilhado/kotlin") }
        jvmMain { kotlin.srcDir("src/compartilhado/kotlin") }
        commonMain.dependencies {
            api(libs.androidx.room.runtime)
            api(libs.kotlinx.serialization.json)
        }
        androidMain.dependencies {
            api(libs.androidx.room.ktx)
        }
        jvmMain.dependencies {
            api(libs.androidx.sqlite.bundled)
        }
        jvmTest.dependencies {
            implementation(libs.junit)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    add("kspJvm", libs.androidx.room.compiler)
}

// v0.10 (etapa A, ADR 0039): o teste de paridade da JVM abre o .nkote que o teste Android do :app gerou.
tasks.named<Test>("jvmTest") {
    systemProperty("paridade.pasta", rootProject.layout.projectDirectory.dir("app/build/paridade").asFile.path)
    mustRunAfter(":app:testPessoalDebugUnitTest")
}