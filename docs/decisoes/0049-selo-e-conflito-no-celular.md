# 0049. Selo da sincronização na Início e conflito ao ligar no celular (v0.13)

Data: 17/12/2026 · Situação: aceita

## Contexto
Os itens 2 e 4 do briefing da v1.0 levam ao celular o que a ADR 0047 decidiu: ligar em qualquer ordem, com a tela de conflito. Também pedem um selo na Início que diga se o PC já recebeu o que foi lançado aqui. A regra fica no `:nucleo`; esta ADR registra a parte do celular. Tudo isto existe **só na versão pessoal**. O `play` (e o futuro `github`) recebem funções vazias em `RecursosDaVersao`, e o `verificarClassesPlay` continua barrando as classes da sincronização.

## Decisão
- **"Fazer backup e ligar"** continua pedindo o backup manual. Depois, segue a tabela da ADR 0047 (`LigarNoCelular`):
  - pasta vazia → publica;
  - celular sem dados → importa sem perguntar;
  - os mesmos dados → só entra;
  - dados diferentes → "Os dois têm dados diferentes".
- **Tela de conflito:** dois quadros (este celular e a pasta) e "Ficar com os do PC", "Ficar com os do celular", "Começar do zero nos dois" e "Cancelar". As duas escolhas que apagam dados do celular pedem uma segunda confirmação.
- **Antes de perder os dados,** o celular:
  - grava `antes-da-escolha-<data>.nkote` na pasta do backup automático (sem ela, em `antes-da-escolha/` dentro do app);
  - copia o arquivo do banco (depois de um checkpoint do WAL) para `bancos-antigos/nkote-antigo-<data>.db`.

  Nada disso é apagado depois. A mensagem final diz onde ficou.
- **"Começar do zero"** zera, recria as categorias do app (as mesmas da primeira abertura) e publica a base vazia com o motivo `zero`.
- **Faixa da base nova:** cada sincronização confere `baseNovaNaPasta()`, que lê só as fichas. Se o outro aparelho publicou uma base depois, a Início mostra:
  - "O PC começou do zero", "O PC ficou com os dados dele" ou "O PC ligou a sincronização de novo";
  - os botões de confirmar ("Começar do zero aqui também" ou "Usar os dados…") e "Desligar a sincronização".

  Os dados só mudam ao confirmar, e a cópia de antes vem primeiro.
- **Selo na Início** (`seloDaSincronizacao`, sem Android, testado), com o botão de atualizar ao lado:
  - "Sincronizado · 19:40": o PC aplicou tudo o que este celular enviou, pela `presenca.json` do PC desta base, campo `aplicados`;
  - "Enviado · o PC ainda não buscou": há lote daqui que o PC ainda não aplicou;
  - "PC sem buscar desde …" (amarelo): isso, e a presença do PC tem mais de 24 h;
  - "Pausado: atualize o NKote do PC" (amarelo): o PC está num banco mais antigo. Se o pausado é o celular: "Pausado: atualize o NKote do celular";
  - "Não sincronizou · última vez HH:MM" (vermelho): a última tentativa falhou. Tocar no selo mostra o erro da pasta (item 3: "mostrar o erro quando gravar o lote falhar").
- **As presenças** lidas ficam em `presencas.json`, na pasta interna do app, e o selo lê de lá. O celular não lê a pasta do Drive só para desenhar a Início.
- **"Desligar a sincronização"** (nome novo do botão) apaga só o estado da sincronização no celular, cancela a tarefa de 15 min e tira a faixa.

## Consequências
- O banco continua na versão 12.
- Testes (`testPessoal`): `LigarNoCelularTest` (6, com o "PC" numa pasta na memória: as três escolhas, a cópia antes, nada mudado na pasta, a base nova aceita), `SeloDaSincronizacaoTest` (8) e `SeloUiTest` (capturas da Início e do conflito).
