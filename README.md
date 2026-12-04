# yoinks

App nativa de Android para descargar videos y audio de YouTube, X, Instagram, Threads, TikTok y más de 1800 sitios (vía [yt-dlp](https://github.com/yt-dlp/yt-dlp)).
Pegás o compartís un link, elegís una calidad o MP3, y el archivo queda en `Descargas/yoinks`.

Kotlin + Jetpack Compose + Material 3 · minSdk 24 · targetSdk 35.

## Módulos

- `core/`: Kotlin/JVM puro (elección de formatos, parser de progreso de yt-dlp, links, formateadores) con tests JUnit.
- `app/`: la app de Android (motor yt-dlp, servicio en primer plano, UI en Compose).

## Compilar

```sh
./gradlew :core:test :app:assembleRelease
```

Los APK (uno por ABI y uno universal) quedan en `app/build/outputs/apk/release/`.

## CI y releases

`.github/workflows/android.yml` corre los tests, compila y sube los APK como artifact. Un tag `android-v1.2.3` además los publica en una release.

Firma opcional con estos secrets del repo: `KEYSTORE_BASE64` (keystore en base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS` y `KEY_PASSWORD`.
Sin ellos se firma con una clave de debug cacheada, para que las actualizaciones se instalen encima.
