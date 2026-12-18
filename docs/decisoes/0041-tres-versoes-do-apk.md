# 0041 — As três versões do APK (play, GitHub, pessoal)

**Estado:** aceita · v0.10.1 · **atualizada na v0.13.0** (terceiro flavor `github` e o atualizador; ver o fim)

## Por quê
O Play Protect (proteção reforçada contra fraudes, ativa no Brasil) bloqueou o APK publicado no GitHub: ele era a versão **pessoal**, que declara o acesso a notificações, e esse tipo de APK (vindo de navegador, WhatsApp ou gerenciador de arquivos) é bloqueado sem opção de ignorar. A versão pessoal nunca devia ter ido para o GitHub.

## Decisão
| Versão | Flavor | Formato | Notificações | Funções do PC | Onde fica |
|---|---|---|---|---|---|
| Play | `play` | AAB | não | não | Release (para a Play, no futuro) |
| GitHub | `play` | APK `NKote-vX.Y.Z.apk` | não | não | Release; é o que vai para os amigos |
| Pessoal | `pessoal` | APK de debug | sim | sim | só no PC do dono, fora de qualquer repositório |

- GitHub e Play são o **mesmo flavor**, mudando só o formato (APK x AAB). Não há motivo para um terceiro flavor.
- O workflow de Release monta `assemblePlayRelease` e `bundlePlayRelease`; **nunca** monta nem anexa o `pessoal`. O CI também não guarda APK como artefato.
- A cópia para o PC (ADR 0040) já era só do `pessoal` (seção, trabalho em segundo plano e textos). O banco continua igual nos dois flavors (versão 10).
- **Conferências no CI:** `verificarManifestoPlay` (sem `BIND_NOTIFICATION_LISTENER_SERVICE`) e `verificarClassesPlay` (o `play` não contém classes da cópia para o PC nem do leitor de notificações).

## Atualização da v0.13.0 (item 11): flavor `github` e o atualizador

O dono quer que os amigos (GitHub) e ele mesmo (pessoal) atualizem pelo próprio app. A Play não deixa um
app instalar outro e já atualiza sozinha; a versão da Play não pode ter nem a permissão de instalar apps.
Por isso a frase "não há motivo para um terceiro flavor" deixou de valer.

| Versão | Flavor | Formato | Notificações | Sincronização (PC) | Atualizador | Internet | Instalar apps |
|---|---|---|---|---|---|---|---|
| Play | `play` | AAB `nkote-vX.Y.Z.aab` | não | não | não | não | não |
| GitHub | `github` | APK `NKote-vX.Y.Z.apk` | não | não | Releases do `Hkawzz/nkote` | só para procurar e baixar | sim |
| Pessoal | `pessoal` | APK `NKote-vX.Y.Z-pessoal.apk` | sim | sim | pasta `NKote/atualizacoes` do Drive | não | sim |

- **Mesmo `applicationId` (`com.hkawzz.nkote`) e mesma chave** nas três. Por isso cada uma instala por
  cima da outra e o Android recusa um APK de outra assinatura. O pessoal é assinado pelo dono no PC
  (`assinar-apk-pessoal.ps1`); o Claude nunca digita a senha da chave.
- **Pastas do código:** `src/atualizador` (pessoal e github), `src/semSincronizacao` (play e github: o
  `RecursosDaVersao` vazio de antes), `src/play` (o `AtualizacaoDaVersao` vazio), `src/github` (Releases
  e o manifesto com INTERNET e REQUEST_INSTALL_PACKAGES), `src/pessoal` (pasta do Drive e REQUEST_INSTALL_PACKAGES).
- **Conferências no CI:** `verificarManifestoPlay` confere as manifestos da play e da github (sem
  notificações) e que a play não tem REQUEST_INSTALL_PACKAGES, INTERNET nem o receptor do atualizador.
  `verificarClassesPlay` confere que a play não tem o pacote `atualizador` nem as fontes, e que a github
  não tem a sincronização, as notificações nem a fonte da pasta do Drive.
- **Release:** `assembleGithubRelease` (o APK) e `bundlePlayRelease` (o AAB). O pessoal continua fora do GitHub.
- **Como o app atualiza** (`Atualizador`): procura (tocando "Procurar atualização" em Mais → Sobre, ou
  uma vez por dia se "Procurar sozinho" estiver ligado: ligado de fábrica no pessoal, desligado no
  github, porque usa a internet), baixa para o cache e confere **antes** de pedir a instalação: SHA-256 (obrigatório no
  `versao.json`; o `digest` da Release quando o GitHub informa), mesmo pacote, versionCode mais novo e
  igual ao anunciado, e a mesma assinatura do app instalado. Se algo não bate, apaga o arquivo e não
  instala. A instalação é pelo `PackageInstaller`, sempre com a confirmação do sistema; o banco não é tocado.
- **Release do GitHub:** só vale `NKote-vX.Y.Z.apk` de uma Release publicada (não rascunho nem prévia),
  baixado de `https://github.com/Hkawzz/nkote/releases/download/`.
- **Pasta do pessoal:** `G:\Meu Drive\NKote\atualizacoes\` no PC, com o APK e o `versao.json`
  (`{"versao","versionCode","apk","sha256","tamanho"}`). No celular, o app lê pela mesma pasta NKote da
  sincronização (ou pede a pasta NKote, se a sincronização não estiver ligada).

### Play Protect
O bloqueio da v0.10.1 foi do APK com acesso a notificações vindo de navegador ou gerenciador de arquivos.
A permissão de instalar apps não está na lista dessas permissões, e o pessoal se atualiza pelo próprio
NKote. Mas isso **não foi testado num celular** nesta rodada: não havia emulador com Play Protect, e o
Claude não instala nada no celular do dono. O teste fica com o dono (roteiro do relatório da v0.13). Se o
Play Protect bloquear a atualização do pessoal, o app mostra "O Android (ou o Play Protect) bloqueou a
atualização. Nada mudou; instale o arquivo à mão", e o pessoal volta a ser instalado à mão como antes.