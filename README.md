# FrontCam — Câmera Frontal Exclusiva (Galaxy S21 FE)

App Android nativo (Kotlin + Jetpack Compose + CameraX) criado para contornar uma câmera
traseira com falha: **o app nunca abre, consulta ou tenta vincular a câmera traseira**.

## Como abrir e rodar
1. Abra a pasta `FrontCamApp` no Android Studio (Koala/Ladybug ou mais recente).
2. Deixe o Gradle sincronizar (baixa CameraX 1.3.4, Compose BOM 2024.06 e Accompanist Permissions).
3. Rode em um Galaxy S21 FE físico (câmera muda de comportamento entre real e emulador).
4. Conceda as permissões de Câmera e Microfone quando solicitado.

## Como a exclusividade da câmera frontal é garantida
Em `camera/CameraController.kt`:
```kotlin
private val frontCameraSelector = CameraSelector.Builder()
    .requireLensFacing(CameraSelector.LENS_FACING_FRONT)
    .build()
```
Esse seletor é o único usado em `bindToLifecycle(...)` no app inteiro. Também declaramos no
`AndroidManifest.xml` `uses-feature android.hardware.camera.front required="true"` e
`android.hardware.camera required="false"`, deixando explícito que a traseira não é dependência.

## Capacidades reais do sensor frontal
`camera/CameraCapabilities.kt` consulta via **Camera2** (`CameraCharacteristics`) apenas o ID da
câmera frontal e lista: resoluções de foto/preview suportadas, faixas de FPS, zoom digital máximo,
faixa de ISO, modos de AWB/AE e presença de autofoco. A tela de configurações (`SettingsSheet.kt`)
é populada 100% a partir desses dados — nada é "chutado" ou fixo no código.

> Nota de hardware: o sensor frontal do Galaxy S21 FE, como a maioria das câmeras frontais, tem
> foco fixo (sem motor de AF) em algumas variantes de firmware — nesse caso o app ainda expõe os
> controles de foco, mas eles não terão efeito, pois isso é uma limitação do sensor, não do app.

## Controles disponíveis
- Resolução de foto (todas as reportadas pelo sensor)
- FPS: 30, 60 e o máximo suportado (via `Camera2Interop` setando `CONTROL_AE_TARGET_FPS_RANGE`)
- Balanço de branco (todos os modos `CONTROL_AWB_MODE_*` suportados)
- ISO manual (via `Camera2Interop`, quando o sensor expõe `SENSOR_INFO_SENSITIVITY_RANGE`)
- Exposição (EV) via `CameraControl.setExposureCompensationIndex`
- Zoom digital via `CameraControl.setLinearZoom`
- Toque para focar/expor (`FocusMeteringAction`)
- Fotos em `CAPTURE_MODE_MAXIMIZE_QUALITY`
- Vídeo com `QualitySelector` priorizando UHD > FHD > HD > SD (a melhor que o hardware permitir)
- Fotos/vídeos salvos direto na galeria via `MediaStore`

## Modo "Rear View"
A câmera frontal do celular fica do mesmo lado da tela. "Rear View" serve para quando você gira o
aparelho 180° (em torno do eixo vertical) para mostrar a tela a quem está na sua frente — como se
estivesse gravando com a câmera traseira. Sem tratamento, a imagem apareceria espelhada para essa
pessoa. O app aplica um flip horizontal adicional (`graphicsLayer { scaleX = -1f }`) sobre o preview
padrão do CameraX (que já é espelhado no modo selfie), cancelando o espelhamento — assim, depois de
girar o aparelho, a imagem aparece natural e correta para quem está à sua frente.

Esse flip é aplicado em espaço de tela (não físico), então continua correto tanto em retrato quanto
em paisagem — o próprio `PreviewView` (`ImplementationMode.COMPATIBLE`) já reprocessa a orientação
do buffer de câmera a cada rotação do `Display`, e o app ainda usa um `OrientationEventListener`
para manter ícones da interface "em pé" conforme você gira o aparelho.

## Limitações conhecidas / pontos de atenção
- Controle manual de ISO exige forçar `CONTROL_AE_MODE_OFF`; em alguns firmwares Samsung isso reduz
  a qualidade de outras correções automáticas (HDR automático, por exemplo) enquanto ativo — por
  isso ele é uma opção que o usuário liga manualmente, não o padrão.
- HDR automático de cena é controlado pelo próprio ISP/pipeline da Samsung por trás do Camera2 —
  o app não desativa nada relacionado a isso; ele apenas fica fora do caminho quando o modo
  manual de ISO/AE não está ativado.
- Câmeras frontais em geral (S21 FE incluída) costumas ter foco fixo; o app detecta isso
  (`hasAutoFocus` em `FrontCameraCapabilities`) e você pode usar essa flag para esconder controles
  de foco na UI se quiser deixar ainda mais claro para o usuário.
