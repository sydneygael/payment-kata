package org.kata.payment.infrastructure.adapter.out.ai;

import org.kata.payment.domain.usecase.investigation.RunbookPassage;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public record RunbookCorpus(List<RunbookPassage> passages) {

    private static final String CLASSPATH_PATTERN = "classpath:runbooks/*.md";

    public RunbookCorpus {
        passages = List.copyOf(passages);
    }

    public static RunbookCorpus from(List<Resource> documents) {
        var documentHashes = new HashSet<String>();
        var passages = new LinkedHashMap<String, RunbookPassage>();
        for (var document : documents) {
            var content = read(document);
            if (documentHashes.add(sha256(content))) {
                parse(document.getFilename(), content, passages);
            }
        }
        return new RunbookCorpus(new ArrayList<>(passages.values()));
    }

    public static RunbookCorpus fromClasspath() {
        try {
            var documents = new PathMatchingResourcePatternResolver().getResources(CLASSPATH_PATTERN);
            return from(Arrays.stream(documents)
                    .sorted(Comparator.comparing(Resource::getFilename))
                    .toList());
        } catch (IOException exception) {
            throw new UncheckedIOException("Unable to load runbooks", exception);
        }
    }

    private static void parse(String filename, String content, Map<String, RunbookPassage> passages) {
        var lines = content.lines().toList();
        var title = valueAfter(lines, "# ", filename);
        var version = valueAfter(lines, "Version: ", filename);
        var name = filename.replaceFirst("\\.md$", "");

        String section = null;
        var body = new StringBuilder();
        for (var line : lines) {
            if (line.startsWith("## ")) {
                addPassage(passages, name, title, section, version, body);
                section = line.substring(3).strip();
                body.setLength(0);
            } else if (section != null) {
                body.append(line).append('\n');
            }
        }
        addPassage(passages, name, title, section, version, body);
    }

    private static void addPassage(Map<String, RunbookPassage> passages, String name, String title,
                                   String section, String version, StringBuilder body) {
        if (section == null || body.toString().isBlank()) {
            return;
        }
        var slug = section.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        var sourceId = "runbook:" + name + ":" + version + ":" + slug;
        passages.putIfAbsent(sourceId,
                new RunbookPassage(sourceId, title, section, version, body.toString().strip()));
    }

    private static String valueAfter(List<String> lines, String prefix, String filename) {
        return lines.stream()
                .filter(line -> line.startsWith(prefix))
                .map(line -> line.substring(prefix.length()).strip())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Runbook " + filename + " is missing its '" + prefix.strip() + "' line"));
    }

    private static String read(Resource document) {
        try (var input = document.getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException exception) {
            throw new UncheckedIOException("Unable to read runbook", exception);
        }
    }

    private static String sha256(String content) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
