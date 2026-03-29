package org.abs.search;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class AbsQuickStatsBatchExporter {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static long runStartMs;
    private static int totalRequested = 0;
    private static int totalSuccess = 0;
    private static int totalNoTable = 0;
    private static int totalZeroRows = 0;
    private static int totalSkippedInvalid = 0;
    private static int totalErrors = 0;
    private static int totalCacheHits = 0;
    private static int totalDownloads = 0;

    public static void main(String[] args) throws Exception {

        runStartMs = System.currentTimeMillis();
        logStep("ABS QuickStats Batch Exporter started");

        if (args.length == 0) {
            // Check if AREA-HEALTH mode or default POA mode
            logInfo("No program arguments supplied - using default configuration from properties file");
            args = new String[]{"--poa-default"};
        }

        logInfo("Program arguments:");
        for (int i = 0; i < args.length; i++) {
            logInfo("  arg[" + i + "] = " + args[i]);
        }

        try {
            if ("--area-health".equalsIgnoreCase(args[0])) {
                if (args.length < 4) {
                    logError("AREA-HEALTH mode requires: --area-health <area_list.txt> <area_health.csv> <cycle> [typeFilter]");
                    printSummaryAndExit(1);
                    return;
                }
                runAreaHealth(Paths.get(Config.getInputDir(), args[1]), Paths.get(Config.getOutputDir(), args[2]), args[3], args.length > 4 ? args[4] : null);
                logStep("AREA-HEALTH export finished");
                printSummaryAndExit(0);
                return;
            }

            // POA mode with defaults or custom arguments
            String poaInputFile;
            String poaOutputFile;

            if ("--poa-default".equalsIgnoreCase(args[0])) {
                // Use defaults from properties
                poaInputFile = Config.getPoaInputFile();
                poaOutputFile = Config.getPoaHealthOutputFile();
                logInfo("Using default file names from configuration");
            } else if (args.length >= 2) {
                // Use provided arguments
                poaInputFile = args[0];
                poaOutputFile = args[1];
                logInfo("Using file names from command-line arguments");
            } else {
                logError("POA mode requires either: --poa-default OR <postal_codes.txt> <output.csv>");
                printSummaryAndExit(1);
                return;
            }

            Path poaFile = Paths.get(Config.getInputDir(), poaInputFile);
            Path out = Paths.get(Config.getOutputDir(), poaOutputFile);
            Path cache = Paths.get(Config.getCacheDir());
            Files.createDirectories(cache);
            Files.createDirectories(out.getParent());

            if (!Files.exists(poaFile)) {
                logError("POA input file not found: " + poaFile.toAbsolutePath());
                printSummaryAndExit(1);
                return;
            }

            logInfo("POA input file: " + poaFile.toAbsolutePath());
            logInfo("Output CSV    : " + out.toAbsolutePath());
            logInfo("Cache dir     : " + cache.toAbsolutePath());

            List<String> poas = Files.readAllLines(poaFile, StandardCharsets.UTF_8);
            logInfo("Loaded " + poas.size() + " POA entries from file");

            Path demographicsOut = Paths.get(Config.getOutputDir(), "demographics_output.csv");
            Files.createDirectories(demographicsOut.getParent());

            try (BufferedWriter w = Files.newBufferedWriter(out, StandardCharsets.UTF_8);
                BufferedWriter dw = Files.newBufferedWriter(demographicsOut, StandardCharsets.UTF_8)) {
                w.write("POA,TotalPeople,Condition,Area_Count,Area_Percent,VIC_Count,VIC_Percent,AUS_Count,AUS_Percent");                w.newLine();
                dw.write("POA,TotalPeople,MaleCount,MalePct,FemaleCount,FemalePct,MedianAge,AgeGroup,Count,Percent");
                dw.newLine();

                int index = 0;
                for (String poaRaw : poas) {
                    index++;
                    String poa = normalizePoaCode(poaRaw);

                    if (poa == null) {
                        totalSkippedInvalid++;
                        logWarn("Skipping invalid POA at line " + index + ": '" + poaRaw + "'");
                        continue;
                    }

                    totalRequested++;
                    logStep("Processing POA " + poa + " (" + index + "/" + poas.size() + ")");

                    String code = "POA" + poa;
                    try {
                        long t0 = System.currentTimeMillis();
                        QuickStatsService.QuickStatsBundle bundle = QuickStatsService.fetchHealthAndSummary(code, Config.getDefaultCycle(), cache);
                        long took = System.currentTimeMillis() - t0;

                        List<String[]> healthRows = bundle.healthRows;
                        QuickStatsService.QuickStatsSummary s = bundle.summary;

                        if (healthRows.isEmpty()) {
                            logWarn("No health rows returned for " + code + " (took " + took + " ms)");
                        } else {
                            totalSuccess++;
                            logInfo("Extracted " + healthRows.size() + " health rows for " + code + " (took " + took + " ms)");
                        }

                        if (!s.isComplete()) {
                            logWarn("Summary partially missing for " + code + " (People/Male/Female/Median age)");
                        } else {
                            logInfo("Summary for " + code + ": People=" + s.totalPeople + ", Male=" + s.maleCount + " (" + s.malePct + "%), Female=" + s.femaleCount + " (" + s.femalePct + "%), MedianAge=" + s.medianAge);
                        }

                        List<String[]> ageRows = bundle.ageRows;
                        logInfo("Extracted " + ageRows.size() + " age rows for " + code);

                        int wrote = 0;
                        for (String[] h : healthRows) {
                            w.write(csvEscape(code) + ","
                                    + csvEscape(s.totalPeople) + ","
                                    + String.join(",", Arrays.copyOfRange(h, 1, h.length))
                            );
                            w.newLine();
                            wrote++;
                        }
                        w.flush();
                        logInfo("Wrote " + wrote + " health rows to health_conditions_output.csv for " + code);

                        // Write demographics data
                        int demoWrote = 0;
                        for (String[] ageRow : ageRows) {
                            dw.write(csvEscape(code) + ","
                                    + csvEscape(s.totalPeople) + ","
                                    + csvEscape(s.maleCount) + "," // MaleCount
                                    + csvEscape(s.malePct) + "," // MalePct
                                    + csvEscape(s.femaleCount) + "," // FemaleCount
                                    + csvEscape(s.femalePct) + "," // FemalePct
                                    + csvEscape(s.medianAge) + ","
                                    + ageRow[1] + "," // AgeGroup
                                    + ageRow[2] + "," // Count
                                    + ageRow[3]   // Percent
                            );
                            dw.newLine();
                            demoWrote++;
                        }
                        dw.flush();
                        logInfo("Wrote " + demoWrote + " demographics rows to demographics_output.csv for " + code);

                    } catch (Exception e) {
                        totalErrors++;
                        logError("Failed POA " + poa + " due to: " + e.getClass().getSimpleName() + " - " + e.getMessage());
                    }

                    sleepWithLog();
                }
            }

            logStep("POA export finished");
            printSummaryAndExit(0);

        } catch (Exception e) {
            totalErrors++;
            logError("Fatal error: " + e.getClass().getSimpleName() + " - " + e.getMessage());
            printSummaryAndExit(1);
        }
    }

    static void runAreaHealth(Path areaFile, Path out, String cycle, String type) throws Exception {
        logStep("AREA-HEALTH mode started");
        logInfo("Census cycle : " + cycle);
        logInfo("Type filter  : " + (type == null ? "NONE (all types)" : type));

        Path cache = Paths.get(Config.getCacheDir());
        Files.createDirectories(cache);
        Files.createDirectories(out.getParent());

        if (!Files.exists(areaFile)) {
            logError("Area input file not found: " + areaFile.toAbsolutePath());
            return;
        }

        logInfo("Area input file: " + areaFile.toAbsolutePath());
        logInfo("Output CSV     : " + out.toAbsolutePath());
        logInfo("Cache dir      : " + cache.toAbsolutePath());

        List<String> areas = Files.readAllLines(areaFile, StandardCharsets.UTF_8);
        logInfo("Loaded " + areas.size() + " area entries from file");

        try (BufferedWriter w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            w.write("Query,Type,Code,Condition,Area_Count,Area_Percent,VIC_Count,VIC_Percent,AUS_Count,AUS_Percent,TotalPeople,MalePct,FemalePct,MedianAge");
            w.newLine();

            int aIndex = 0;
            for (String areaRaw : areas) {
                aIndex++;
                String area = (areaRaw == null) ? "" : areaRaw.trim();

                if (area.isEmpty()) {
                    totalSkippedInvalid++;
                    logWarn("Skipping empty area at line " + aIndex);
                    continue;
                }

                logStep("Searching area: '" + area + "' (" + aIndex + "/" + areas.size() + ")");

                List<AreaSearchResult> matches;
                try {
                    long t0 = System.currentTimeMillis();
                    matches = AbsAreaSearchClient.search(area, cycle);
                    long took = System.currentTimeMillis() - t0;
                    logInfo("Area search returned " + matches.size() + " match(es) for '" + area + "' (took " + took + " ms)");
                } catch (Exception e) {
                    totalErrors++;
                    logError("Area search failed for '" + area + "': " + e.getMessage());
                    continue;
                }

                if (matches.isEmpty()) {
                    logWarn("No matches found for area '" + area + "'");
                    continue;
                }

                int mIndex = 0;
                for (AreaSearchResult r : matches) {
                    mIndex++;

                    if (r == null || r.code == null || r.code.trim().isEmpty()) {
                        totalSkippedInvalid++;
                        logWarn("Skipping match with empty code for area '" + area + "'");
                        continue;
                    }

                    if (type != null && (r.type == null || !type.equalsIgnoreCase(r.type))) {
                        logInfo("Skipping code " + r.code + " (type=" + r.type + "), filter=" + type);
                        continue;
                    }

                    String code = r.code.trim();

                    totalRequested++;
                    logStep("Fetching health + summary for " + code + " (" + mIndex + "/" + matches.size() + ") | type=" + r.type);

                    try {
                        long t0 = System.currentTimeMillis();
                        QuickStatsService.QuickStatsBundle bundle = QuickStatsService.fetchHealthAndSummary(code, cycle, cache);
                        long took = System.currentTimeMillis() - t0;

                        List<String[]> healthRows = bundle.healthRows;
                        QuickStatsService.QuickStatsSummary s = bundle.summary;

                        if (healthRows.isEmpty()) {
                            logWarn("No health rows returned for " + code + " (took " + took + " ms)");
                        } else {
                            totalSuccess++;
                            logInfo("Extracted " + healthRows.size() + " health rows for " + code + " (took " + took + " ms)");
                        }

                        if (!s.isComplete()) {
                            logWarn("Summary partially missing for " + code + " (People/Male/Female/Median age)");
                        } else {
                            logInfo("Summary for " + code + ": People=" + s.totalPeople + ", Male=" + s.maleCount + " (" + s.malePct + "%), Female=" + s.femaleCount + " (" + s.femalePct + "%), MedianAge=" + s.medianAge);
                        }

                        int wrote = 0;
                        for (String[] h : healthRows) {
                            w.write(csvEscape(area) + "," + csvEscape(r.type) + "," + csvEscape(code) + ","
                                    + String.join(",", Arrays.copyOfRange(h, 1, h.length)) // Condition..AUS_Percent
                                    + "," + csvEscape(s.totalPeople)
                                    + "," + csvEscape(s.malePct)
                                    + "," + csvEscape(s.femalePct)
                                    + "," + csvEscape(s.medianAge)
                            );
                            w.newLine();
                            wrote++;
                        }
                        w.flush();
                        logInfo("Wrote " + wrote + " rows to area_health.csv for " + code);

                    } catch (Exception e) {
                        totalErrors++;
                        logError("Failed code " + code + " due to: " + e.getClass().getSimpleName() + " - " + e.getMessage());
                    }

                    sleepWithLog();
                }
            }
        }
    }

    private static String normalizePoaCode(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return null;
        if (trimmed.startsWith("POA") && trimmed.length() == 7 && trimmed.substring(3).matches("\\d{4}")) {
            return trimmed.substring(3);
        }
        if (trimmed.matches("\\d{4}")) {
            return trimmed;
        }
        return null;
    }

    static void sleepWithLog() {
        int ms = ThreadLocalRandom.current().nextInt(Config.getSleepMinMs(), Config.getSleepMaxMs());
        logInfo("Sleeping " + ms + " ms (rate limit)");
        try { Thread.sleep(ms); } catch (Exception ignored) {}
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

    private static void printSummaryAndExit(int exitCode) {
        long elapsedMs = System.currentTimeMillis() - runStartMs;

        System.out.println("==================================================");
        System.out.println("[SUMMARY] " + nowTs());
        System.out.println("Elapsed (ms)        : " + elapsedMs);
        System.out.println("Requested items     : " + totalRequested);
        System.out.println("Success items       : " + totalSuccess);
        System.out.println("No-table items      : " + totalNoTable);
        System.out.println("Zero-rows items     : " + totalZeroRows);
        System.out.println("Invalid skipped     : " + totalSkippedInvalid);
        System.out.println("Errors              : " + totalErrors);
        System.out.println("Cache hits          : " + totalCacheHits);
        System.out.println("Downloads           : " + totalDownloads);
        System.out.println("==================================================");
        if (exitCode != 0) System.exit(exitCode);
    }

    private static String nowTs() {
        return LocalDateTime.now().format(TS);
    }

    private static void logInfo(String msg) {
        System.out.println(tsPrefix("[INFO ] ") + msg);
    }

    private static void logWarn(String msg) {
        System.out.println(tsPrefix("[WARN ] ") + msg);
    }

    private static void logError(String msg) {
        System.out.println(tsPrefix("[ERROR] ") + msg);
    }

    private static void logStep(String msg) {
        System.out.println("--------------------------------------------------");
        System.out.println(tsPrefix("[STEP ] ") + msg);
    }

    private static String tsPrefix(String level) {
        return "[" + nowTs() + "] " + level;
    }
}
