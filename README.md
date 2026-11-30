# NKote

App Android de finanças pessoais, feito para uso de uma única pessoa.

- **100% offline:** não usa internet, não tem login e não tem servidor. Os dados ficam só no celular.
- **Feito para substituir a planilha mensal:** contas e carteiras, movimentações (entrada, despesa, transferência e ajuste), categorias, contas a pagar, cartões, parcelamentos, empréstimos e caixinhas.
- **Regras financeiras explícitas:** estão em [`docs/regras-financeiras.md`](docs/regras-financeiras.md). As decisões técnicas, cada uma com o seu porquê, estão em [`docs/decisoes/`](docs/decisoes/).

> Estado atual: **v0.9.0**. Novidades: atrasadas no topo de A pagar com "venceu há X dias", conta fixa já vencida no cadastro, valor pago maior em parcelas antigas, filtros por data e categoria, caixinhas com partes por conta de origem, Início com grades adaptativas e ordem das contas, e (só no APK) pré-registros a partir das notificações do Mercado Pago e do Bradesco. Também tem caixinhas (cada objetivo com o seu dinheiro separado, guardar, retirar, mover e rendimento), saldo sem cheque especial, a Início completa (vencimentos, cartões, caixinhas e a receber), backup automático numa pasta escolhida, o assistente Preparar próximo mês, compras parceladas com juros (os juros viram despesa quando cada parcela é paga), parcelas antecipadas antes do app, excluir e arquivar cartões e pessoas, empréstimos (recebidos e concedidos, com juros), a ajuda "?" nos indicadores, o Resumo da Início pelo dinheiro que entra e sai, cartões e crediários (compras parceladas, faturas, compra anterior ao app), categorias com ícone e cor, a nova tela Início, Análises, contas a pagar (contas fixas, contas avulsas e o botão Pagar, com pagamentos parciais, descontos e encargos), contas e carteiras (dinheiro próprio e benefícios), categorias, os 4 tipos de movimentação, a tela Início com o Disponível, o Registro de alterações e **backup e restauração** (Mais → Backup e restauração). O histórico de versões está em [`CHANGELOG.md`](CHANGELOG.md).
>
> **Faça backups:** os dados ficam só no celular. Salve o arquivo `.nkote` em um lugar fora dele (por exemplo, o Google Drive). Para trocar de celular, instale o app no novo e use "Restaurar de um arquivo".

---

## Instalar no celular (passo a passo)

O app não está na Play Store. Cada versão é publicada como um arquivo **APK** na página de *Releases* deste repositório. Requer **Android 8 ou mais novo**.

### Primeira instalação

1. **No celular**, abra o navegador (Chrome, por exemplo).
2. Abra <https://github.com/Hkawzz/nkote/releases>. A versão mais nova fica no topo.
3. Em **Assets**, toque em `nkote-vX.Y.Z.apk` (por exemplo, `nkote-v0.8.0.apk`). O download começa.
   - Se o Chrome avisar que o arquivo "pode ser perigoso", toque em **Baixar mesmo assim**. O aviso aparece para todo APK baixado fora da Play Store.
4. Quando o download terminar, toque em **Abrir** na notificação (ou abra o app **Arquivos** → **Downloads** e toque no APK).
5. Na primeira vez, o Android bloqueia a instalação e mostra **"Por segurança, seu telefone não pode instalar apps desconhecidos desta fonte"**:
   - Toque em **Configurações**.
   - Ative **Permitir desta fonte** para o app que você está usando (Chrome ou Arquivos).
   - Volte (seta ←) e toque em **Instalar**.
6. Se aparecer o **Google Play Protect** dizendo que o app é desconhecido ou não foi verificado:
   - Toque em **Mais detalhes** → **Instalar mesmo assim** (os nomes mudam um pouco de aparelho para aparelho).
   - Se ele oferecer **"Enviar o app para verificação"**, você pode recusar.
   - Isso é esperado: o app é assinado por você, e não por um desenvolvedor da Play Store.
7. Pronto: o **NKote** aparece na lista de apps.

> Dica de segurança: depois de instalar, você pode desligar de novo o "Permitir desta fonte". Na próxima atualização, o Android pede a permissão outra vez.

### Atualizar para uma versão nova

Repita os passos 2 a 6 com o APK novo e **instale por cima**. **Não desinstale antes:** desinstalar apaga todos os dados do app. Instalando por cima, os dados são mantidos.

