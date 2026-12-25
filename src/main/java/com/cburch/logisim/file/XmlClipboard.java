/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.file;

import com.cburch.logisim.comp.Component;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.TransformerException;
import org.xml.sax.SAXException;

/**
 * Converts copied components to and from the XML format that is put on the system clipboard, so
 * they can be pasted into another project, also one opened in a different Logisim instance.
 */
public final class XmlClipboard {
  static final String ROOT_ELEMENT = "logisim-components";

  private XmlClipboard() {}

  /** Result of {@link #decode}. */
  public record Decoded(List<Component> components, List<String> unresolved) {}

  /**
   * Encodes components belonging to {@code source}.
   *
   * @throws IOException if the components cannot be encoded
   */
  public static String encode(LogisimFile source, Collection<Component> comps) throws IOException {
    try {
      return XmlWriter.writeComponents(source, source.getLoader(), comps);
    } catch (ParserConfigurationException | TransformerException | LoaderException e) {
      throw new IOException("Cannot encode components for the clipboard", e);
    }
  }

  /**
   * Decodes components for pasting into {@code target}. Components whose library or subcircuit
   * is not available in {@code target} are left out and listed in {@link Decoded#unresolved()}.
   *
   * @throws IOException if {@code xml} is not valid clipboard data
   */
  public static Decoded decode(LogisimFile target, String xml) throws IOException {
    final var unresolved = new ArrayList<String>();
    try {
      final var in = new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
      final var comps =
          new XmlReader(target.getLoader(), null).readComponents(in, target, unresolved);
      return new Decoded(comps, unresolved);
    } catch (SAXException | RuntimeException e) {
      // Any application can offer this data, so it may be invalid in ways a file never is.
      throw new IOException("Cannot decode clipboard data", e);
    }
  }
}
