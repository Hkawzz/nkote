# 0044. Pedir ao Drive a lista nova antes de ler (v0.11.3, PC 0.2.4)

Data: 14/12/2026 · Situação: aceita e **confirmada no celular do dono em 14/12/2026** (ver "Resultado no aparelho")

## Contexto
Em 13/12/2026, o celular → PC funcionava, mas o PC → celular não:
- O PC gravava os lotes certos e na hora. Exemplo: `lotes/pc-…/lote-000008.json` às 19:49.
- O celular não via o arquivo novo. Teste do dono: se ele abre o app Google Drive, entra em `NKote-Sync/lotes/pc-…` e depois toca em "Sincronizar agora" no NKote, o lançamento chega. Se não abre o Drive, não chega.
- **Causa:** quando o NKote lista uma pasta pelo seletor do Android (SAF), o provedor de documentos do app Google Drive responde com a lista que tem guardada. Ele só busca a lista nova quando alguém abre a pasta no app dele. Quase sempre ele nem marca `EXTRA_LOADING`, então a espera da v0.11.2 não ajudava. O `ler()` devolvia `null` para um lote que já existia, e o `receber()` parava sem avisar ninguém.

## Decisão

### 1. Pedir a lista nova (celular, só a versão pessoal)
- O Android tem `ContentResolver.refresh(uri, extras, cancellationSignal)` (API 26+). É o que o app Arquivos chama quando a pessoa puxa a tela para baixo para atualizar, e um provedor pode atender.
- `PastaDaSincronizacaoAndroid.listar()` chama `refresh` em cada pasta listada (`lotes` e as pastas dos aparelhos) antes de listar. Primeiro tenta a URI do documento da pasta e depois a URI dos filhos, as duas dentro da árvore que o app tem permissão para ler.
  - Se o provedor aceitar (`true`), o app espera o aviso do `ContentObserver` (até 15 s) e só então lista.
  - Se ele recusar (`false`) ou lançar um erro, a listagem segue como antes. Nada falha por causa disso.
- **Um pedido por pasta em cada sincronização:** `PastaDeSincronizacao.comecarRodada()` é um método novo, que não faz nada no PC. O `Sincronizador` o chama no começo de cada sincronização.
- **Gravar não pede nada**, para o envio não esperar o Drive.
- `receber()` agora lista a pasta de cada aparelho antes de ler os lotes dele, e é nesse momento que o pedido sai.

### 2. O app passa a saber que falta algo (`:nucleo`, os dois aparelhos)
- Se a lista da pasta de um aparelho mostra um `lote-N` mais novo que o próximo esperado, mas o esperado não é encontrado, a sincronização termina `OK` com a mensagem "Faltam arquivos do PC; o Drive do celular ainda não os entregou." No PC, a mensagem é "Faltam arquivos do celular; o Drive do PC ainda não os entregou."
- Nenhum lote é pulado: nada depois do último aplicado entra antes de o que falta chegar.
- **Celular:** a mensagem aparece na tela "Sincronizar com o PC", junto com "Último lote recebido do PC: N, de dd/MM HH:mm" (de `sinc_dispositivo`).
- **PC (0.2.4):** a mensagem aparece na dica do selo e no `registro.log` (isso já existia na 0.2.3).

### 3. "Testar pasta" mede o pedido
- O teste lê a pasta, pede a lista nova de `NKote-Sync`, `lotes` e das pastas dos aparelhos, e lê de novo. Depois mostra:
  - "Último arquivo do PC que o celular enxerga: lote-00000N, de dd/MM HH:mm";
  - "Pedido de lista nova ao Drive (N pasta(s)): aceito em X; o Drive avisou que terminou em Y. A lista mudou depois do pedido: apareceu …" (ou "o Drive não aceitou (respondeu false)" / "o Drive deu erro (…)").
- O teste só lê. Pedir a lista nova não grava nem apaga nada.

## Resultado no aparelho
**Funcionou.** O dono testou no próprio celular em 14/12/2026, com a v0.11.3 e o PC 0.2.4:
- o Drive do celular **atende** o pedido de lista nova ("Pedido de lista nova ao Drive: aceito");
- o que foi lançado no PC chegou ao celular sem abrir o app do Drive, e o do celular chegou ao PC: a sincronização funciona **nos dois sentidos**.

As alternativas abaixo ficam só registradas, caso o Drive mude de comportamento um dia. Se isso acontecer, **não se implementa nada por conta própria**; o dono decide entre:
- **(a) Syncthing:** uma pasta do celular espelhada direto com uma do PC, sem nuvem e sem login.
- **(b) API do Google Drive, com login.**

## Consequências
- O banco não muda (continua na versão 11). A versão play não recebe nada disso: a pasta Android só existe no `pessoal`.
- Se o Drive aceitar o pedido mas nunca avisar que terminou, cada sincronização espera até 15 s por pasta listada (`lotes` e a do PC). Ela continua funcionando, só fica mais lenta.
- Testes:
  - `SincronizacaoTest`: lote do meio ainda não entregue avisa e espera sem pular; quando ele chega, aplica os dois.
  - `PastaDaSincronizacaoAndroidTest`: um Drive falso que só entrega a lista nova quando pedem; `refresh` que devolve `false` ou lança dá a mesma listagem de antes; um pedido por pasta em cada sincronização.
  - `SincronizacaoDoPcTest` (PC): o aviso aparece na dica do selo e no registro.
