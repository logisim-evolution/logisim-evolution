/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license.
 */

package com.cburch.logisim.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class BfhDocumentationTest {
  private static final Path DOC_ROOT = Path.of("src", "main", "resources", "doc");
  private static final Path BFH_ROOT = DOC_ROOT.resolve("en/html/libs/bfh");
  private static final Path LIBRARY_SOURCE =
      Path.of("src", "main", "java", "com", "cburch", "logisim", "std", "bfh", "BfhLibrary.java");
  private static final Map<String, String> COMPONENT_PAGES =
      Map.of(
          "BinToBcd", "bin2bcd",
          "BcdToSevenSegmentDisplay", "bcd2sevenseg");
  private static final Map<String, String> TARGET_PAGES =
      Map.of(
          "bfh", "index",
          "bfh_bin2bcd", "bin2bcd",
          "bfh_bcd2sevenseg", "bcd2sevenseg");
  private static final Pattern FACTORY_DESCRIPTION =
      Pattern.compile("new\\s+FactoryDescription\\(\\s*(\\w+)\\.class", Pattern.DOTALL);

  @Test
  void everyRegisteredComponentHasAnEnglishReferencePage() throws Exception {
    final var source = Files.readString(LIBRARY_SOURCE, StandardCharsets.UTF_8);
    final var matcher = FACTORY_DESCRIPTION.matcher(source);
    final var registeredComponents = new TreeSet<String>();
    while (matcher.find()) {
      registeredComponents.add(matcher.group(1));
    }

    assertEquals(
        new TreeSet<>(COMPONENT_PAGES.keySet()),
        registeredComponents,
        "Update the BFH reference when the registered component list changes");
    final var localIndex =
        Files.readString(BFH_ROOT.resolve("index.html"), StandardCharsets.UTF_8);
    final var globalIndex =
        Files.readString(DOC_ROOT.resolve("en/html/libs/index.html"), StandardCharsets.UTF_8);
    for (final var page : COMPONENT_PAGES.values()) {
      final var path = BFH_ROOT.resolve(page + ".html");
      assertTrue(Files.isRegularFile(path), () -> "Missing BFH reference page " + path);
      assertTrue(
          localIndex.contains("href=\"" + page + ".html\""),
          () -> "English BFH index does not link " + page + ".html");
      assertTrue(
          globalIndex.contains("href=\"bfh/" + page + ".html\""),
          () -> "English library index does not link BFH page " + page + ".html");
    }
  }

  @Test
  void englishHelpExposesEveryReferencePage() throws Exception {
    final var contents =
        Files.readString(DOC_ROOT.resolve("en/contents.xml"), StandardCharsets.UTF_8);
    final var map = Files.readString(DOC_ROOT.resolve("map_en.jhm"), StandardCharsets.UTF_8);
    // Ignore commented-out sections of the help tree.
    final var activeContents = contents.replaceAll("(?s)<!--.*?-->", "");

    for (final var target : TARGET_PAGES.entrySet()) {
      assertTrue(
          activeContents.contains("target=\"" + target.getKey() + "\""),
          () -> "English JavaHelp tree does not expose " + target.getKey());
      assertTrue(
          Pattern.compile(
                  "target=\""
                      + Pattern.quote(target.getKey())
                      + "\"\\s+url=\"en/html/libs/bfh/"
                      + Pattern.quote(target.getValue())
                      + "\\.html\"")
              .matcher(map)
              .find(),
          () -> "English JavaHelp map has an incorrect mapping for " + target.getKey());
      assertTrue(
          Files.isRegularFile(BFH_ROOT.resolve(target.getValue() + ".html")),
          () -> "Missing BFH page for " + target.getKey());
    }
  }
}
