package org.abs.search;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Connection;
import org.jsoup.Jsoup;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;

public class AbsAreaSearchClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static List<AreaSearchResult> search(String area, String cycle) {

        if (area == null || area.trim().isEmpty()) {
            logWarn("Empty area name supplied – skipping search");
            return Collections.emptyList();
        }

        try {
            String q = URLEncoder.encode(area, StandardCharsets.UTF_8);
            String url = Config.getSearchUrl() + "?query=" + q + "&cycle=" + cycle;

            logInfo("AREA SEARCH started");
            logInfo("Area  : '" + area + "'");
            logInfo("Cycle : " + cycle);
            logInfo("URL   : " + url);

            long start = System.currentTimeMillis();

            Connection.Response r = Jsoup.connect(url)
                    .userAgent(Config.getUserAgent())
                    .timeout((int) Duration.ofSeconds(Config.getTimeoutSeconds()).toMillis())
                    .ignoreContentType(true)
                    .execute();

            long took = System.currentTimeMillis() - start;

            int status = r.statusCode();
            logInfo("HTTP status: " + status + " (took " + took + " ms)");

            if (status != 200) {
                logWarn("Non-200 HTTP response for area '" + area + "'");
                return Collections.emptyList();
            }

            String body = r.body();
            if (body == null || body.isBlank()) {
                logWarn("Empty response body for area '" + area + "'");
                return Collections.emptyList();
            }

            List<AreaSearchResult> results =
                    MAPPER.readValue(body, new TypeReference<List<AreaSearchResult>>() {});

            logInfo("Parsed " + results.size() + " search result(s) for area '" + area + "'");

            for (int i = 0; i < results.size(); i++) {
                AreaSearchResult res = results.get(i);
                logInfo("  [" + (i + 1) + "] code=" + res.code
                        + ", type=" + res.type
                        + ", label=" + res.geographyLabel);
            }

            return results;

        } catch (Exception e) {
            logError("AREA SEARCH failed for '" + area + "' : "
                    + e.getClass().getSimpleName() + " - " + e.getMessage());
            return Collections.emptyList();
        }
    }

    /* ===================== LOGGING ===================== */

    private static void logInfo(String msg) {
        System.out.println(ts() + " [INFO ] " + msg);
    }

    private static void logWarn(String msg) {
        System.out.println(ts() + " [WARN ] " + msg);
    }

    private static void logError(String msg) {
        System.out.println(ts() + " [ERROR] " + msg);
    }

    private static String ts() {
        return "[" + LocalDateTime.now().format(TS) + "]";
    }
}
