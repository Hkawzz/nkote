# 0061 — O celular busca logo que o app volta para a tela

Data: 29/12/2026 · Versão: 1.0.0 (item 9) · Só na versão pessoal · Continua as ADRs 0043, 0044 e 0049

## Contexto

O que o PC lançava demorava a aparecer no celular. Ao voltar para o app, a busca ia para a fila de tarefas do
Android (WorkManager), que pode atrasar, e o ciclo de 1 minuto só fazia a primeira busca depois de 1 minuto.
Nada na tela dizia que o app estava esperando o Google Drive.

## Decisão

- **Ao aparecer na tela, busca na hora**, dentro do próprio app: ao abrir e ao voltar. Depois segue a cada
  minuto e 2 segundos depois de cada lançamento, como antes (`SincronizacaoPessoal.enquantoNaTela`).
- **A fila do Android fica só para fora da tela:** ao sair do app e a cada 15 minutos.
- **O selo da Início mostra "Buscando…"** enquanto qualquer busca espera a pasta. Uma busca de menos de 300 ms
  não troca o selo, para ele não piscar a cada minuto.

## Consequências

- O tempo do Google Drive não muda: se ele demorar a mostrar o arquivo novo, o app espera por ele.
- As versões da Play e do GitHub não têm sincronização e não mudam.
- Testes: `BuscarAoVoltarTest` e `SeloUiTest`.
