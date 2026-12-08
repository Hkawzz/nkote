# 0040 — Cópia para o PC e transporte pela pasta do Drive

**Estado:** aceita (briefing do NKote para PC, etapa B) · v0.10

## Decisão
- **Só na versão pessoal:** Mais → Backup → **Computador**: ligar "Deixar uma cópia para o PC" e escolher a pasta (sugestão: a do backup automático). A cópia vai para a subpasta **NKote-PC**, criada pelo app.
- **Quando:** ao ir para segundo plano (`ProcessLifecycleOwner`, ON_STOP), uma tarefa do WorkManager de uma vez só, **sem exigir rede** (o Drive do celular envia quando puder). Só grava se a última linha da auditoria mudou desde a última cópia. "Fazer agora" grava sempre.
- **Arquivos:** `nkote-pc-AAAA-MM-DD-HHmmss.nkote` (o mesmo formato do backup). Ficam só os **3 mais recentes** dessa série; nenhum outro arquivo da pasta é apagado.
- **Regra fora do Android:** `CopiaParaPcServico` no `:nucleo`, com a mesma `PastaDeBackup` do backup automático; falhas ficam registradas (data e mensagem) e não travam nada.
- **Configuração fora do banco** (preferências do celular): o esquema não muda na fase 1 e ela é de cada aparelho.
- **Transporte sem API do Google e sem login:** no celular, o seletor de pastas (pasta do Drive); no PC, o Google Drive para computador, que mostra a mesma pasta como unidade.

## A confirmar pelo dono
O briefing pede verificar cedo, num aparelho com o app Google Drive, se a pasta escolhida pelo seletor aceita **criar, listar e apagar** de forma confiável. Não há aparelho nem emulador com o Drive neste ambiente; o backup automático da v0.8 usa o mesmo caminho para criar, listar e apagar. A verificação entra no roteiro da fase 1 (`docs/roteiro-pc-fase1.md`, repositório privado): se a pasta NKote-PC não aparecer ou não ficar só com 3 arquivos, a etapa B volta para as alternativas do briefing (outra pasta sincronizada, ou a API do Drive com login, que só com aprovação).