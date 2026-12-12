package wanion.unidict.handler;

/*
 * Created by WanionCane(https://github.com/WanionCane).
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import cpw.mods.fml.common.FMLCommonHandler;
import wanion.unidict.UniDict;
import wanion.unidict.common.Reference;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Проверка обновлений по последнему релизу GitHub.
 * <p>
 * Запрос уходит в отдельном демон-потоке, поэтому загрузка не ждёт сеть.
 * Куда попадает результат:
 * <ul>
 *     <li>клиент — сообщение в чат при входе в мир (см. {@link UpdateNoticeHandler});</li>
 *     <li>сервер — строка в консоль, но только после полного запуска
 *     ({@code FMLServerStartedEvent}), чтобы сообщение не терялось среди логов загрузки.</li>
 * </ul>
 * Полностью отключается опцией {@code B:checkForUpdates=false}.
 */
public final class UpdateChecker
{
    private static final String LATEST_RELEASE_API = "https://api.github.com/repos/Max-Haswell/UniDict/releases/latest";
    private static final String RELEASES_PAGE = "https://github.com/Max-Haswell/UniDict/releases";
    private static final int CONNECT_TIMEOUT = 7000;
    private static final int READ_TIMEOUT = 7000;

    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final Pattern MC_PREFIX = Pattern.compile("^\\d+\\.\\d+\\.\\d+-");

    private static volatile boolean started;

    private UpdateChecker()
    {
    }

    /**
     * Запускает фоновую проверку один раз за запуск: на клиенте — после
     * {@code FMLLoadCompleteEvent}, на сервере — после {@code FMLServerStartedEvent}.
     */
    public static void schedule()
    {
        if (started)
            return;
        started = true;
        // Слушатель тиков нужен только клиенту (чат); на сервере сообщение идёт в лог.
        if (FMLCommonHandler.instance().getSide().isClient())
            UpdateNoticeHandler.register();
        final Thread thread = new Thread(UpdateChecker::check, "UniDict update check");
        thread.setDaemon(true);
        thread.start();
    }

    private static void check()
    {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(LATEST_RELEASE_API).openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT);
            connection.setReadTimeout(READ_TIMEOUT);
            connection.setRequestProperty("User-Agent", "UniDict/" + Reference.MOD_VERSION + " update-checker");
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            final int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                // 403 — исчерпан лимит анонимных запросов GitHub, 404 — нет релизов:
                // это не ошибка мода, поэтому пишем только в debug.
                logDebug("GitHub вернул HTTP " + code + " — проверка обновлений пропущена.");
                return;
            }
            final StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null)
                    body.append(line).append('\n');
            }
            final JsonObject release = new JsonParser().parse(body.toString()).getAsJsonObject();
            if (release == null || !release.has("tag_name"))
                return;
            final String tag = release.get("tag_name").getAsString();
            if (!isNewer(tag)) {
                // Обновления нет — в консоль ничего не пишем: пользователь должен видеть
                // только настоящее сообщение о новой версии, а факт успешной проверки
                // остаётся доступен в debug.
                logDebug("Проверка обновлений: установлена актуальная версия UniDict "
                        + shortVersion(Reference.MOD_VERSION) + " (последний релиз " + shortVersion(tag) + ").");
                return;
            }
            final String page = release.has("html_url") && !release.get("html_url").isJsonNull() ? release.get("html_url").getAsString() : RELEASES_PAGE;
            // Уровень WARN, а не INFO: сообщение должны видеть в консоли, а не терять
            // среди строк загрузки. Формат: «версия UniDict: vX (у вас vY) Скачать: URL».
            logWarn("Доступна новая версия UniDict: {} (у вас {}) Скачать: {}",
                    shortVersion(tag), shortVersion(Reference.MOD_VERSION), page);
            if (FMLCommonHandler.instance().getSide().isClient())
                UpdateNoticeHandler.queue(tag, page);
        } catch (Throwable throwable) {
            // Нет сети, прокси, сбой разбора JSON — мод не должен из-за этого падать.
            logDebug("Не удалось проверить обновления: " + throwable);
        } finally {
            if (connection != null)
                connection.disconnect();
        }
    }

    /**
     * Короткая версия для сообщений: {@code 1.7.10-2.9.106} и {@code v2.9.106} → {@code v2.9.106}.
     * Префикс Minecraft и повтор названия мода в строке лога не нужны.
     */
    static String shortVersion(final String version)
    {
        String value = version == null ? "" : version.trim();
        value = MC_PREFIX.matcher(value).replaceFirst("");
        if (value.isEmpty())
            return "v?";
        if (!value.startsWith("v") && !value.startsWith("V"))
            value = "v" + value;
        return value;
    }

    /**
     * Сравнение версий по числовым частям: {@code v2.9.84} новее {@code 1.7.10-2.9.83}.
     * Префикс версии Minecraft и служебные суффиксы игнорируются.
     */
    static boolean isNewer(final String candidateTag)
    {
        final List<Integer> candidate = versionParts(candidateTag);
        final List<Integer> current = versionParts(Reference.MOD_VERSION);
        if (candidate.isEmpty())
            return false;
        for (int i = 0; i < Math.max(candidate.size(), current.size()); i++) {
            final int left = i < candidate.size() ? candidate.get(i) : 0;
            final int right = i < current.size() ? current.get(i) : 0;
            if (left != right)
                return left > right;
        }
        return false;
    }

    private static List<Integer> versionParts(final String version)
    {
        String value = version == null ? "" : version.trim();
        final int dash = value.lastIndexOf('-');
        if (dash >= 0)
            value = value.substring(dash + 1);
        if (value.startsWith("v") || value.startsWith("V"))
            value = value.substring(1);
        final List<Integer> parts = new ArrayList<>();
        final Matcher matcher = DIGITS.matcher(value);
        while (matcher.find()) {
            try {
                parts.add(Integer.parseInt(matcher.group()));
            } catch (NumberFormatException ignored) {
                return parts;
            }
        }
        return parts;
    }

    private static void logInfo(final String message, final Object... arguments)
    {
        if (UniDict.getLogger() != null)
            UniDict.getLogger().info(message, arguments);
    }

    private static void logWarn(final String message, final Object... arguments)
    {
        if (UniDict.getLogger() != null)
            UniDict.getLogger().warn(message, arguments);
    }

    private static void logDebug(final String message)
    {
        if (UniDict.getLogger() != null)
            UniDict.getLogger().debug(message);
    }
}
