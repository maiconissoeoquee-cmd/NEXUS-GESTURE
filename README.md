# NEXUS GESTURE

Aplicativo Android de controle por gestos usando CameraX, MediaPipe Hand Landmarker, uma mira flutuante e Accessibility Service.

## Gerar APK

1. Abra a aba **Actions** deste repositório.
2. Selecione o workflow **Android APK**.
3. Aguarde a execução terminar.
4. Baixe o artefato **nexus-gesture-debug** da execução concluída.

O APK gerado é uma compilação **Debug**, não assinada para distribuição como Release.

## Estado real do código recebido

Este repositório começa com o protótipo entregue no arquivo original. Ele contém rastreamento de uma mão, mira, toque por gesto, pinça, movimentos de deslizar, pausa por punho e alternância da mira com dois dedos.

Ainda não estão implementados: Gesture Studio completo, perfis, macros, criação de gestos personalizados, telas de diagnóstico completas e testes automatizados. O build não implica que essas funcionalidades estejam prontas.

## Requisitos e permissões

Android 10 ou superior (minSdk 29). O usuário precisa conceder acesso à câmera e ativar manualmente o serviço de acessibilidade. A execução contínua da câmera depende das regras de serviço em primeiro plano e das restrições da versão do Android.

## Segurança

O aplicativo usa a câmera frontal para reconhecer landmarks da mão. A câmera permanece em uso enquanto o serviço está ativo. Use a ação de parada pela notificação para encerrar o serviço.
