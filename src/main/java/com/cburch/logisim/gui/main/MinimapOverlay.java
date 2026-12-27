/*
 * Logisim-evolution - digital logic design tool and simulator
 * Copyright by the Logisim-evolution developers
 *
 * https://github.com/logisim-evolution/
 *
 * This is free software released under GNU GPLv3 license
 */

package com.cburch.logisim.gui.main;

import static com.cburch.logisim.gui.Strings.S;

import com.cburch.logisim.circuit.Circuit;
import com.cburch.logisim.circuit.Wire;
import com.cburch.logisim.comp.Component;
import com.cburch.logisim.comp.ComponentDrawContext;
import com.cburch.logisim.comp.EndData;
import com.cburch.logisim.data.Bounds;
import com.cburch.logisim.data.Location;
import com.cburch.logisim.gui.generic.CanvasPane;
import com.cburch.logisim.gui.generic.ZoomModel;
import com.cburch.logisim.prefs.AppPreferences;
import com.formdev.flatlaf.FlatClientProperties;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.HashSet;
import javax.swing.JPanel;
import javax.swing.UIManager;

/**
 * Interactive minimap HUD overlay floating in the bottom-right corner of the circuit canvas.
 * Supports click/drag viewport panning, mouse-wheel zooming, corner-drag resizing,
 * and configurable component, wire, and viewport-tracking modes.
 */
public class MinimapOverlay extends JPanel {
  private static final long serialVersionUID = 1L;

  // Dimensions bounds for Minimap HUD: Smallest (Default) to Ultra Large
  public static final int MIN_WIDTH = 180;
  public static final int MIN_HEIGHT = 120;
  public static final int MAX_WIDTH = 450;
  public static final int MAX_HEIGHT = 305;
  private static final int[] PRESET_WIDTHS = {180, 240, 280, 360, 450};
  private static final int[] PRESET_HEIGHTS = {120, 160, 180, 245, 305};
  private static final int DEFAULT_SIZE_INDEX = 1; // 240 x 160 is default size

  private static final int TOP_BAR_HEIGHT = 22;
  private static final int PADDING = 10;
  private static final int THUMB_RES = 360;
  private static final int RESIZE_CORNER_SIZE = 22;
  private static final int SLEEP_DELAY_MS = 2500;
  private static final BasicStroke WIRE_STROKE = new BasicStroke(1.0f);

  private enum ZoomMode {
    AUTO("minimapModeAuto"),
    FOLLOW("minimapModeFollow"),
    FREE("minimapModeFree");

    final String key;

    ZoomMode(String key) {
      this.key = key;
    }

    String getLabel() {
      return S.get(key);
    }
  }

  private enum WireMode {
    SHOW("minimapWiresShow"),
    HIDE("minimapWiresHide");

    final String key;

    WireMode(String key) {
      this.key = key;
    }

    String getLabel() {
      return S.get(key);
    }
  }

  private enum ComponentStyle {
    ORIGINAL("minimapComponentsOriginal"),
    BOX("minimapComponentsBox");

    final String key;

    ComponentStyle(String key) {
      this.key = key;
    }

    String getLabel() {
      return S.get(key);
    }
  }

  private final Canvas canvas;
  private final CanvasPane canvasPane;
  private final ZoomModel zoomModel;
  private ZoomMode zoomMode = ZoomMode.AUTO;
  private WireMode wireMode = WireMode.SHOW;
  private ComponentStyle componentStyle = ComponentStyle.BOX;
  private int modePillX = 64;
  private int modePillW = 0;
  private int wirePillX = 64;
  private int wirePillW = 0;
  private int compPillX = 64;
  private int compPillW = 0;

  // Inactivity Sleep & Wake State
  private boolean autoFadeOnInactivity = false;
  private final javax.swing.Timer sleepTimer;
  private final javax.swing.Timer autoHideTimer;
  private final javax.swing.Timer fadeTimer;
  private float currentAlpha = 1.0f;
  private boolean isAsleep = false;

  // Top-left corner extender resize state
  private boolean isHoveringResizeCorner = false;
  private boolean isResizing = false;
  private int resizeStartScreenX = 0;
  private int resizeStartScreenY = 0;
  private int resizeStartWidth = MIN_WIDTH;
  private int resizeStartHeight = MIN_HEIGHT;

  // Discrete size index tracked for preset steps
  private int currentSizeIndex = DEFAULT_SIZE_INDEX;

  // Cached circuit bounds
  private long cachedCircuitVersion = -1;
  private Bounds cachedCircuitBounds = null;

  // Cached bounding box of distinct components connected to each other with >= 1 wire
  private Bounds cachedConnectedBounds = null;
  private long cachedConnectedVersion = -1;

  // Active world-to-minimap projection
  private double currentScale = 1.0;
  private double currentMinX = -500;
  private double currentMinY = -500;
  private double currentOffsetX = PADDING;
  private double currentOffsetY = PADDING + TOP_BAR_HEIGHT;
  private boolean isLocalFocus = false;

  // Frustum screen geometry in minimap space (from last paint)
  private int lastVx = 0;
  private int lastVy = 0;
  private int lastVw = 0;
  private int lastVh = 0;

