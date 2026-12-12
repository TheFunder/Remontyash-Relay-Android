# ASTAT `3.0.0` для Android • Element 85 `[At]`

<p align="center">
  <strong>Сатинированный Frosted Glass Relay-клиент для Android на ядре Citrus и Jetpack Compose (120 Гц)</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-3.0.0-22D3EE?style=flat-square" alt="Version 3.0.0" />
  <img src="https://img.shields.io/badge/Element-85%20At-A78BFA?style=flat-square" alt="85 At" />
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-34D399?style=flat-square" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin%20%2B%20Compose-AGSL%2060%2B%20FPS-7F52FF?style=flat-square" alt="Kotlin Jetpack Compose" />
  <img src="https://img.shields.io/badge/License-MIT-64748B?style=flat-square" alt="MIT License" />
</p>

---

**ASTAT (`85 At`) для Android** — мобильный клиент в едином сатинированном стиле с [десктопной версией ASTAT](https://github.com/TheFunder/Remontyash-Relay), построенный на нативном ядре **Citrus (`citrus-core` JNI + `sing-tun`)** и аппаратном интерфейсе **Jetpack Compose + AGSL**.

> [!IMPORTANT]
> Релиз `3.0.0` сохраняет `applicationId = "com.remontyash.relay"` и формат локального хранилища, поэтому ставится поверх предыдущих версий без удаления ключей, подписок и правил Split-Tunneling.

---

## Возможности v3.0.0

### Frosted Glass 3.0 и производительность ARM Mali / Dimensity 7050
- **Эстетика ColorOS 17:** матовый графит `#11161D`, плоские карточки из сатинированного стекла (`20.dp`), циановый акцент `#22D3EE`, табличные цифры (`tnum`) и лёгкий хаптик на переключателях.
- **Фокусный `1px` RGB-акцент:** отключаемая градиентная обводка только для 4 ключевых точек (главная карточка коннекта, кнопка действия, бейдж `85 At` и активная вкладка навигации).
- **Оптимизация рендеринга:** сохранены изоляция слоёв (`Modifier.graphicsLayer()`), узкие `StateFlow`-селекторы с `collectAsStateWithLifecycle()`, 2-октавный AGSL-шейдер (режимы `Высокое` / `Баланс` / `Лёгкий`), асинхронная загрузка иконок APK через `LruCache` и пауза фоновых циклов при уходе из `STARTED`.

### ASTAT Pulse — диагностика канала «До / После»
- Автоматически измеряет прямой канал устройства (провайдер/страна, Download/Upload Mbps, пинг, джиттер, потери пакетов и доступность `Госуслуги`, `Сбербанк`, `Яндекс`, `YouTube`, `Discord`, `GitHub`, `Telegram DC`) и сравнивает с активным маршрутом `TUN Mode`.
- Выдаёт оценку от `0.0` до `10.0`, находит разблокированные сервисы и генерирует обезличенный текстовый отчёт (`LogSanitizer`) для копирования в один тап.

### Onboarding & What's New
- При чистой установке — 3-шаговый стеклянный мастер с выбором качества графики, вставкой подписки/ключа из буфера обмена и запуском **ASTAT Pulse**.
- При обновлении с версий `< 3.0.0` — компактное окно **«Что нового в ASTAT 3.0»**.

### Ядро Citrus, Split-Tunneling и Безопасность
- **Протоколы:** `VLESS` (`REALITY`, `XHTTP`, `Vision`, `gRPC`, `WS`), `Hysteria 2` (`obfs=gecko`, `salamander`), `Trojan`, `Shadowsocks`, `TUIC`, `WireGuard`, `AnyTLS`, `SOCKS5`, `HTTP`.
- **Защита от утечек:** принудительный захват IPv6 в TUN без `allowBypass()`, DoH DNS без plaintext-утечек, `android:allowBackup="false"`, автоисключение самого пакета из TUN-петли и редактирование секретов в логах.
- **Плитка быстрых настроек (QS Tile):** мгновенный запуск и остановка туннеля из системной шторки Android.
- **Автообновление:** встроенный проверяльщик GitHub Releases со скачиванием APK и установкой через `PackageInstaller`.

---

## Установка

1. Скачайте APK со страницы [Releases](https://github.com/TheFunder/Remontyash-Relay-Android/releases).
2. Установите поверх существующей версии ASTAT / Remontyash Relay (все данные и ключи сохранятся).

---

## Сборка из исходников

Требования: **JDK 17**, **Android SDK** (`compileSdk 35`, `minSdk 26`, `targetSdk 34`).

```powershell
# 1. Загрузить нативные библиотеки ядра Citrus и базы GeoIP/GeoSite
powershell -ExecutionPolicy Bypass -File .\scripts\fetch-assets.ps1

# 2. Юнит-тесты, Android Lint и сборка Debug APK
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug --no-daemon

# 3. Релизный APK (подпись из keystore.properties при наличии)
.\gradlew.bat assembleRelease --no-daemon
```

---

## Лицензия

[MIT](LICENSE) © TheFunder
