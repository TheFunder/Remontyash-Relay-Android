# ASTAT `6.0.0` для Android

<p align="center">
  <strong>Оптический Relay-клиент нового поколения для Android с интерфейсом Liquid Glass 2.0 (AGSL) и нативным ядром Citrus</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-6.0.0%20Liquid-38BDF8?style=flat-square" alt="Version 6.0.0" />
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-34D399?style=flat-square" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin%20%2B%20Compose-AGSL%20%2B%20R8-2563EB?style=flat-square" alt="Kotlin Compose AGSL" />
  <img src="https://img.shields.io/badge/License-MIT-64748B?style=flat-square" alt="MIT License" />
</p>

---

**ASTAT для Android** — мобильный клиент в едином оптическом стиле с [десктопной версией ASTAT](https://github.com/TheFunder/ASTAT), построенный на ядре **Citrus (`citrus-core` JNI + `sing-tun`)** и аппаратном интерфейсе **Jetpack Compose + AGSL**.

> [!IMPORTANT]
> Релиз **`6.0.0` «Liquid»** сохраняет `applicationId = "com.remontyash.relay"`, релизную подпись и формат хранилища (`versionCode = 60000..60003` по ABI), поэтому ставится прямо поверх `5.0.x` без потери подписок, узлов и правил Split-Tunneling.

---

## Что нового в `v6.0.0` «Liquid»

### Liquid Glass 2.0 (включён по умолчанию)
- **Честная GPU-оптика (Android 13+ / API 33+):** рифлёное стекло карточек (`FLUTED_GLASS_AGSL`, широкие цилиндрические рёбра с дисперсией), гладкие кристаллические переключатели и орб (`CRYSTAL_LENS_AGSL`) и живая 3D-скульптура (`BACKDROP_SCULPTURE_V2_AGSL`) с мягким цветовым откликом на состояние туннеля.
- **Новый пресет «Астат Obsidian»** по умолчанию + полная совместимость со всеми **12 прежними палитрами** фона; переключиться на классический интерфейс можно в `Настройки → Интерфейс → Liquid Glass 2.0`.
- **Чистая светлая и тёмная темы:** переработанные архитектурные пигменты и AO-тени в светлом режиме (без белёсой дымки), нейтральная тонировка в тёмном и адаптивный `FrostedNavRail` для телефонов и планшетов в landscape.
- **Аккуратная физика и типографика:** шрифт **`Unbounded`** и знак `astat^core`, без ripple-эффектов, `RollingMetricText` (барабанная прокрутка цифр), сглаженный спарклайн `Catmull-Rom` и спокойные замедленные кольца при подключении.
- **Fallback на Android 8–12 / слабых GPU / Battery Saver:** автоматическая деградация без артефактов и с сохранением контраста.

### Оптимизация, батарея и R8
- **Включён R8 (`isMinifyEnabled` + `isShrinkResources`):** релизный APK `arm64-v8a` уменьшен на **10.56 МБ (−11.2%)** до `84.08 МБ` с сохранением всех JNI/serialization-правил.
- **`0.5×` downscale для размытых слоёв фона:** `blurredLayer` и `blurredDeepLayer` обрабатываются в 4 раза меньшим числом пикселей при полном **1:1** разрешении `sourceLayer` для резких рёбер рифлёного стекла.
- **Кэширование эффектов и zero-jitter:** `FlutedEffectCache` и `CrystalEffectCache` пропускают лишние `RenderEffect`/`GraphicsLayer.record(...)`, убраны покадровые аллокации, фоновая анимация автоматически ставится на паузу вне `STARTED` и при `Battery Saver`.

### Безопасность и ядро Citrus
- **Протоколы:** `VLESS` (`REALITY`, `XHTTP`, `Vision`, `gRPC`, `WS`), `Hysteria 2` (`obfs=gecko`, `salamander`), `Trojan`, `Shadowsocks`, `TUIC v5`, `WireGuard`, `AnyTLS`, `SOCKS5`, `HTTP`.
- **Маршрутизация:** компактные бинарные правила **`.mrs`**, EWMA-оценка задержки, режимы «Без РФ», «Список» (только заблокированное), «Global» и «Только РФ», Split-Tunneling по приложениям.
- **Усиленная защита:** единая валидация пользовательских DoH URL (блокировка `localhost`, `.local`, loopback, link-local, `metadata.google.internal`, userinfo и управляющих символов), защита `PROCESS-NAME` от path traversal, `allowBackup="false"`, `cleartextTrafficPermitted="false"`, шифрование бэкапов (`PBKDF2-HMAC-SHA256` 210k + `AES-256-GCM` + AAD), `RECEIVER_NOT_EXPORTED` и `LogSanitizer`.
- **Инструменты:** диагностика **ASTAT Pulse** («До / После»), плитка быстрых настроек (QS Tile) и автообновление через `PackageInstaller`.

---

## Установка

Скачайте подходящий APK со страницы [Releases](https://github.com/TheFunder/ASTAT-Android/releases/latest) и установите поверх текущей версии:

| Файл | Архитектура | `versionCode` | Размер |
|---|---|---:|---:|
| `ASTAT-6.0.0-arm64-v8a-release.apk` | Современные смартфоны (ARM64) | `60003` | `84.08 МБ` |
| `ASTAT-6.0.0-armeabi-v7a-release.apk` | Старые устройства (ARMv7) | `60001` | `78.95 МБ` |
| `ASTAT-6.0.0-x86_64-release.apk` | Эмуляторы / x86_64 | `60002` | `89.67 МБ` |
| `ASTAT-6.0.0-universal-release.apk` | Универсальный APK | `60000` | `246.94 МБ` |

---

## Сборка из исходников

Требования: **JDK 17**, **Android SDK** (`compileSdk 36`, `targetSdk 35`, `minSdk 26`).

```powershell
# 1. Загрузить нативные библиотеки ядра Citrus и базы GeoIP/GeoSite (если ещё не загружены)
powershell -ExecutionPolicy Bypass -File .\scripts\fetch-assets.ps1

# 2. Юнит-тесты и подписанные релизные APK (R8 + shrinkResources)
.\gradlew.bat testDebugUnitTest assembleRelease --no-daemon
```

---

## Лицензия

[MIT](LICENSE) © TheFunder