Isso só funciona porque todas as versões são assinadas com a **mesma chave** (a keystore de release). Ver [`docs/decisoes/0003-assinatura-e-releases.md`](docs/decisoes/0003-assinatura-e-releases.md).

Se o Android disser **"App não instalado: o pacote entra em conflito com um pacote existente"**, o APK foi assinado com outra chave. Não desinstale: algo deu errado na Release, e é preciso investigar antes.

### Vindo do NK Pay (até a v0.7)

O NKote tem outro identificador (`com.hkawzz.nkote`), então é instalado **como um app novo**, ao lado do NK Pay, e começa vazio. Para levar os dados:

1. No **NK Pay**: Mais → Backup e restauração → **Fazer backup agora** (arquivo `.nkpay`). Guarde uma cópia fora do celular.
2. Instale o `nkote-v0.8.0.apk` (ou mais novo).
3. No **NKote**: Mais → Backup → **Restaurar de um arquivo** → escolha o `.nkpay`.
4. Confira saldos, contas, cartões, empréstimos e A pagar com o NK Pay ao lado.
5. Só então desinstale o NK Pay.

Ver [`docs/decisoes/0030-renomeacao-nkote.md`](docs/decisoes/0030-renomeacao-nkote.md).

---

## Compilar (para desenvolvimento)

A fonte oficial dos APKs é o GitHub Actions (ver abaixo). Compilar localmente é opcional.

Requisitos: JDK 21 e Android SDK (plataforma `android-37.2`), com as variáveis `JAVA_HOME` e `ANDROID_HOME` configuradas.

```powershell
# Todos os testes (domínio, banco e interface), sem celular, na versão pessoal
.\gradlew.bat testPessoalDebugUnitTest

# Os mesmos testes, salvando capturas de tela em app/build/outputs/roborazzi/
.\gradlew.bat testPessoalDebugUnitTest -Proborazzi.test.record=true

# APK de desenvolvimento (app/build/outputs/apk/pessoal/debug/)
.\gradlew.bat assemblePessoalDebug

# Confere que a versão da Play não lê notificações
.\gradlew.bat verificarManifestoPlay
```

Em cada PR, o CI publica as capturas de tela como o artefato **capturas-de-tela** (guardado por 3 dias): abra a execução em *Actions* e role até *Artifacts*. O APK de debug **não** é publicado pelo CI; ele é compilado localmente quando necessário.

Desde a v0.9 há duas versões com o mesmo identificador ([ADR 0037](docs/decisoes/0037-versoes-e-notificacoes.md)): **pessoal** (o APK das Releases e o de debug, com a leitura das notificações dos bancos) e **play** (o AAB, sem isso).

O APK de debug tem outro identificador (`com.hkawzz.nkote.debug`) e se chama "NKote debug". Ele é instalado **ao lado** do app oficial, nunca por cima, para que os testes não toquem nos dados reais.

### Como uma versão é publicada

1. O trabalho é feito em uma branch (`feat/...`) e entra na `main` por Pull Request. O workflow `ci.yml` compila e roda os testes em todo PR e em todo push na `main`.
2. Para publicar, atualiza-se o `CHANGELOG.md` e cria-se uma tag `vX.Y.Z` na `main`.
3. O workflow `release.yml` compila o APK de release, assina com a keystore guardada nos GitHub Secrets e cria a Release com os arquivos `nkote-vX.Y.Z.apk` (versão pessoal) e `nkote-vX.Y.Z.aab` (versão play, para a Play Store; os dois com a mesma assinatura) e as notas do `CHANGELOG.md`.

---

## Estrutura

```
app/src/main/java/com/hkawzz/nkote/
  dominio/      Regras financeiras em Kotlin puro (sem Android). É o código mais testado.
  dados/        Banco (Room): tabelas, consultas e repositórios. Toda alteração grava a auditoria junto.
  ui/           Telas em Jetpack Compose, tema e navegação.
  AppContainer  Cria o banco e os repositórios uma vez (injeção de dependência manual).
app/schemas/    Esquema de cada versão do banco. É a base das migrações: não apague.
docs/
  regras-financeiras.md   As regras, com exemplos numéricos.
  decisoes/               Uma decisão por arquivo: contexto, decisão e consequências.
```

## Privacidade

Nenhuma planilha, banco de dados ou backup real entra neste repositório (o `.gitignore` bloqueia esses formatos). Os testes usam só dados fictícios.
