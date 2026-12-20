package com.remontyash.relay.core

enum class ErrorKind {
    NETWORK,
    SERVER,
    SUBSCRIPTION,
    EMPTY,
    PERMISSION,
    GENERIC,
}

data class HumanizedError(
    val title: String,
    val message: String,
    val kind: ErrorKind,
    val detail: String? = null,
)

object ErrorHumanizer {
    private val HTTP_CODE_REGEX = Regex("""\bHTTP\s*(\d{3})\b""", RegexOption.IGNORE_CASE)
    private val NODE_WORD_REGEX = Regex(
        """(?<!\p{L})(узел|узла|узлу|узлом|узле|узлы|узлов|узлам|узлами|узлах)(?!\p{L})""",
        RegexOption.IGNORE_CASE,
    )

    private fun replaceNodeForms(text: String): String =
        NODE_WORD_REGEX.replace(text) { m ->
            val raw = m.value
            val mapped = when (raw.lowercase()) {
                "узел" -> "сервер"
                "узла" -> "сервера"
                "узлу" -> "серверу"
                "узлом" -> "сервером"
                "узле" -> "сервере"
                "узлы" -> "серверы"
                "узлов" -> "серверов"
                "узлам" -> "серверам"
                "узлами" -> "серверами"
                "узлах" -> "серверах"
                else -> "сервер"
            }
            if (raw.firstOrNull()?.isUpperCase() == true) {
                mapped.replaceFirstChar { it.titlecase() }
            } else {
                mapped
            }
        }

    fun humanize(raw: String?): HumanizedError {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) {
            return HumanizedError(
                title = "Что-то пошло не так",
                message = "Операция не завершилась. Проверьте подключение к сети и попробуйте снова.",
                kind = ErrorKind.GENERIC,
            )
        }

        val lower = text.lowercase()
        val httpCode = HTTP_CODE_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()

        if (httpCode != null) {
            return when {
                httpCode >= 500 -> HumanizedError(
                    title = "Сервер временно недоступен",
                    message = "Сервер подписки вернул внутреннюю ошибку и скоро восстановится. Попробуйте обновить чуть позже.",
                    kind = ErrorKind.SERVER,
                    detail = "HTTP $httpCode",
                )
                httpCode == 401 || httpCode == 403 -> HumanizedError(
                    title = "Доступ к подписке отклонён",
                    message = "Срок действия ссылки истёк или доступ ограничен. Проверьте актуальность подписки у провайдера.",
                    kind = ErrorKind.SUBSCRIPTION,
                    detail = "HTTP $httpCode",
                )
                httpCode == 404 || httpCode == 410 -> HumanizedError(
                    title = "Подписка не найдена",
                    message = "По этому адресу больше нет конфигурации. Проверьте ссылку или вставьте новую.",
                    kind = ErrorKind.SUBSCRIPTION,
                    detail = "HTTP $httpCode",
                )
                httpCode == 429 -> HumanizedError(
                    title = "Слишком частые запросы",
                    message = "Сервер ограничил частоту обновлений. Подождите минуту и повторите попытку.",
                    kind = ErrorKind.SERVER,
                    detail = "HTTP 429",
                )
                else -> HumanizedError(
                    title = "Не удалось загрузить данные",
                    message = "Сервер ответил неожиданно. Проверьте ссылку подписки или попробуйте снова.",
                    kind = ErrorKind.SERVER,
                    detail = "HTTP $httpCode",
                )
            }
        }

        return when {
            lower.contains("unknownhost") ||
                lower.contains("dns") ||
                lower.contains("no address") ||
                lower.contains("network is unreachable") ||
                lower.contains("noroutetohost") ||
                lower.contains("интернет") -> HumanizedError(
                title = "Нет подключения к сети",
                message = "Не удалось связаться с сервером. Проверьте Wi-Fi или мобильный интернет и повторите попытку.",
                kind = ErrorKind.NETWORK,
                detail = text.takeIf { it.length <= 72 },
            )

            lower.contains("timeout") ||
                lower.contains("timed out") ||
                lower.contains("тайм-аут") -> HumanizedError(
                title = "Превышено время ожидания",
                message = "Сервер отвечает слишком долго. Возможно, мешает текущее соединение или перегрузка сети.",
                kind = ErrorKind.NETWORK,
                detail = text.takeIf { it.length <= 72 },
            )

            lower.contains("ssl") ||
                lower.contains("tls") ||
                lower.contains("cert") -> HumanizedError(
                title = "Ошибка защищённого соединения",
                message = "Не удалось проверить сертификат сервера. Проверьте системное время или параметры сети.",
                kind = ErrorKind.NETWORK,
                detail = text.takeIf { it.length <= 72 },
            )

            lower.contains("валидные серверы не найдены") ||
                NODE_WORD_REGEX.containsMatchIn(lower) && lower.contains("не найден") ||
                lower.contains("не найдены") ||
                lower.contains("подписк") && lower.contains("пуст") -> HumanizedError(
                title = "Подписка не содержит серверов",
                message = "Подписка открылась, но список серверов пуст или имеет неподдерживаемый формат. Попробуйте обновить её позже.",
                kind = ErrorKind.SUBSCRIPTION,
            )

            lower.contains("разрешен") ||
                lower.contains("permission") ||
                lower.contains("uac") -> HumanizedError(
                title = "Требуется разрешение",
                message = "Подтвердите системный запрос на запуск туннеля, чтобы ASTAT смог направлять трафик.",
                kind = ErrorKind.PERMISSION,
            )

            lower.contains("добавьте сервер") -> HumanizedError(
                title = "Нет выбранного сервера",
                message = "Добавьте подписку или вставьте ссылку сервера, чтобы начать подключение.",
                kind = ErrorKind.EMPTY,
            )

            else -> HumanizedError(
                title = "Не удалось выполнить операцию",
                message = replaceNodeForms(text),
                kind = ErrorKind.GENERIC,
            )
        }
    }
}
