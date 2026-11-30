# 0038 — Pacotes dos apps dos bancos

**Estado:** aceita (briefing da v0.9: item 10) · v0.9

## Decisão
- **Mercado Pago:** `com.mercadopago.wallet` (app Mercado Pago da Play).
- **Bradesco:** `com.bradesco` (app Bradesco da Play). O Bradesco Cartões não é usado pelo dono e fica de fora.
- Os nomes acima são os publicados na Play; **não foi possível confirmá-los no aparelho do dono** antes desta versão. Por isso, em Mais → Notificações dos bancos, cada banco tem um campo avançado "Pacote do app" para corrigir ou acrescentar o pacote do celular (vários, separados por vírgula). Vazio = o oficial.
- Notificação de qualquer outro pacote é descartada antes de ser lida.