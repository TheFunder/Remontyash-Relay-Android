# Changelog — ASTAT Android

## [3.1.0] — 2026-12-13 • Element 85 `[At]`

### Инженерный редизайн UI и Ripple-анимация
- **Архитектурный фон (`ArchitecturalBackdrop`):** удалены AGSL-пятна (`LivingBackdrop`), снег (`SnowOverlay.kt`) и RGB-радужные рамки; применён монолитный фон `#0B0E14` с тонкой `24.dp` микро-сеткой и мягким 5% радиальным циановым свечением при `~0%` нагрузке на GPU в простое.
- **Концентрический Ripple при подключении:** из геометрического центра кнопки подключения на `Canvas` расходятся 3 концентрических кольца (`1.5.dp`, `#22D3EE`, `1.4s`, `CubicBezierEasing(0.16f, 1f, 0.3f, 1f)`), а в состоянии `Connected` работает спокойное `3.5s` дыхание кольца с привязкой к `repeatOnLifecycle(STARTED)`.
- **Строгая геометрия и плотный Bento-экран:** скругления `12.dp` (карточки/модалки) и `8.dp` (строки/кнопки/инпуты), матовые поверхности `#11161F` / `#161C27`, компактный блок переключателей с `1.dp` разделителями и табличные цифры (`tnum`) для счётчиков, портов и пинга.

### Зачистка и исправления аудита
- Удалены `SnowOverlay.kt`, `rem.png` и неиспользуемый `setTunMode` в `RelayViewModel.kt`.
- Вынесены `Regex`-шаблоны `Formatters` в `private val` константы (`Models.kt`), добавлена дедупликация ID узлов между подписками (`SubscriptionParser.scopeNodesToSubscription`), убрано слово «VPN» из пользовательских подписей в `TrafficScreen.kt`.

## [3.0.3] — 2026-12-13 • Element 85 `[At]`

### Сетевое ядро, Always-On VPN и JNI
- Реализована поддержка системного запуска Always-On VPN (`VpnService.SERVICE_INTERFACE` / `intent == null`) без краша `ForegroundServiceDidNotStartInTimeException`.
- Сериализован `onDestroy()` через `coreLock`, владение TUN FD передаётся до `startTun` (исключён double-close `fdsan`), атомарные `.update` обновления состояния и логов.
- Переход на `registerDefaultNetworkCallback` с вызовом `setUnderlyingNetworks`, закрытием старых соединений при смене сети и корректным форматом IPv6 DNS (`[ip]:53` без `%zone`).
- Убран `setMetered(false)`, удалён дублирующий `fallback` в `CitrusConfigBuilder`, `nameserver-policy` для `geosite:category-ru` применяется только в `ALL_EXCEPT_RU`.

### Производительность, Pulse, парсеры и безопасность
- Перенос чтения/сохранения состояния, выбора сервера, парсинга импорта и `GeoDatabaseManager.getStatus` с `Dispatchers.Main` на `Dispatchers.IO` с debounce и `apply()`.
- `PulseEngine`: кооперативная отмена (`executeCancellable` + `.callTimeout(5s)` + корректный проброс `CancellationException`) и исправление ложного штрафа RU-пинга при `baseline == null`.
- `SnowOverlay`: исправлены пороги слоёв для `POOL_SIZE = 100` и закешированы градиентные `Brush` вне `onDraw`; подписка на `logs` перенесена с корня `MainActivity` в `SettingsScreen`.
- Отключён глобальный cleartext HTTP (`usesCleartextTraffic="false"`), запрещены HTTPS→HTTP редиректы, добавлен лимит глубины рекурсии YAML (`8`), allowlist полей `rawProxyConfigJson`, переименование зарезервированных имён, проверка домена/размера и отмена `PackageInstaller.Session` в `AppUpdater`.

## [3.0.2] — 2026-12-13 • Element 85 `[At]`

### Обновление иконок приложения
- Обновлены все ресурсы иконок `mipmap-*` (`ic_launcher`, `ic_launcher_round`) и адаптивная иконка (`mipmap-anydpi-v26` + `drawable-nodpi/ic_launcher_foreground.png` на фоне `#11161D`) с очищенной монограммой ASTAT (`#22D3EE`) и корректным отступом safe-zone.

## [3.0.1] — 2026-12-13 • Element 85 `[At]`

### Frosted Glass 3.0.1
- Убрана постоянная бирюзовая заливка в статусе `Connected` (`LivingBackdrop.kt`): фон всегда следует за выбранным пресетом и `#11161D`, а при подключении запускается **1.8-секундная** изумрудно-бирюзовая световая волна.
- Тёмные контрастные карточки (`Color(0xC70F141C)` / `0xB8141A23`), удалены грязные тени `shadowElevation`, выровнены радиусы (`20.dp` / `14.dp`) и задан единый читаемый серый цвет вторичного текста `#A3B1C6`.

### ASTAT Pulse 3.0.1 (3–5 сек)
- Удалён «Полный тест» с авторазрывом соединения — оставлены только две ручные кнопки: **«Замерить прямой канал (До)»** и **«Замерить активный маршрут (После)»**.
- Удалён `sberbank.ru` (ложные красные статусы из-за сертификатов Минцифры); для РФ проверяются `Госуслуги` (`esia.gosuslugi.ru`), `Яндекс` и `VK`.
- Параллельный опрос сервисов (`coroutineScope` + `async` + `awaitAll`), жёсткие таймауты (`1500ms`/`2000ms`), прогрев TLS перед серией из 5 замеров пинга и 3 параллельных потока замера скорости на 2.5 с (`Yandex` / `Selectel` / `Cloudflare`).

## [3.0.0] — 2026-12-13 • Element 85 `[At]`

### Главные нововведения
- **Дизайн-система Frosted Glass 3.0:**
  - Палитра `#11161D` Satin Graphite + циановый акцент `#22D3EE`, плоские карточки `20.dp`, табличные цифры `tnum`, упругий хаптик и отключаемая `1px` RGB-обводка на 4 главных элементах.
  - Сохранены все оптимизации GPU под ARM Mali / Dimensity 7050 (`GraphicsQuality` режимы `Высокое` / `Баланс` / `Лёгкий`, `Modifier.graphicsLayer()`, узкие слайсы `StateFlow`, `LruCache` иконок APK).
- **ASTAT Pulse («До / После»)** (`core/PulseEngine.kt`, `OnboardingAndPulseModals.kt`):
  - Полноценный нативный OkHttp/TCP бенчмарк прямого канала и активного туннеля (Download/Upload, Ping/Jitter/Loss, матрица РФ/Global сервисов) с 10-балльной оценкой, контекстными кнопками и обезличенным отчётом.
- **Onboarding & What's New:**
  - Раздельное поведение для чистых установок (3-шаговый онбординг с буфером обмена) и мигрирующих пользователей с `< 3.0.0` (окно «Что нового»).
- **Zero-VPN брендинг и бесшовное обновление:**
  - Видимый UI и уведомления переведены на терминологию `ASTAT`, `Relay`, `TUN Mode`.
  - Сохранён `applicationId = "com.remontyash.relay"` для бесшовного обновления поверх `2.x`.

## [2.1.2]
- Ребрендинг в `ASTAT` (`85 At`), оптимизация AGSL/рендеринга для ARM Mali, защита от IPv6/DNS утечек и `LogSanitizer`.