  // Pan drag state
  private boolean isDraggingFrustum = false;
  private double dragScale = 1.0;
  private double dragMinX = 0;
  private double dragMinY = 0;
  private double dragOffsetX = 0;
  private double dragOffsetY = 0;

  public MinimapOverlay(Canvas canvas, CanvasPane canvasPane, ZoomModel zoomModel) {
    this.canvas = canvas;
    this.canvasPane = canvasPane;
    this.zoomModel = zoomModel;

    final int w = PRESET_WIDTHS[DEFAULT_SIZE_INDEX];
    final int h = PRESET_HEIGHTS[DEFAULT_SIZE_INDEX];
    setPreferredSize(new Dimension(w, h));
    setSize(w, h);
    setOpaque(false);
    setToolTipText("");
    putClientProperty(FlatClientProperties.STYLE, "arc: 8;");

    this.sleepTimer = new javax.swing.Timer(SLEEP_DELAY_MS, e -> goToSleep());
    this.sleepTimer.setRepeats(false);

    this.autoHideTimer = new javax.swing.Timer(750, e -> {
      if (!shouldShowMinimap()) {
        goToSleep();
      }
    });
    this.autoHideTimer.setRepeats(false);

    this.fadeTimer = new javax.swing.Timer(25, e -> {
      currentAlpha = Math.max(0.0f, currentAlpha - 0.08f);
      if (currentAlpha <= 0.0f) {
        ((javax.swing.Timer) e.getSource()).stop();
        isAsleep = true;
      }
      repaint();
    });
    this.fadeTimer.setRepeats(true);

    final var mouse = new MinimapMouseListener();
    addMouseListener(mouse);
    addMouseMotionListener(mouse);
    addMouseWheelListener(mouse);

    if (canvasPane != null) {
      canvasPane.getViewport().addChangeListener(e -> {
        wakeUp();
        repaint();
      });
    }
    if (zoomModel != null) {
      zoomModel.addPropertyChangeListener(ZoomModel.ZOOM, evt -> {
        wakeUp();
        repaint();
      });
    }

    loadPreferences();
    AppPreferences.getPrefs().addPreferenceChangeListener(evt -> {
      final String key = evt.getKey();
      if (key.equals(AppPreferences.MINIMAP_ENABLED.getIdentifier())
          || key.equals(AppPreferences.MINIMAP_AUTO_HIDE_FIT.getIdentifier())
          || key.equals(AppPreferences.MINIMAP_AUTO_HIDE_INACTIVE.getIdentifier())
          || key.equals(AppPreferences.MINIMAP_SHOW_WIRES.getIdentifier())
          || key.equals(AppPreferences.MINIMAP_MODE.getIdentifier())
          || key.equals(AppPreferences.MINIMAP_COMPONENT_STYLE.getIdentifier())) {
        javax.swing.SwingUtilities.invokeLater(() -> {
          loadPreferences();
          if (shouldShowMinimap()) {
            wakeUp();
          }
          repaint();
        });
      }
    });

    if (autoFadeOnInactivity && !java.awt.GraphicsEnvironment.isHeadless()) {
      sleepTimer.start();
    }
  }

  private void loadPreferences() {
    autoFadeOnInactivity = AppPreferences.MINIMAP_AUTO_HIDE_INACTIVE.getBoolean();
    wireMode = AppPreferences.MINIMAP_SHOW_WIRES.getBoolean() ? WireMode.SHOW : WireMode.HIDE;
    zoomMode = switch (AppPreferences.MINIMAP_MODE.get()) {
      case AppPreferences.MINIMAP_MODE_FOLLOW -> ZoomMode.FOLLOW;
      case AppPreferences.MINIMAP_MODE_FREE -> ZoomMode.FREE;
      default -> ZoomMode.AUTO;
    };
    componentStyle = AppPreferences.MINIMAP_STYLE_ORIGINAL.equals(
        AppPreferences.MINIMAP_COMPONENT_STYLE.get())
        ? ComponentStyle.ORIGINAL
        : ComponentStyle.BOX;
    setVisible(AppPreferences.MINIMAP_ENABLED.getBoolean());
    if (!autoFadeOnInactivity && sleepTimer.isRunning()) {
      sleepTimer.stop();
    }
  }

  // ---------------------------------------------------------------------------
  // Inactivity Sleep & Wake Lifecycle
  // ---------------------------------------------------------------------------

  public boolean isAsleep() {
    return isAsleep;
  }

  public float getCurrentAlpha() {
    return currentAlpha;
  }

  public void goToSleep() {
    if (isDraggingFrustum || isResizing) {
      sleepTimer.restart();
      return;
    }
    fadeTimer.start();
  }

  public void wakeUp() {
    if (fadeTimer.isRunning()) {
      fadeTimer.stop();
    }
    isAsleep = false;
    currentAlpha = 1.0f;
    repaint();
    if (autoFadeOnInactivity && !java.awt.GraphicsEnvironment.isHeadless()) {
      sleepTimer.restart();
    }
  }

  // ---------------------------------------------------------------------------
  // Minimap Freeform Drag Resizing & Discrete Step Fallbacks
  // ---------------------------------------------------------------------------

  public boolean canShrink() {
    return getPreferredSize().width > MIN_WIDTH;
  }

  public boolean canEnlarge() {
    return getPreferredSize().width < MAX_WIDTH;
  }

