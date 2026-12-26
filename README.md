# Buds Popup

Pop-up animado para Galaxy Buds em celulares Xiaomi/Poco (HyperOS), com tela de
configuração escura, ícone próprio e a arte de cápsula do projeto. O card se
expande a partir de um ponto e aparece com espaço abaixo do topo da tela.

Quando os fones reconectam (ao abrir o case), um serviço em primeiro plano mostra
um card no topo da tela, com a imagem escolhida, o nível geral de bateria que o
Android informar e um campo do estojo quando houver dado disponível. Deslize
para baixo ou toque para fechar. A prévia usa traços em vez de porcentagens de exemplo.

## Compilar sem Android Studio

1. Suba o conteúdo desta pasta para a raiz de um repositório no GitHub
   (incluindo a pasta `.github`).
2. Aba **Actions** > **Build Buds Popup APK** > **Run workflow**.
3. Quando terminar, baixe o artefato `BudsPopup-debug-apk` e instale o `app-debug.apk`.

## Limitações conhecidas

- O card aparece quando os fones conectam, não no instante exato em que a tampa abre.
- O nome e a arte do modelo do card são a imagem personalizada incluída no app.
- A bateria vem de uma API do Android que pode informar um nível geral ou nada.
- Bateria separada do lado esquerdo, direito e estojo exige ler o protocolo da Samsung;
  até lá o app não inventa percentuais para essas partes.
