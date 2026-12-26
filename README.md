# Buds Popup

Card estilo AirPods para Galaxy Buds em celulares Xiaomi/Poco (HyperOS).

Quando os fones reconectam (ao abrir o case), um serviço em primeiro plano mostra
um card que sobe da parte de baixo da tela, com o nome do fone e a bateria que o
Android informar. Deslize para baixo ou toque para fechar.

## Compilar sem Android Studio

1. Suba o conteúdo desta pasta para a raiz de um repositório no GitHub
   (incluindo a pasta `.github`).
2. Aba **Actions** > **Build Buds Popup APK** > **Run workflow**.
3. Quando terminar, baixe o artefato `BudsPopup-debug-apk` e instale o `app-debug.apk`.

## Limitações conhecidas

- O card aparece quando os fones conectam, não no instante exato em que a tampa abre.
- A bateria vem de uma API escondida do Android; pode vir como um número só ou nenhum.
  Bateria separada de cada fone e do case exige ler o protocolo serial da Samsung (próximo passo).
