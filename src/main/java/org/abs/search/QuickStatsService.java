package org.abs.search;

import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class QuickStatsService {

    public static Document loadQuickStatsDocument(String code, String cycle, Path cacheDir) throws IOException {
        String url = Config.getBaseUrl() + "/" + cycle + "/" + code + "#health";
        Path cacheFile = cacheDir.resolve(code + "_" + cycle + ".html");

        if (Files.exists(cacheFile)) {
            return Jsoup.parse(Files.readString(cacheFile, StandardCharsets.UTF_8), url);
        } else {
            Connection conn = Jsoup.connect(url)
                    .userAgent(Config.getUserAgent())
                    .timeout((int) Duration.ofSeconds(Config.getTimeoutSeconds()).toMillis());
            Document doc = conn.get();
            Files.writeString(cacheFile, doc.html(), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            return doc;
        }
    }

    public static QuickStatsSummary parseSummary(Document doc, String code) {
        try {
            String text = doc.text();
            Matcher matcher = SUMMARY_PATTERN.matcher(text);
            if (!matcher.find()) {
                return new QuickStatsSummary("", "", "", "", "", "");
            }
            String people = cleanNumber(matcher.group(1));
            String maleCount = cleanNumber(matcher.group(2));
            String malePct = matcher.group(3);
            String femaleCount = cleanNumber(matcher.group(4));
            String femalePct = matcher.group(5);
            String medianAge = matcher.group(6);
            return new QuickStatsSummary(people, maleCount, malePct, femaleCount, femalePct, medianAge);
        } catch (Exception e) {
            return new QuickStatsSummary("", "", "", "", "", "");
        }
    }

    public static List<String[]> parseHealthRows(Document doc, String code) {
        Element table = locateHealthTable(doc);
        if (table == null) {
            return Collections.emptyList();
        }

        List<String[]> rows = new ArrayList<>();
        for (Element tr : table.select("tr")) {
            Elements cells = tr.select("th,td");
            if (cells.size() < 7) continue;
            String condition = safe(cells.get(0).text());
            if (condition.isEmpty()) continue;
            rows.add(new String[]{
                    csvEscape(code),
                    csvEscape(clean(condition)),
                    csvEscape(cleanNumber(cells.get(1).text())),
                    csvEscape(cleanPercent(cells.get(2).text())),
                    csvEscape(cleanNumber(cells.get(3).text())),
                    csvEscape(cleanPercent(cells.get(4).text())),
                    csvEscape(cleanNumber(cells.get(5).text())),
                    csvEscape(cleanPercent(cells.get(6).text()))
            });
        }
        return rows;
    }

    public static List<String[]> parseAgeRows(Document doc, String code) {
        Element table = locateAgeTable(doc);
        if (table == null) {
            return Collections.emptyList();
        }

        List<String[]> rows = new ArrayList<>();
        for (Element tr : table.select("tr")) {
            Elements cells = tr.select("th,td");
            if (cells.size() < 3) continue;

            String ageGroup = safe(cells.get(0).text());
            String count = safe(cells.get(1).text());
            String pct = safe(cells.get(2).text());

            if (ageGroup.isEmpty()) continue;
            if (ageGroup.equalsIgnoreCase("Age")) continue;
            if (!(ageGroup.equalsIgnoreCase("Median age")
                    || ageGroup.matches("\\d{1,2}-\\d{1,2} years")
                    || ageGroup.equalsIgnoreCase("85 years and over"))) {
                continue;
            }

            rows.add(new String[]{
                    csvEscape(code),
                    csvEscape(clean(ageGroup)),
                    csvEscape(cleanNumber(count)),
                    csvEscape(cleanPercent(pct))
            });
        }
        return rows;
    }

    public static MaleFemaleCounts parseMaleFemaleFromPeopleTable(Document doc, String code) {
        for (Element table : doc.select("table")) {
            String text = table.text();

            // target the real people/sex table only
            if (!(text.contains("All people") && text.contains("Male") && text.contains("Female"))) {
                continue;
            }

            String maleCount = "";
            String femaleCount = "";

            for (Element tr : table.select("tr")) {
                Elements cells = tr.select("th,td");
                if (cells.size() < 2) continue;

                String rowLabel = safe(cells.get(0).text());
                String rowValue = safe(cells.get(1).text());

                if ("Male".equalsIgnoreCase(rowLabel)) {
                    maleCount = cleanNumber(rowValue);
                } else if ("Female".equalsIgnoreCase(rowLabel)) {
                    femaleCount = cleanNumber(rowValue);
                }
            }

            if (!maleCount.isEmpty() && !femaleCount.isEmpty()) {
                return new MaleFemaleCounts(maleCount, femaleCount);
            }
        }

        return new MaleFemaleCounts("", "");
    }

    public static QuickStatsBundle fetchHealthAndSummary(String code, String cycle, Path cacheDir) throws IOException {
        Document doc = loadQuickStatsDocument(code, cycle, cacheDir);
        QuickStatsSummary summary = parseSummary(doc, code);

        MaleFemaleCounts counts = parseMaleFemaleFromPeopleTable(doc, code);
        if (!counts.maleCount.isEmpty() && !counts.femaleCount.isEmpty()) {
            summary = new QuickStatsSummary(
                    summary.totalPeople,
                    counts.maleCount,
                    summary.malePct,
                    counts.femaleCount,
                    summary.femalePct,
                    summary.medianAge
            );
        }
        // If male/female counts are missing, calculate them from percentages and total peop
        List<String[]> healthRows = parseHealthRows(doc, code);
        List<String[]> ageRows = parseAgeRows(doc, code);
        return new QuickStatsBundle(summary, healthRows, ageRows);
    }

    public static class QuickStatsSummary {
        public final String totalPeople;
        public final String maleCount;
        public final String malePct;
        public final String femaleCount;
        public final String femalePct;
        public final String medianAge;

        public QuickStatsSummary(String totalPeople, String maleCount, String malePct, String femaleCount, String femalePct, String medianAge) {
            this.totalPeople = totalPeople == null ? "" : totalPeople;
            this.maleCount = maleCount == null ? "" : maleCount;
            this.malePct = malePct == null ? "" : malePct;
            this.femaleCount = femaleCount == null ? "" : femaleCount;
            this.femalePct = femalePct == null ? "" : femalePct;
            this.medianAge = medianAge == null ? "" : medianAge;
        }

        public boolean isComplete() {
            return !totalPeople.isEmpty() && !maleCount.isEmpty() && !malePct.isEmpty() && !femaleCount.isEmpty() && !femalePct.isEmpty() && !medianAge.isEmpty();
        }
    }

    public static class QuickStatsBundle {
        public final QuickStatsSummary summary;
        public final List<String[]> healthRows;
        public final List<String[]> ageRows;

        public QuickStatsBundle(QuickStatsSummary summary, List<String[]> healthRows, List<String[]> ageRows) {
            this.summary = summary;
            this.healthRows = healthRows;
            this.ageRows = ageRows;
        }
    }

    public static class MaleFemaleCounts {
        public final String maleCount;
        public final String femaleCount;

        public MaleFemaleCounts(String maleCount, String femaleCount) {
            this.maleCount = maleCount == null ? "" : maleCount;
            this.femaleCount = femaleCount == null ? "" : femaleCount;
        }
    }

    private static final Pattern SUMMARY_PATTERN = Pattern.compile(
            "People\\s+([0-9,]+)\\s+Male(?:\\s+([0-9,]+))?\\s+([0-9.]+)%\\s+Female(?:\\s+([0-9,]+))?\\s+([0-9.]+)%\\s+Median\\s+age\\s+([0-9]+)",
            Pattern.CASE_INSENSITIVE
    );

    private static String cleanNumber(String s) {
        return clean(s).replace(",", "");
    }

    private static String cleanPercent(String s) {
        return clean(s).replace("%", "");
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private static String csvEscape(String v) {
        if (v == null) return "";
        String s = v.trim();
        boolean mustQuote = s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r");
        if (mustQuote) {
            s = s.replace("\"", "\"\"");
            return "\"" + s + "\"";
        }
        return s;
    }

    private static Element locateHealthTable(Document doc) {
        Elements tables = doc.select("table");
        for (Element table : tables) {
            if (table.text().contains("Arthritis") && table.text().contains("Mental health")) {
                return table;
            }
        }
        return null;
    }

    private static Element locateAgeTable(Document doc) {
        for (Element table : doc.select("table")) {
            String text = table.text();

            if (text.contains("0-4 years")
                    && text.contains("85 years and over")
                    && text.contains("Median age")
                    && !text.contains("Arthritis")
                    && !text.contains("Mental health")) {
                return table;
            }
        }
        return null;
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace("\u00A0", " ").trim();
    }

}
