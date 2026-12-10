# 0041 — As três versões do APK (play, GitHub, pessoal)

**Estado:** aceita · v0.10.1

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
