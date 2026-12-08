# Remontyash Relay для Android (v2.1.0)

![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-10B981?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-120%20Hz-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Core](https://img.shields.io/badge/Ядро-Citrus%20%2F%20Mihomo-06B6D4?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-34D399?style=flat-square)

**Remontyash Relay** — мобильный VPN-клиент для Android в едином стиле с десктопной версией [Remontyash Relay](https://github.com/TheFunder/Remontyash-Relay), построенный на нативном сетевом ядре **Citrus (Mihomo + sing-tun)** и интерфейсе **Jetpack Compose + AGSL**.

---

## Возможности

- **Нативное ядро Citrus / Mihomo через Android `VpnService` (TUN):**
  - Поддержка **VLESS (REALITY / XHTTP / Vision / gRPC / WS)**, **Hysteria 2 (включая `obfs=gecko`)**, **Trojan**, **Shadowsocks**, **TUIC**, **WireGuard**, **AnyTLS**, **SOCKS5** и **HTTP**.
  - Режим **«Умный обход (Без РФ)»** на базе `GeoIP.dat` и `GeoSite.dat` ([runetfreedom](https://github.com/runetfreedom/russia-v2ray-rules-dat)) с прямым маршрутом для российских доменов и IP.
  - Выбор стека TUN (`gVisor` / `System`), асинхронный старт без блокирующих проверок, безопасная остановка туннеля и автоматический failover по таймауту задержки.
- **Плитка быстрых настроек (Quick Settings):**
  - Монохромный значок для системной шторки Android / ColorOS.
  - Мгновенный запуск и остановка VPN прямо из шторки без открытия окна приложения (UI открывается только при отсутствии системного разрешения `VpnService` или серверов).
- **Универсальный парсер подписок:**
  - Поддержка **Mikan**, **Marzban**, **Remnawave**, **3x-ui**, **Sing-Box JSON**, **Clash YAML**, **Base64** и raw URI, фильтрация, поиск, теги протоколов и массовый автопинг.
- **Автообновление:** при каждом запуске приложение проверяет последний GitHub Release, само скачивает APK внутри приложения и устанавливает его через системный установщик (нужно одно подтверждение Android и разрешение на установку из этого источника).
- **Трафик и Split-Tunneling:**
  - Мониторинг активных соединений и суммарного трафика, гибкое разделение туннелирования по установленным приложениям Android (Whitelist / Blacklist).
- **Фирменный дизайн (120 Гц):**
  - Изумрудно-бирюзовый процедурный AGSL fBm mesh-фон (GPU `RuntimeShader`), физический снегопад с накоплением сугробов, карточки **Frosted Glass**, пружинная физика переходов и интерактивный сегментированный пинг-индикатор.
  - Встроенная кнопка `✦` с мини-играми (**Блок Бласт** с Drag & Drop, превью линий, частицами и комбо-эффектами; **Змейка**) и калькулятором.

---

## Установка

1. Скачайте готовый подписанный APK [`RemontyashRelay-Android.apk`](https://github.com/TheFunder/Remontyash-Relay-Android/releases/latest) со страницы [Releases](https://github.com/TheFunder/Remontyash-Relay-Android/releases).
2. Разрешите установку из неизвестных источников и установите приложение.
3. Добавьте подписку или URI-ссылку на сервер на вкладке **Серверы** и нажмите кнопку подключения (либо используйте плитку **Remontyash Relay** в шторке быстрых настроек).

---

## Замена маскота

Изображение статичного маскота **Рем** хранится в ресурсе `app/src/main/res/drawable/rem.png` — замените этот файл на собственный PNG с альфа-каналом и пересоберите приложение.

---

## Сборка из исходников

Бинарные библиотеки ядра (`libclash.so`, `libbridge.so`) и базы геолокации (`GeoIP.dat`, `GeoSite.dat`) не хранятся в git-репозитории из-за размера (> 50 МБ) и загружаются перед сборкой отдельным скриптом.

### Требования

- **JDK 17**
- **Android SDK** (`compileSdk 35`, `minSdk 26`, `targetSdk 34`)
- Поддерживаемые ABI: `arm64-v8a`, `armeabi-v7a`, `x86_64`

### Шаги сборки (Windows / PowerShell)

```powershell
# 1. Загрузить нативные библиотеки ядра Citrus и базы GeoIP/GeoSite
powershell -ExecutionPolicy Bypass -File .\scripts\fetch-assets.ps1

# 2. Запустить unit-тесты
.\gradlew.bat testDebugUnitTest

# 3. Собрать релизный APK (подпись задаётся через keystore.properties при наличии)
.\gradlew.bat assembleRelease
```

Собранный APK появится в `app\build\outputs\apk\release\`.

---

## Лицензия

[MIT](LICENSE) © TheFunder
