# Metinden Sese (MAME TECH)

Cihaz icinde, internetsiz, ucretsiz Turkce TTS. Piper (fettah) modeli + sherpa-onnx.

## Derleme
GitHub'a push edince Actions otomatik calisir:
- sherpa-onnx AAR dosyasini ve Turkce modeli kendisi indirir
- APK'yi derler ve "MetindenSese-debug-apk" adiyla Artifacts'a koyar

Baska bir Turkce ses istersen `.github/workflows/build.yml` icindeki `MODEL`
degerini (`vits-piper-tr_TR-dfki-medium`, `vits-piper-tr_TR-fahrettin-medium`)
ve `MainActivity.kt` icindeki `modelDir` / `modelFile` degerlerini degistir.

MAME TECH (Innovation Hub) - Muhammed Mame - mametech.arge@gmail.com
