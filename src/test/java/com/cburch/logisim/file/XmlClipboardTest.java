/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.file;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cburch.logisim.circuit.Wire;
import com.cburch.logisim.comp.Component;
import com.cburch.logisim.data.Attribute;
import com.cburch.logisim.data.Location;
import com.cburch.logisim.instance.StdAttr;
import com.cburch.logisim.std.base.Text;
import com.cburch.logisim.std.wiring.Pin;
import com.cburch.logisim.tools.AddTool;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class XmlClipboardTest {

  private static final String SOURCE =
      """
      <?xml version="1.0" encoding="UTF-8" standalone="no"?>
      <project source="4.0.0" version="1.0">
        <lib desc="#Wiring" name="0"/>
        <lib desc="#Gates" name="1"/>
        <main name="main"/>
        <circuit name="main">
          <wire from="(100,100)" to="(150,100)"/>
          <comp lib="0" loc="(100,100)" name="Pin">
            <a name="label" val="in"/>
          </comp>
          <comp lib="1" loc="(200,100)" name="AND Gate">
            <a name="inputs" val="3"/>
          </comp>
          <comp loc="(300,200)" name="sub"/>
        </circuit>
        <circuit name="sub"/>
      </project>
      """;

  private static final String TARGET_WITHOUT_GATES =
      """
      <?xml version="1.0" encoding="UTF-8" standalone="no"?>
      <project source="4.0.0" version="1.0">
        <lib desc="#Wiring" name="0"/>
        <main name="main"/>
        <circuit name="main"/>
      </project>
      """;

  /** Collects errors instead of showing them in a dialog. */
  private static class RecordingLoader extends Loader {
    private final List<String> errors = new ArrayList<>();

    RecordingLoader() {
      super(null);
    }

    @Override
    public void showError(String description) {
      errors.add(description);
    }
  }

  private static LogisimFile load(String xml) throws IOException {
    return load(xml, new Loader(null));
  }

  private static LogisimFile load(String xml, Loader loader) throws IOException {
    final var file =
        LogisimFile.load(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), loader);
    assertNotNull(file);
    return file;
  }

  private static List<Component> mainComponents(LogisimFile file) {
    final var main = file.getCircuit("main");
    final var comps = new ArrayList<Component>(main.getWires());
    comps.addAll(main.getNonWires());
    return comps;
  }

  private static Component find(List<Component> comps, String factoryName) {
    for (final var comp : comps) {
      if (comp.getFactory().getName().equals(factoryName)) return comp;
    }
    return null;
  }

  @Test
  void componentsRoundTripIntoAnotherProject() throws IOException {
    final var source = load(SOURCE);
    final var xml = XmlClipboard.encode(source, mainComponents(source));

    // A separately loaded file stands in for a project open in another Logisim instance.
    final var target = load(SOURCE);
    final var decoded = XmlClipboard.decode(target, xml);
    final var comps = decoded.components();

    assertTrue(decoded.unresolved().isEmpty());
    assertEquals(4, comps.size());

    final var wire = (Wire) find(comps, "Wire");
    assertNotNull(wire);
    assertEquals(Location.create(100, 100, false), wire.getEnd0());
    assertEquals(Location.create(150, 100, false), wire.getEnd1());

    final var pin = find(comps, "Pin");
    assertNotNull(pin);
    assertEquals(Location.create(100, 100, false), pin.getLocation());
    assertEquals("in", pin.getAttributeSet().getValue(StdAttr.LABEL));
    assertTrue(target.getLibrary("Wiring").contains(pin.getFactory()));

    final var gate = find(comps, "AND Gate");
    assertNotNull(gate);
    final var attrs = gate.getAttributeSet();
    assertEquals(3, attrs.getValue(attrs.getAttribute("inputs")));
    assertTrue(target.getLibrary("Gates").contains(gate.getFactory()));

    // Subcircuits are matched by name in the target project.
    final var sub = find(comps, "sub");
    assertNotNull(sub);
    assertSame(target.getCircuit("sub").getSubcircuitFactory(), sub.getFactory());
  }

  @Test
  void componentsMissingInTargetAreReported() throws IOException {
    final var source = load(SOURCE);
    final var xml = XmlClipboard.encode(source, mainComponents(source));

    final var decoded = XmlClipboard.decode(load(TARGET_WITHOUT_GATES), xml);

    assertEquals(List.of("AND Gate", "sub"), decoded.unresolved().stream().sorted().toList());
    assertEquals(2, decoded.components().size());
    assertNotNull(find(decoded.components(), "Pin"));
    assertNotNull(find(decoded.components(), "Wire"));
  }

  @Test
  void otherXmlIsRejected() throws IOException {
    final var target = load(TARGET_WITHOUT_GATES);
    assertThrows(IOException.class, () -> XmlClipboard.decode(target, "<project/>"));
    assertThrows(IOException.class, () -> XmlClipboard.decode(target, "not xml"));
  }

  private static String project(String libs, String circuits) {
    return """
        <?xml version="1.0" encoding="UTF-8" standalone="no"?>
        <project source="4.0.0" version="1.0">
        %s
          <main name="main"/>
          <circuit name="main"/>
        %s
        </project>
        """.formatted(libs, circuits);
  }

  private static final String WIRING = "<lib desc=\"#Wiring\" name=\"0\"/>";
  private static final String WIRING_GATES = WIRING + "<lib desc=\"#Gates\" name=\"1\"/>";

  private static List<String> sortedNames(List<Component> comps) {
    final var names = new ArrayList<String>();
    for (final var comp : comps) names.add(comp.getFactory().getName());
    Collections.sort(names);
    return names;
  }

  @Test
  void oneClipboardPastesIntoSeveralProjects() throws IOException {
    final var source = load(SOURCE);
    final var xml = XmlClipboard.encode(source, mainComponents(source));

    // Has every library and its own "sub" circuit.
    final var full = load(project(WIRING_GATES, "<circuit name=\"sub\"/>"));
    // Has the libraries but no "sub".
    final var noSub = load(project(WIRING_GATES, ""));
    // Only has the Wiring library.
    final var wiringOnly = load(project(WIRING, ""));

    final var intoFull = XmlClipboard.decode(full, xml);
    assertTrue(intoFull.unresolved().isEmpty());
    assertEquals(List.of("AND Gate", "Pin", "Wire", "sub"), sortedNames(intoFull.components()));
    assertSame(
        full.getCircuit("sub").getSubcircuitFactory(), find(intoFull.components(), "sub").getFactory());

    final var intoNoSub = XmlClipboard.decode(noSub, xml);
    assertEquals(List.of("sub"), intoNoSub.unresolved());
    assertEquals(List.of("AND Gate", "Pin", "Wire"), sortedNames(intoNoSub.components()));

    final var intoWiringOnly = XmlClipboard.decode(wiringOnly, xml);
    assertEquals(List.of("AND Gate", "sub"), intoWiringOnly.unresolved().stream().sorted().toList());
    assertEquals(List.of("Pin", "Wire"), sortedNames(intoWiringOnly.components()));

    // Every paste gets its own components, even into the same project. Wires are immutable and
    // shared through a cache, so only their value is compared.
    final var again = XmlClipboard.decode(full, xml);
    assertEquals(find(intoFull.components(), "Wire"), find(again.components(), "Wire"));
    for (final var name : List.of("Pin", "AND Gate", "sub")) {
      assertNotSame(find(intoFull.components(), name), find(again.components(), name));
      assertNotSame(
          find(intoFull.components(), name).getAttributeSet(),
          find(again.components(), name).getAttributeSet());
    }
    assertEquals(sortedNames(intoFull.components()), sortedNames(again.components()));

    // Editing one pasted copy leaves the other one alone.
    final var pin = find(intoFull.components(), "Pin");
    pin.getAttributeSet().setValue(StdAttr.LABEL, "changed");
    assertEquals("in", find(again.components(), "Pin").getAttributeSet().getValue(StdAttr.LABEL));
  }

  @Test
  void everyBuiltinComponentRoundTrips() throws IOException {
    final var libs = new StringBuilder();
    final var probe = new Loader(null);
    var index = 0;
    for (final var lib : probe.getBuiltin().getLibraries()) {
      libs.append("<lib desc=\"").append(probe.getDescriptor(lib))
          .append("\" name=\"").append(index++).append("\"/>");
    }
    final var source = load(project(libs.toString(), ""));
    final var target = load(project(libs.toString(), ""));

    final var comps = new ArrayList<Component>();
    var x = 0;
    for (final var lib : source.getLibraries()) {
      for (final var tool : lib.getTools()) {
        if (tool instanceof AddTool addTool) {
          final var factory = addTool.getFactory();
          x += 200;
          comps.add(factory.createComponent(Location.create(x, 1000, false),
              factory.createAttributeSet()));
        }
      }
    }
    assertTrue(comps.size() > 100, "expected the builtin libraries to offer many components");

    final var decoded = XmlClipboard.decode(target, XmlClipboard.encode(source, comps));
    assertTrue(decoded.unresolved().isEmpty(), "unresolved: " + decoded.unresolved());
    // Text with empty text is not saved, like in a .circ file.
    final var expected = comps.stream()
        .filter(c -> !(c.getFactory() instanceof Text))
        .toList();
    assertEquals(expected.size(), decoded.components().size());

    for (final var original : expected) {
      Component copy = null;
      for (final var c : decoded.components()) {
        if (c.getLocation().equals(original.getLocation())) copy = c;
      }
      assertNotNull(copy, "missing " + original.getFactory().getName());
      assertEquals(original.getFactory().getName(), copy.getFactory().getName());
      final var origAttrs = original.getAttributeSet();
      final var copyAttrs = copy.getAttributeSet();
      for (final var attrBase : origAttrs.getAttributes()) {
        if (!origAttrs.isToSave(attrBase)) continue;
        @SuppressWarnings("unchecked")
        final var attr = (Attribute<Object>) attrBase;
        final var copyAttr = copyAttrs.getAttribute(attr.getName());
        assertNotNull(copyAttr, original.getFactory().getName() + "." + attr.getName());
        final var a = origAttrs.getValue(attr);
        final var b = copyAttrs.getValue(copyAttr);
        assertEquals(
            a == null ? null : attr.toStandardString(a),
            b == null ? null : attr.toStandardString(b),
            original.getFactory().getName() + "." + attr.getName());
      }
    }
  }

  @Test
  void specialCharactersSurvive() throws IOException {
    final var source = load(project(WIRING + "<lib desc=\"#Base\" name=\"1\"/>", ""));
    final var pinAttrs = Pin.FACTORY.createAttributeSet();
    final var label = "a<b & c>\"d\" '中文' ü";
    pinAttrs.setValue(StdAttr.LABEL, label);
    final var textAttrs = Text.FACTORY.createAttributeSet();
    final var text = "line 1\nline <2> & more";
    textAttrs.setValue(Text.ATTR_TEXT, text);
    final var comps = List.<Component>of(
        Pin.FACTORY.createComponent(Location.create(10, 10, false), pinAttrs),
        Text.FACTORY.createComponent(Location.create(100, 100, false), textAttrs));

    final var decoded = XmlClipboard.decode(
        load(project(WIRING + "<lib desc=\"#Base\" name=\"1\"/>", "")),
        XmlClipboard.encode(source, comps));
    assertEquals(label, find(decoded.components(), "Pin").getAttributeSet().getValue(StdAttr.LABEL));
    assertEquals(text, find(decoded.components(), "Text").getAttributeSet().getValue(Text.ATTR_TEXT));
  }

  @Test
  void emptySelectionGivesEmptyPaste() throws IOException {
    final var source = load(SOURCE);
    final var decoded = XmlClipboard.decode(load(SOURCE), XmlClipboard.encode(source, List.of()));
    assertTrue(decoded.components().isEmpty());
    assertTrue(decoded.unresolved().isEmpty());
  }

  @Test
  void brokenEntriesAreSkipped() throws IOException {
    final var xml = """
        <logisim-components source="5.2.0">
          <lib desc="#Wiring" name="0"/>
          <wire from="(10,10)" to="(10,10)"/>
          <wire from="(10,10)" to="nowhere"/>
          <wire from="(10,10)" to="(50,10)"/>
          <comp lib="0" name="Pin"/>
          <comp lib="7" loc="(20,20)" name="Pin"/>
          <comp lib="0" loc="(30,30)" name="No Such Thing"/>
          <comp lib="0" loc="(40,40)" name="Pin"/>
        </logisim-components>
        """;
    final var decoded = XmlClipboard.decode(load(TARGET_WITHOUT_GATES), xml);
    assertEquals(List.of("Pin", "Wire"), sortedNames(decoded.components()));
    assertEquals(List.of("No Such Thing", "Pin", "Pin"), decoded.unresolved().stream().sorted().toList());
  }

  @Test
  void invalidValuesOnlySkipTheirComponent() throws IOException {
    // The ROM does not expect empty contents and fails with a NullPointerException.
    final var xml = """
        <logisim-components source="5.2.0">
          <lib desc="#Wiring" name="0"/>
          <lib desc="#Memory" name="1"/>
          <comp lib="1" loc="(100,100)" name="ROM"><a name="contents" val=""/></comp>
          <comp lib="0" loc="(40,40)" name="Pin"/>
        </logisim-components>
        """;
    final var target = load(project(WIRING + "<lib desc=\"#Memory\" name=\"9\"/>", ""));
    final var decoded = XmlClipboard.decode(target, xml);
    assertEquals(List.of("Pin"), sortedNames(decoded.components()));
    assertEquals(List.of("ROM"), decoded.unresolved());
  }

  @Test
  void invalidSourceVersionIsRejected() throws IOException {
    final var target = load(TARGET_WITHOUT_GATES);
    assertThrows(
        IOException.class,
        () -> XmlClipboard.decode(target, "<logisim-components source=\"99999999999.0.0\"/>"));
  }

  @Test
  void componentsOfLibraryCircuitAreEncodedWithoutErrors(@TempDir Path dir) throws Exception {
    // The library uses Gates, the project that loads the library does not.
    final var library = dir.resolve("mylib.circ");
    Files.writeString(library, """
        <?xml version="1.0" encoding="UTF-8"?>
        <project source="4.0.0" version="1.0">
          <lib desc="#Gates" name="0"/>
          <main name="part"/>
          <circuit name="part">
            <comp lib="0" loc="(100,100)" name="AND Gate"/>
            <comp loc="(300,100)" name="inner"/>
          </circuit>
          <circuit name="inner"/>
        </project>
        """);
    final var main = dir.resolve("main.circ");
    Files.writeString(main, project(WIRING + "<lib desc=\"file#mylib.circ\" name=\"9\"/>", ""));

    final var loader = new RecordingLoader();
    final var source = loader.openLogisimFile(main.toFile());
    final var loaded = source.getLibraries().stream()
        .filter(LoadedLibrary.class::isInstance)
        .map(l -> (LogisimFile) ((LoadedLibrary) l).getBase())
        .findFirst().orElseThrow();
    final var comps = List.copyOf(loaded.getCircuit("part").getNonWires());
    assertEquals(2, comps.size());
    loader.errors.clear();

    final var xml = XmlClipboard.encode(source, comps);
    assertEquals(List.of(), loader.errors);

    // Back into the same project "inner" is found in the library, "AND Gate" needs Gates.
    assertEquals(List.of("AND Gate"), XmlClipboard.decode(source, xml).unresolved());
    // Another project that only has Gates gets the gate and is told about the rest.
    final var decoded = XmlClipboard.decode(load(project(WIRING_GATES, "")), xml);
    assertEquals(List.of("AND Gate"), sortedNames(decoded.components()));
    assertEquals(List.of("inner"), decoded.unresolved());
  }

  @Test
  void componentOfUnloadedLibraryIsReportedOnPaste() throws IOException {
    final var other = load(SOURCE);
    final var sub = find(mainComponents(other), "sub");
    // "sub" of another project is not known to this one, not even through a library.
    final var loader = new RecordingLoader();
    final var xml = XmlClipboard.encode(load(TARGET_WITHOUT_GATES, loader), List.of(sub));
    assertEquals(List.of(), loader.errors);
    final var target = load(project(WIRING, "<circuit name=\"sub\"/>"));
    final var decoded = XmlClipboard.decode(target, xml);
    assertTrue(decoded.components().isEmpty());
    assertEquals(List.of("sub"), decoded.unresolved());
  }

  @Test
  void missingSourceVersionIsAccepted() throws IOException {
    final var xml = """
        <logisim-components>
          <lib desc="#Wiring" name="0"/>
          <comp lib="0" loc="(40,40)" name="Pin"><a name="label" val="x"/></comp>
        </logisim-components>
        """;
    final var decoded = XmlClipboard.decode(load(TARGET_WITHOUT_GATES), xml);
    assertEquals("x", find(decoded.components(), "Pin").getAttributeSet().getValue(StdAttr.LABEL));
  }

  @Test
  void externalEntitiesAreNotRead() throws IOException {
    final var secret = java.nio.file.Files.createTempFile("clip", ".txt");
    try {
      java.nio.file.Files.writeString(secret, "SECRET");
      final var xml = """
          <?xml version="1.0"?>
          <!DOCTYPE x [<!ENTITY e SYSTEM "%s">]>
          <logisim-components>
            <lib desc="#Wiring" name="0"/>
            <comp lib="0" loc="(40,40)" name="Pin"><a name="label" val="&e;"/></comp>
          </logisim-components>
          """.formatted(secret.toUri());
      final var target = load(TARGET_WITHOUT_GATES);
      try {
        final var decoded = XmlClipboard.decode(target, xml);
        for (final var c : decoded.components()) {
          assertFalse(Objects.toString(c.getAttributeSet().getValue(StdAttr.LABEL)).contains("SECRET"));
        }
      } catch (IOException rejected) {
        // Refusing the document altogether is fine too.
      }
    } finally {
      java.nio.file.Files.deleteIfExists(secret);
    }
  }

  @Test
  void largeSelectionRoundTrips() throws IOException {
    final var source = load(project(WIRING_GATES, ""));
    final var and = ((AddTool) source.getLibrary("Gates").getTool("AND Gate")).getFactory();
    final var comps = new ArrayList<Component>();
    for (var i = 0; i < 2000; i++) {
      final var y = i * 60;
      comps.add(and.createComponent(Location.create(200, y + 30, false), and.createAttributeSet()));
      comps.add(Wire.create(Location.create(100, y + 20, false), Location.create(150, y + 20, false)));
    }
    final var decoded = XmlClipboard.decode(
        load(project(WIRING_GATES, "")), XmlClipboard.encode(source, comps));
    assertTrue(decoded.unresolved().isEmpty());
    assertEquals(4000, decoded.components().size());
  }

  @Test
  void libraryListedTwiceDoesNotShiftOtherLibraries() throws IOException {
    // Opening a file from an older version adds the floating point library a second time.
    final var xml = project(
        "<lib desc=\"#Arithmetic\" name=\"0\"/><lib desc=\"#FPArithmetic\" name=\"1\"/>"
            + "<lib desc=\"#Memory\" name=\"2\"/>", "");
    final var source = load(xml);
    final var fpLibs = source.getLibraries().stream()
        .filter(l -> l.getName().equals("FPArithmetic")).count();
    assertEquals(2, fpLibs, "test assumes the repair duplicates the library");

    final var adder = ((AddTool) source.getLibrary("FPArithmetic").getTool("FPAdder")).getFactory();
    final var register = ((AddTool) source.getLibrary("Memory").getTool("Register")).getFactory();
    final var comps = List.<Component>of(
        adder.createComponent(Location.create(100, 100, false), adder.createAttributeSet()),
        register.createComponent(Location.create(300, 100, false), register.createAttributeSet()));

    final var decoded = XmlClipboard.decode(load(xml), XmlClipboard.encode(source, comps));
    assertTrue(decoded.unresolved().isEmpty(), "unresolved: " + decoded.unresolved());
    assertEquals(List.of("FPAdder", "Register"), sortedNames(decoded.components()));
  }
}
