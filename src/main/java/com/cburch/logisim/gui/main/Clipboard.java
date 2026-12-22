/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.main;

import com.cburch.logisim.comp.Component;
import com.cburch.logisim.data.AttributeSet;
import com.cburch.logisim.file.XmlClipboard;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.util.PropertyChangeWeakSupport;
import java.awt.HeadlessException;
import java.awt.Toolkit;
import java.awt.datatransfer.ClipboardOwner;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.beans.PropertyChangeListener;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copied canvas components. They are kept on the system clipboard, so whatever is copied last,
 * in Logisim or in another application, is what gets pasted. Other Logisim instances receive the
 * components as XML. When the clipboard still holds what this instance copied, the copied objects
 * are used directly, so pasting within one instance works as before.
 */
class Clipboard {
  public static final String CONTENTS_PROPERTY = "contents";

  static final DataFlavor COMPONENTS_FLAVOR =
      new DataFlavor(
          "application/x-logisim-evolution-components; class=java.io.InputStream",
          "Logisim-evolution components");

  private static final Logger logger = LoggerFactory.getLogger(Clipboard.class);
  private static final PropertyChangeWeakSupport propertySupport =
      new PropertyChangeWeakSupport(Clipboard.class);

  // Last contents set by this instance.
  private static Clipboard current = null;
  // What this instance put on the system clipboard, or null once something else has replaced it.
  private static Contents ownContents = null;
  //
  // instance variables and methods
  //
  private final HashSet<Component> components;
  private final List<String> unresolved;
  private final String xml;
  private AttributeSet oldAttrs;
  private AttributeSet newAttrs;

  /*
   * This function is in charge of copy paste.
   * Now the tunnels' labels are not cleared except if it is requested to.
   */
  private Clipboard(Project proj, Selection sel, AttributeSet viewAttrs) {
    components = new HashSet<>();
    unresolved = List.of();
    oldAttrs = null;
    newAttrs = null;
    for (final var base : sel.getComponents()) {
      final var baseAttrs = base.getAttributeSet();
      final var copyAttrs = (AttributeSet) baseAttrs.clone();

      final var copy = base.getFactory().createComponent(base.getLocation(), copyAttrs);
      components.add(copy);
      if (baseAttrs == viewAttrs) {
        oldAttrs = baseAttrs;
        newAttrs = copyAttrs;
      }
    }
    String encoded = null;
    try {
      encoded = XmlClipboard.encode(proj.getLogisimFile(), components);
    } catch (IOException e) {
      // Pasting in this instance still works, only other instances won't see the components.
      logger.warn("Cannot export copied components to the system clipboard", e);
    }
    xml = encoded;
  }

  private Clipboard(Collection<Component> comps, List<String> unresolved, String xml) {
    this.components = new HashSet<>(comps);
    this.unresolved = List.copyOf(unresolved);
    this.xml = xml;
  }

  //
  // PropertyChangeSource methods
  //
  public static void addPropertyChangeListener(PropertyChangeListener listener) {
    propertySupport.addPropertyChangeListener(listener);
  }

  public static void addPropertyChangeListener(
      String propertyName, PropertyChangeListener listener) {
    propertySupport.addPropertyChangeListener(propertyName, listener);
  }

  /**
   * Returns the components on the system clipboard, read for pasting into {@code proj}, or null
   * if the clipboard holds something else.
   */
  public static Clipboard get(Project proj) {
    final var sysClip = getSystemClipboard();
    if (sysClip == null) return current;
    try {
      final var contents = sysClip.getContents(null);
      if (contents == null || !contents.isDataFlavorSupported(COMPONENTS_FLAVOR)) {
        // Encoding may have failed on copy, then only this instance can paste the components.
        return ownContents != null && current != null && current.xml == null ? current : null;
      }
      final String xml;
      try (final var in = (InputStream) contents.getTransferData(COMPONENTS_FLAVOR)) {
        xml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
      // The system clipboard wraps what we put there, so compare the data to recognize it.
      if (current != null && xml.equals(current.xml)) return current;
      final var decoded = XmlClipboard.decode(proj.getLogisimFile(), xml);
      return new Clipboard(decoded.components(), decoded.unresolved(), xml);
    } catch (IllegalStateException e) {
      // The clipboard is briefly locked by another application.
      return current;
    } catch (UnsupportedFlavorException | IOException e) {
      logger.warn("Cannot read components from the system clipboard", e);
      return null;
    }
  }

  public static void removePropertyChangeListener(PropertyChangeListener listener) {
    propertySupport.removePropertyChangeListener(listener);
  }

  public static void removePropertyChangeListener(
      String propertyName, PropertyChangeListener listener) {
    propertySupport.removePropertyChangeListener(propertyName, listener);
  }

  public static void set(Clipboard value) {
    final var old = current;
    current = value;
    final var sysClip = getSystemClipboard();
    if (sysClip != null) {
      try {
        final var contents = new Contents(value);
        sysClip.setContents(contents, contents);
        ownContents = contents;
      } catch (IllegalStateException e) {
        logger.warn("Cannot access the system clipboard", e);
      }
    }
    propertySupport.firePropertyChange(CONTENTS_PROPERTY, old, current);
  }

  /**
   * Replaces {@code expected} by {@code value} (null for an empty clipboard), for undoing and
   * redoing a copy. Does nothing if the clipboard no longer holds {@code expected}, so something
   * the user has copied elsewhere in the meantime is not lost.
   *
   * @return whether the contents were replaced
   */
  static boolean replace(Clipboard expected, Clipboard value) {
    final var isExpected =
        getSystemClipboard() == null
            ? current == expected
            : ownContents != null && ownContents.clip == expected;
    if (isExpected) set(value);
    return isExpected;
  }

  public static Clipboard copyOf(Project proj, Selection sel, AttributeSet viewAttrs) {
    return new Clipboard(proj, sel, viewAttrs);
  }

  private static java.awt.datatransfer.Clipboard getSystemClipboard() {
    try {
      return Toolkit.getDefaultToolkit().getSystemClipboard();
    } catch (HeadlessException | SecurityException e) {
      return null;
    }
  }

  public Collection<Component> getComponents() {
    return components;
  }

  /** Names of components that could not be matched in the project being pasted into. */
  public List<String> getUnresolved() {
    return unresolved;
  }

  public AttributeSet getNewAttributeSet() {
    return newAttrs;
  }

  public AttributeSet getOldAttributeSet() {
    return oldAttrs;
  }

  void setOldAttributeSet(AttributeSet value) {
    oldAttrs = value;
  }

  /** What is put on the system clipboard, it offers no data if {@code clip} is null. */
  private static final class Contents implements Transferable, ClipboardOwner {
    private final Clipboard clip;

    Contents(Clipboard clip) {
      this.clip = clip;
    }

    private boolean hasData() {
      return clip != null && clip.xml != null;
    }

    @Override
    public DataFlavor[] getTransferDataFlavors() {
      return hasData() ? new DataFlavor[] {COMPONENTS_FLAVOR} : new DataFlavor[0];
    }

    @Override
    public boolean isDataFlavorSupported(DataFlavor flavor) {
      return hasData() && COMPONENTS_FLAVOR.equals(flavor);
    }

    @Override
    public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
      if (!isDataFlavorSupported(flavor)) throw new UnsupportedFlavorException(flavor);
      return new ByteArrayInputStream(clip.xml.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void lostOwnership(java.awt.datatransfer.Clipboard clipboard, Transferable contents) {
      if (ownContents == this) ownContents = null;
    }
  }
}
