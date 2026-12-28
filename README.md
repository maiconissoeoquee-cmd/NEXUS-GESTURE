# NEXUS GESTURE

Aplicativo Android de controle por gestos usando CameraX, MediaPipe Hand Landmarker, uma mira flutuante e Accessibility Service.

## Gerar APK

O repositório compila automaticamente no GitHub Actions em cada push e também permite execução manual.

1. Abra **Actions**.
2. Escolha **Android APK**.
3. Abra a execução mais recente.
4. Baixe o artefato **nexus-gesture-debug**.

O artefato é um APK **Debug**. Ele não é assinado para distribuição Release.

## Estado do código recebido

O ZIP enviado contém um MVP funcional em estrutura Android: rastreamento de uma mão, mira, clique por gesto, pinça, movimentos de deslizar, pausa por punho e alternância da mira com dois dedos.

Ainda não estão implementados: Gesture Studio completo, perfis, macros, criação de gestos personalizados, telas de diagnóstico completas e testes automatizados. O build não significa que essas funcionalidades estejam prontas.

## Requisitos e permissões

- Android 10 ou superior (minSdk 29).
- Permissão de câmera.
- Ativação manual do serviço de acessibilidade.
- Notificação persistente enquanto a câmera estiver ativa.

O funcionamento em segundo plano depende das regras de serviços em primeiro plano e das restrições de câmera da versão do Android instalada.

## Como usar

1. Instale o APK.
2. Abra o Nexus Gesture.
3. Ative o serviço de acessibilidade solicitado.
4. Conceda permissão de câmera.
5. Toque em iniciar.
6. Para parar, use a ação de parada pela notificação.

## Observação

O código fornecido ainda precisa de testes em aparelho físico. Uma compilação bem-sucedida confirma que o APK foi gerado, não que todos os gestos estejam calibrados para todos os aparelhos.