  public void shrinkMinimap() {
    if (canShrink()) {
      if (currentSizeIndex > 0) currentSizeIndex--;
      applyDimensions(PRESET_WIDTHS[currentSizeIndex], PRESET_HEIGHTS[currentSizeIndex]);
    }
  }

  public void enlargeMinimap() {
    if (canEnlarge()) {
      if (currentSizeIndex < PRESET_WIDTHS.length - 1) currentSizeIndex++;
      applyDimensions(PRESET_WIDTHS[currentSizeIndex], PRESET_HEIGHTS[currentSizeIndex]);
    }
  }

  public int getCurrentSizeIndex() {
    return currentSizeIndex;
  }

  public void applyDimensions(int targetW, int targetH) {
    final int clampedW = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, targetW));
    final int clampedH = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, targetH));
    setPreferredSize(new Dimension(clampedW, clampedH));
    setSize(clampedW, clampedH);

    // Update currentSizeIndex to nearest preset
    int bestIdx = 0;
    int minDiff = Integer.MAX_VALUE;
    for (int i = 0; i < PRESET_WIDTHS.length; i++) {
      int diff = Math.abs(PRESET_WIDTHS[i] - clampedW);
      if (diff < minDiff) {
        minDiff = diff;
        bestIdx = i;
      }
    }
    currentSizeIndex = bestIdx;

    final var parent = getParent();
    if (parent != null) {
      parent.revalidate();
    }
    repaint();
  }

  private void applyMinimapSize() {
    applyDimensions(PRESET_WIDTHS[currentSizeIndex], PRESET_HEIGHTS[currentSizeIndex]);
  }

  // ---------------------------------------------------------------------------
  // Connected Components Bounding Box Calculation
  // ---------------------------------------------------------------------------

  /**
   * Computes the bounding box covering all distinct components connected to each other
   * with at least 1 wire (and the wires between them).
   */
  private static long getCircuitVersion(Circuit circuit) {
    return circuit.getNonWires().size() * 31L + circuit.getWires().size();
  }

  public Bounds getConnectedComponentsBounds(Circuit circuit) {
    if (getCircuitVersion(circuit) == cachedConnectedVersion && cachedConnectedBounds != null) {
      return cachedConnectedBounds;
    }

    final var wires = circuit.getWires();
    if (wires.isEmpty()) {
      cachedConnectedBounds = circuit.getBounds();
      cachedConnectedVersion = getCircuitVersion(circuit);
      return cachedConnectedBounds;
    }

    final var wirePoints = new HashSet<Location>();
    int minWireX = Integer.MAX_VALUE, maxWireX = Integer.MIN_VALUE;
    int minWireY = Integer.MAX_VALUE, maxWireY = Integer.MIN_VALUE;

    for (Wire w : wires) {
      final var p0 = w.getEnd0();
      final var p1 = w.getEnd1();
      wirePoints.add(p0);
      wirePoints.add(p1);
      if (p0.getX() < minWireX) minWireX = p0.getX();
      if (p1.getX() < minWireX) minWireX = p1.getX();
      if (p0.getX() > maxWireX) maxWireX = p0.getX();
      if (p1.getX() > maxWireX) maxWireX = p1.getX();
      if (p0.getY() < minWireY) minWireY = p0.getY();
      if (p1.getY() < minWireY) minWireY = p1.getY();
      if (p0.getY() > maxWireY) maxWireY = p0.getY();
      if (p1.getY() > maxWireY) maxWireY = p1.getY();
    }

    int minX = minWireX, maxX = maxWireX;
    int minY = minWireY, maxY = maxWireY;

    for (Component c : circuit.getNonWires()) {
      boolean connected = false;
      for (EndData end : c.getEnds()) {
        if (end != null && wirePoints.contains(end.getLocation())) {
          connected = true;
          break;
        }
      }
      if (connected) {
        Bounds b = c.getBounds();
        if (b.getX() < minX) minX = b.getX();
        if (b.getX() + b.getWidth() > maxX) maxX = b.getX() + b.getWidth();
        if (b.getY() < minY) minY = b.getY();
        if (b.getY() + b.getHeight() > maxY) maxY = b.getY() + b.getHeight();
      }
    }

    cachedConnectedBounds = Bounds.create(minX, minY, Math.max(1, maxX - minX), Math.max(1, maxY - minY));
    cachedConnectedVersion = getCircuitVersion(circuit);
    return cachedConnectedBounds;
  }

  private boolean shouldShowMinimap() {
    if (!AppPreferences.MINIMAP_ENABLED.getBoolean()) return false;
    if (!AppPreferences.MINIMAP_AUTO_HIDE_FIT.getBoolean()) return true;
    if (isResizing || isDraggingFrustum) return true;
    final var proj = canvas.getProject();
    if (proj == null) return false;
    final Circuit circuit = proj.getCurrentCircuit();
    if (circuit == null) return false;
    final Bounds circBds = circuit.getBounds();
    if (circBds == null || circBds.getWidth() <= 0 || circBds.getHeight() <= 0) return false;
    final Bounds vpBds = getViewportWorldBounds();
    return vpBds == null || !vpBds.contains(circBds);
  }

  @Override
  public boolean contains(int x, int y) {
    return shouldShowMinimap() && super.contains(x, y);
  }

  @Override
  protected void paintComponent(Graphics g) {
    if (!shouldShowMinimap()) {
      if (!isAsleep && !fadeTimer.isRunning() && !autoHideTimer.isRunning()) {
        autoHideTimer.start();
      }
    } else {
      autoHideTimer.stop();
    }
    if (isAsleep || currentAlpha <= 0.0f) {
      return;
    }

    super.paintComponent(g);

    final var g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

    if (currentAlpha < 1.0f) {
      g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, currentAlpha));
    }

    final int w = getWidth();
    final int h = getHeight();

    // 1. Semi-transparent background panel
    Color bg = UIManager.getColor("Panel.background");
    if (bg == null) bg = new Color(30, 30, 30);
    g2.setColor(new Color(bg.getRed(), bg.getGreen(), bg.getBlue(), 220));
    g2.fillRoundRect(0, 0, w, h, 8, 8);

    // Border
    Color border = UIManager.getColor("Component.borderColor");
    if (border == null) border = new Color(80, 80, 80);
    g2.setColor(border);
    g2.drawRoundRect(0, 0, w - 1, h - 1, 8, 8);

    // 2. Top HUD Bar (Title, Zoom %)
    Color headerBg = new Color(bg.getRed() > 100 ? bg.getRed() - 20 : bg.getRed() + 20,
                               bg.getGreen() > 100 ? bg.getGreen() - 20 : bg.getGreen() + 20,
                               bg.getBlue() > 100 ? bg.getBlue() - 20 : bg.getBlue() + 20, 190);
    g2.setColor(headerBg);
    g2.fillRoundRect(1, 1, w - 2, TOP_BAR_HEIGHT, 8, 8);
    g2.fillRect(1, TOP_BAR_HEIGHT - 4, w - 2, 4);

    // Top-left extender selection handle (ONLY displayed when hovered or actively dragging)
    if (isHoveringResizeCorner || isResizing) {
      Color accent = UIManager.getColor("Component.accentColor");
      if (accent == null) accent = new Color(0, 120, 215);

      g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), isResizing ? 130 : 60));
      int[] xs = {1, RESIZE_CORNER_SIZE + 2, 1};
      int[] ys = {1, 1, RESIZE_CORNER_SIZE + 2};
      g2.fillPolygon(xs, ys, 3);

      g2.setColor(Color.WHITE);
      g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      g2.drawLine(5, 13, 13, 5);
      g2.drawLine(5, 8, 8, 5);
      g2.drawLine(5, 18, 18, 5);

      g2.setColor(accent);
      g2.drawLine(1, 1, RESIZE_CORNER_SIZE + 2, 1);
      g2.drawLine(1, 1, 1, RESIZE_CORNER_SIZE + 2);
    }

    // Live Zoom % label on left (cleanly positioned after the corner extender)
    Color textColor = UIManager.getColor("Label.foreground");
    if (textColor == null) textColor = Color.WHITE;
    g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
    final int zoomPct = (zoomModel != null) ? (int) Math.round(zoomModel.getZoomFactor() * 100) : 100;
    final String zoomText = zoomPct + "%";
    g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 210));
    g2.drawString(zoomText, 26, 15);
    final int zoomEndX = 26 + g2.getFontMetrics().stringWidth(zoomText) + 8;

    // Zoom mode label + pill on right (Auto / Follow / Free)
    g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
    final var modeFm = g2.getFontMetrics();
    final String prefix = S.get("minimapPrefix");
    final String modeLabel = zoomMode.getLabel();
    final int candidateModeW = modeFm.stringWidth(modeLabel) + 12;
    modePillX = w - candidateModeW - 8;
    final int prefixX = modePillX - modeFm.stringWidth(prefix) - 2;
    if (prefixX >= zoomEndX) {
      modePillW = candidateModeW;
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 150));
      g2.drawString(prefix, prefixX, 14);
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 25));
      g2.fillRoundRect(modePillX, 3, modePillW, 16, 6, 6);
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 70));
      g2.drawRoundRect(modePillX, 3, modePillW, 16, 6, 6);
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 210));
      g2.drawString(modeLabel, modePillX + 6, 14);
    } else {
      modePillW = 0;
    }

    // Wire mode label + pill to the left of Minimap mode (Auto / Show / Hide)
    final String wirePrefix = S.get("minimapWiresPrefix");
    final String wireLabel = wireMode.getLabel();
    final int candidateWireW = modeFm.stringWidth(wireLabel) + 12;
    wirePillX = prefixX - candidateWireW - 8;
    final int wirePrefixX = wirePillX - modeFm.stringWidth(wirePrefix) - 2;
    if (modePillW > 0 && wirePrefixX >= zoomEndX) {
      wirePillW = candidateWireW;
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 150));
      g2.drawString(wirePrefix, wirePrefixX, 14);
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 25));
      g2.fillRoundRect(wirePillX, 3, wirePillW, 16, 6, 6);
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 70));
      g2.drawRoundRect(wirePillX, 3, wirePillW, 16, 6, 6);
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 210));
      g2.drawString(wireLabel, wirePillX + 6, 14);
    } else {
      wirePillW = 0;
    }

    // Component style label + pill to the left of Wires (Original / Box)
    final String compPrefix = S.get("minimapComponentsPrefix");
    final String compLabel = componentStyle.getLabel();
    final int candidateCompW = modeFm.stringWidth(compLabel) + 12;
    compPillX = wirePrefixX - candidateCompW - 8;
    final int compPrefixX = compPillX - modeFm.stringWidth(compPrefix) - 2;
    if (wirePillW > 0 && compPrefixX >= zoomEndX) {
      compPillW = candidateCompW;
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 150));
      g2.drawString(compPrefix, compPrefixX, 14);
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 25));
      g2.fillRoundRect(compPillX, 3, compPillW, 16, 6, 6);
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 70));
      g2.drawRoundRect(compPillX, 3, compPillW, 16, 6, 6);
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 210));
      g2.drawString(compLabel, compPillX + 6, 14);
    } else {
      compPillW = 0;
    }

    final var proj = canvas.getProject();
    if (proj == null) {
      g2.dispose();
      return;
    }
    final Circuit circuit = proj.getCurrentCircuit();
    if (circuit == null) {
      g2.dispose();
      return;
    }

    if (cachedCircuitBounds == null || getCircuitVersion(circuit) != cachedCircuitVersion) {
      cachedCircuitBounds = circuit.getBounds();
      cachedCircuitVersion = getCircuitVersion(circuit);
    }

    final Bounds circBds = cachedCircuitBounds;
    final Bounds vpBds = (canvasPane != null) ? getViewportWorldBounds() : circBds;

    final int mapAreaY = TOP_BAR_HEIGHT;
    final int mapAreaH = h - TOP_BAR_HEIGHT;

    // 4. Compute adaptive minimap world projection
    if (!isDraggingFrustum) {
      final double availW = Math.max(10.0, w - 2 * PADDING);
      final double availH = Math.max(10.0, mapAreaH - 2 * PADDING);

      final Bounds worldRegion = (circBds != null) ? circBds.add(vpBds) : vpBds;
      final double marginX = Math.max(80.0, worldRegion.getWidth() * 0.12);
      final double marginY = Math.max(80.0, worldRegion.getHeight() * 0.12);
      final double macroSpanX = Math.max(1.0, worldRegion.getWidth() + 2 * marginX);
      final double macroSpanY = Math.max(1.0, worldRegion.getHeight() + 2 * marginY);

      // Enforce a minimum frustum size on screen for micro corrections
      final double minFrustumW = Math.max(50.0, availW * 0.32);
      final double minFrustumH = Math.max(35.0, availH * 0.32);

      final double maxLocalSpanX = vpBds.getWidth() * (availW / minFrustumW);
      final double maxLocalSpanY = vpBds.getHeight() * (availH / minFrustumH);

      isLocalFocus = switch (zoomMode) {
        case FOLLOW -> true;
        case FREE -> false;
        case AUTO -> maxLocalSpanX < macroSpanX || maxLocalSpanY < macroSpanY;
      };

      final double spanX = switch (zoomMode) {
        case FOLLOW -> maxLocalSpanX;
        case FREE -> macroSpanX;
        case AUTO -> Math.min(macroSpanX, maxLocalSpanX);
      };
      final double spanY = switch (zoomMode) {
        case FOLLOW -> maxLocalSpanY;
        case FREE -> macroSpanY;
        case AUTO -> Math.min(macroSpanY, maxLocalSpanY);
      };

      if (isLocalFocus) {
        // Center the minimap window around the viewport for micro corrections
        final double vpCenterX = vpBds.getX() + vpBds.getWidth() / 2.0;
        final double vpCenterY = vpBds.getY() + vpBds.getHeight() / 2.0;
        currentMinX = vpCenterX - spanX / 2.0;
        currentMinY = vpCenterY - spanY / 2.0;
      } else {
        // Normal wide space or full circuit framing
        currentMinX = worldRegion.getX() - marginX;
        currentMinY = worldRegion.getY() - marginY;
      }

      currentScale = Math.min(availW / spanX, availH / spanY);
      final double contentW = spanX * currentScale;
      final double contentH = spanY * currentScale;
      currentOffsetX = PADDING + (availW - contentW) / 2.0;
      currentOffsetY = mapAreaY + PADDING + (availH - contentH) / 2.0;
    }

    final double activeScale = isDraggingFrustum ? dragScale : currentScale;
    final double activeMinX = isDraggingFrustum ? dragMinX : currentMinX;
    final double activeMinY = isDraggingFrustum ? dragMinY : currentMinY;
    final double activeOffX = isDraggingFrustum ? dragOffsetX : currentOffsetX;
    final double activeOffY = isDraggingFrustum ? dragOffsetY : currentOffsetY;

    Color compColor = UIManager.getColor("Component.accentColor");
    if (compColor == null) compColor = new Color(0, 120, 215);

    // Strictly clip rendering to map area (prevents bleeding into top HUD bar)
    final var origClip = g2.getClip();
    g2.clipRect(1, TOP_BAR_HEIGHT, w - 2, mapAreaH - 1);

    final boolean showWires = (wireMode == WireMode.SHOW);

    final double baseMapX = activeOffX - activeMinX * activeScale;
    final double baseMapY = activeOffY - activeMinY * activeScale;

    // 6. Draw Components
    if (componentStyle == ComponentStyle.ORIGINAL) {
      final var gComp = (Graphics2D) g2.create();
      gComp.translate(baseMapX, baseMapY);
      gComp.scale(activeScale, activeScale);
      final var ctx = new ComponentDrawContext(canvas, circuit, canvas.getCircuitState(), gComp, gComp);
      for (Component c : circuit.getNonWires()) {
        c.draw(ctx);
      }
      gComp.dispose();
    } else {
      final Color solidCompColor = new Color(compColor.getRed(), compColor.getGreen(), compColor.getBlue(), 180);
      g2.setColor(solidCompColor);
      for (Component c : circuit.getNonWires()) {
        Bounds b = c.getBounds();
        int mx = (int) Math.round(baseMapX + b.getX() * activeScale);
        int my = (int) Math.round(baseMapY + b.getY() * activeScale);
        int mw = Math.max(2, (int) Math.round(b.getWidth() * activeScale));
        int mh = Math.max(2, (int) Math.round(b.getHeight() * activeScale));
        if (mx + mw >= 0 && mx <= w && my + mh >= TOP_BAR_HEIGHT && my <= h) {
          g2.fillRect(mx, my, mw, mh);
        }
      }
    }

    // 7. Draw Wires (enabled whenever view space <= connected components bounds)
    if (showWires) {
      if (componentStyle == ComponentStyle.ORIGINAL) {
        final var gWire = (Graphics2D) g2.create();
        gWire.translate(baseMapX, baseMapY);
        gWire.scale(activeScale, activeScale);
        final var ctx = new ComponentDrawContext(canvas, circuit, canvas.getCircuitState(), gWire, gWire);
        for (Wire wire : circuit.getWires()) {
          wire.draw(ctx);
        }
        gWire.dispose();
      } else {
        g2.setColor(new Color(compColor.getRed(), compColor.getGreen(), compColor.getBlue(), 130));
        g2.setStroke(WIRE_STROKE);
        for (Wire wire : circuit.getWires()) {
          int x0 = (int) Math.round(baseMapX + wire.getEnd0().getX() * activeScale);
          int y0 = (int) Math.round(baseMapY + wire.getEnd0().getY() * activeScale);
          int x1 = (int) Math.round(baseMapX + wire.getEnd1().getX() * activeScale);
          int y1 = (int) Math.round(baseMapY + wire.getEnd1().getY() * activeScale);
          if ((x0 >= 0 || x1 >= 0) && (x0 <= w || x1 <= w)
              && (y0 >= TOP_BAR_HEIGHT || y1 >= TOP_BAR_HEIGHT) && (y0 <= h || y1 <= h)) {
            g2.drawLine(x0, y0, x1, y1);
          }
        }
      }
    }

    // Origin (0, 0) coordinate axes and marker
    final int originMapX = (int) Math.round(activeOffX + (0.0 - activeMinX) * activeScale);
    final int originMapY = (int) Math.round(activeOffY + (0.0 - activeMinY) * activeScale);

    final boolean mapXVisible = (originMapY >= mapAreaY && originMapY <= h);
    final boolean mapYVisible = (originMapX >= 1 && originMapX <= w - 2);

    final Color minimapViolet = new Color(175, 95, 245);
    final Color minimapVioletLine = new Color(175, 95, 245, 120);

    g2.setColor(minimapVioletLine);
    g2.setStroke(new BasicStroke(1.5f));

    // Horizontal X-Axis line at Y = 0 across minimap
    if (mapXVisible) {
      g2.drawLine(1, originMapY, w - 2, originMapY);
    }
    // Vertical Y-Axis line at X = 0 across minimap
    if (mapYVisible) {
      g2.drawLine(originMapX, mapAreaY, originMapX, h - 1);
    }

    // Origin (0, 0) Violet Marker
    if (mapXVisible && mapYVisible) {
      final int mSize = 8;
      final int rx = originMapX - mSize / 2;
      final int ry = originMapY - mSize / 2;
      g2.setColor(new Color(175, 95, 245, 100));
      g2.fillRect(rx, ry, mSize, mSize);
      g2.setColor(minimapViolet);
      g2.setStroke(new BasicStroke(1.5f));
      g2.drawRect(rx, ry, mSize, mSize);
    }

    // 8. Draw Viewport Frustum Box (Clean rectangle)
    if (canvasPane != null && vpBds != null) {
      lastVx = (int) Math.round(activeOffX + (vpBds.getX() - activeMinX) * activeScale);
      lastVy = (int) Math.round(activeOffY + (vpBds.getY() - activeMinY) * activeScale);
      lastVw = Math.max(8, (int) Math.round(vpBds.getWidth() * activeScale));
      lastVh = Math.max(8, (int) Math.round(vpBds.getHeight() * activeScale));

      // Semi-transparent frustum fill
      g2.setColor(new Color(compColor.getRed(), compColor.getGreen(), compColor.getBlue(), isDraggingFrustum ? 55 : 35));
      g2.fillRect(lastVx, lastVy, lastVw, lastVh);

      // Distinct frustum border outline
      g2.setColor(compColor);
      g2.setStroke(new BasicStroke(1.5f));
      g2.drawRect(lastVx, lastVy, lastVw, lastVh);
    }

    // Restore original clip
    g2.setClip(origClip);

    // Resize dimension badge in bottom-right corner (only while resizing)
    if (isResizing) {
      final boolean isDefault = (w == PRESET_WIDTHS[DEFAULT_SIZE_INDEX]
          && h == PRESET_HEIGHTS[DEFAULT_SIZE_INDEX]);
      final String dimText = isDefault
          ? (w + " \u00d7 " + h + S.get("minimapDefaultSizeSuffix"))
          : (w + " \u00d7 " + h);
      g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
      final var fm = g2.getFontMetrics();
      final int pillW = fm.stringWidth(dimText) + 12;
      final int pillH = 18;
      final int pillX = w - pillW - 6;
      final int pillY = h - pillH - 6;
      g2.setColor(headerBg);
      g2.fillRoundRect(pillX, pillY, pillW, pillH, 6, 6);
      g2.setColor(border);
      g2.setStroke(new BasicStroke(1.0f));
      g2.drawRoundRect(pillX, pillY, pillW, pillH, 6, 6);
      g2.setColor(new Color(textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 230));
      g2.drawString(dimText, pillX + 6, pillY + 13);
    }

    g2.dispose();
  }

  private Bounds getViewportWorldBounds() {
    if (canvasPane == null) return null;
    final var vr = canvasPane.getViewport().getViewRect();
    final double z = (zoomModel != null) ? zoomModel.getZoomFactor() : 1.0;
    if (z <= 0) return null;
    return Bounds.create(
        (int) Math.floor(vr.x / z),
        (int) Math.floor(vr.y / z),
        (int) Math.ceil(vr.width / z),
        (int) Math.ceil(vr.height / z));
  }

  private void centerOnWorld(double targetWorldX, double targetWorldY) {
    if (canvasPane == null) return;
    final var vp = canvasPane.getViewport();
    final var viewSize = vp.getViewSize();
    final var extent = vp.getExtentSize();
    final double z = (zoomModel != null) ? zoomModel.getZoomFactor() : 1.0;
    int vx = (int) Math.round(targetWorldX * z - extent.width / 2.0);
    int vy = (int) Math.round(targetWorldY * z - extent.height / 2.0);
    vx = Math.max(0, Math.min(Math.max(0, viewSize.width - extent.width), vx));
    vy = Math.max(0, Math.min(Math.max(0, viewSize.height - extent.height), vy));
    vp.setViewPosition(new Point(vx, vy));
  }

  /**
   * Translates a click/drag inside the minimap to a target world coordinate,
   * centering the viewport on that location instantly.
   */
  private void navigateToMinimapPoint(int mouseX, int mouseY, boolean isDrag) {
    final double scale = isDrag ? dragScale : currentScale;
    final double minX = isDrag ? dragMinX : currentMinX;
    final double minY = isDrag ? dragMinY : currentMinY;
    final double offX = isDrag ? dragOffsetX : currentOffsetX;
    final double offY = isDrag ? dragOffsetY : currentOffsetY;

    if (scale <= 0 || canvasPane == null) return;
    double targetWorldX = minX + (mouseX - offX) / scale;
    double targetWorldY = minY + (mouseY - offY) / scale;
    centerOnWorld(targetWorldX, targetWorldY);
    canvas.repaint();
  }

  @Override
  public String getToolTipText(MouseEvent e) {
    final int x = e.getX();
    final int y = e.getY();
    if (y >= 3 && y <= 19 && x >= compPillX && x <= compPillX + compPillW) {
      return switch (componentStyle) {
        case ORIGINAL -> S.get("minimapComponentsOriginalTip");
        case BOX -> S.get("minimapComponentsBoxTip");
      };
    }
    if (y >= 3 && y <= 19 && x >= wirePillX && x <= wirePillX + wirePillW) {
      return switch (wireMode) {
        case SHOW -> S.get("minimapWiresShowTip");
        case HIDE -> S.get("minimapWiresHideTip");
      };
    }
    if (y >= 3 && y <= 19 && x >= modePillX && x <= modePillX + modePillW) {
      return switch (zoomMode) {
        case AUTO -> S.get("minimapModeAutoTip");
        case FOLLOW -> S.get("minimapModeFollowTip");
        case FREE -> S.get("minimapModeFreeTip");
      };
    }
    return null;
  }

  private class MinimapMouseListener extends MouseAdapter {
    @Override
    public void mouseExited(MouseEvent e) {
      if (isHoveringResizeCorner) {
        isHoveringResizeCorner = false;
        repaint();
      }
      setCursor(Cursor.getDefaultCursor());
    }

    @Override
    public void mouseMoved(MouseEvent e) {
      wakeUp();
      final int x = e.getX();
      final int y = e.getY();
      final boolean overCorner = (x >= 0 && x <= RESIZE_CORNER_SIZE && y >= 0 && y <= RESIZE_CORNER_SIZE);

      if (overCorner != isHoveringResizeCorner) {
        isHoveringResizeCorner = overCorner;
        repaint();
      }

      final boolean overPill = (y >= 3 && y <= 19)
          && ((compPillW > 0 && x >= compPillX && x <= compPillX + compPillW)
              || (wirePillW > 0 && x >= wirePillX && x <= wirePillX + wirePillW)
              || (modePillW > 0 && x >= modePillX && x <= modePillX + modePillW));

      if (overCorner) {
        setCursor(Cursor.getPredefinedCursor(Cursor.NW_RESIZE_CURSOR));
      } else if (overPill || y > TOP_BAR_HEIGHT) {
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      } else {
        setCursor(Cursor.getDefaultCursor());
      }
    }

    @Override
    public void mousePressed(MouseEvent e) {
      wakeUp();
      final int x = e.getX();
      final int y = e.getY();

      // Component style pill click (toggles Original <-> Box)
      if (y >= 3 && y <= 19 && x >= compPillX && x <= compPillX + compPillW) {
        componentStyle = (componentStyle == ComponentStyle.ORIGINAL)
            ? ComponentStyle.BOX
            : ComponentStyle.ORIGINAL;
        AppPreferences.MINIMAP_COMPONENT_STYLE.set(
            componentStyle == ComponentStyle.ORIGINAL
                ? AppPreferences.MINIMAP_STYLE_ORIGINAL
                : AppPreferences.MINIMAP_STYLE_BOX);
        repaint();
        return;
      }

      // Wire mode pill click (toggles Show <-> Hide)
      if (y >= 3 && y <= 19 && x >= wirePillX && x <= wirePillX + wirePillW) {
        wireMode = (wireMode == WireMode.SHOW) ? WireMode.HIDE : WireMode.SHOW;
        AppPreferences.MINIMAP_SHOW_WIRES.set(wireMode == WireMode.SHOW);
        repaint();
        return;
      }

      // Zoom mode pill click (cycles Auto -> Follow -> Free)
      if (y >= 3 && y <= 19 && x >= modePillX && x <= modePillX + modePillW) {
        final var modes = ZoomMode.values();
        zoomMode = modes[(zoomMode.ordinal() + 1) % modes.length];
        AppPreferences.MINIMAP_MODE.set(switch (zoomMode) {
          case FOLLOW -> AppPreferences.MINIMAP_MODE_FOLLOW;
          case FREE -> AppPreferences.MINIMAP_MODE_FREE;
          case AUTO -> AppPreferences.MINIMAP_MODE_AUTO;
        });
        repaint();
        return;
      }

      // 3. Top-Left Extender Selection to freely drag resize minimap
      if (x >= 0 && x <= RESIZE_CORNER_SIZE && y >= 0 && y <= RESIZE_CORNER_SIZE) {
        isResizing = true;
        resizeStartScreenX = e.getXOnScreen();
        resizeStartScreenY = e.getYOnScreen();
        resizeStartWidth = getWidth();
        resizeStartHeight = getHeight();
        repaint();
        return;
      }

      // 2. Double click to zoom to fit applies strictly to the map area
      if (e.getClickCount() == 2) {
        if (zoomModel != null) zoomModel.setZoomFactor(1.0);
        return;
      }

      // 3. Pan Drag (Click or drag anywhere on the minimap centers on that point)
      isDraggingFrustum = true;
      dragScale = currentScale;
      dragMinX = currentMinX;
      dragMinY = currentMinY;
      dragOffsetX = currentOffsetX;
      dragOffsetY = currentOffsetY;
      navigateToMinimapPoint(x, y, true);
    }

    @Override
    public void mouseReleased(MouseEvent e) {
      wakeUp();
      if (isResizing) {
        isResizing = false;
        repaint();
        return;
      }
      isDraggingFrustum = false;
      repaint();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
      wakeUp();
      // Freeform corner drag resizing (anchored at bottom-right corner)
      if (isResizing) {
        final int deltaX = e.getXOnScreen() - resizeStartScreenX;
        int targetW = resizeStartWidth - deltaX;
        targetW = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, targetW));
        int targetH = (int) Math.round(targetW * ((double) MIN_HEIGHT / MIN_WIDTH));
        targetH = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, targetH));
        final int defW = PRESET_WIDTHS[DEFAULT_SIZE_INDEX];
        final int defH = PRESET_HEIGHTS[DEFAULT_SIZE_INDEX];
        if (Math.abs(targetW - defW) <= 8) {
          targetW = defW;
          targetH = defH;
        }
        applyDimensions(targetW, targetH);
        return;
      }

      if (isDraggingFrustum) {
        navigateToMinimapPoint(e.getX(), e.getY(), true);
      }
    }

    @Override
    public void mouseWheelMoved(MouseWheelEvent e) {
      wakeUp();
      if (zoomModel == null) return;
      final double rotation = e.getPreciseWheelRotation();
      if (rotation == 0) return;

      final double oldZoom = zoomModel.getZoomFactor();
      final double factor = Math.pow(1.12, -rotation);
      final double newZoom = Math.max(0.05, Math.min(10.0, oldZoom * factor));

      if (Math.abs(newZoom - oldZoom) > 1e-4) {
        zoomModel.setZoomFactor(newZoom);
        if (currentScale > 0 && canvasPane != null) {
          final double worldX = currentMinX + (e.getX() - currentOffsetX) / currentScale;
          final double worldY = currentMinY + (e.getY() - currentOffsetY) / currentScale;
          final Bounds vp = getViewportWorldBounds();
          if (vp != null && !vp.contains((int) Math.round(worldX), (int) Math.round(worldY))) {
            double cx = (worldX + vp.getX() + vp.getWidth() / 2.0) / 2.0;
            double cy = (worldY + vp.getY() + vp.getHeight() / 2.0) / 2.0;
            centerOnWorld(cx, cy);
          }
        }
        canvas.repaint();
      }
    }
  }
}
