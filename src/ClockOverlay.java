import com.github.kwhat.jnativehook.GlobalScreen;
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent;
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.font.TextAttribute;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * ClockOverlay 2.0 — мини-часы поверх всех окон.
 * Тёмная карточка с зелёным акцентом, тумблеры, автозапуск.
 */
public class ClockOverlay {

    /* ---------------- тема ---------------- */
    static final Color BG        = new Color(0x0E1113);
    static final Color CARD      = new Color(0x161A1D);
    static final Color CARD_HI   = new Color(0x1C2125);
    static final Color FIELD     = new Color(0x101416);
    static final Color BORDER    = new Color(0x252C2F);
    static final Color BORDER_HI = new Color(0x3B474C);
    static final Color GREEN     = new Color(0x35E0A1);
    static final Color GREEN_DK  = new Color(0x1E9C72);
    static final Color TEXT      = new Color(0xF1F5F4);
    static final Color DIM       = new Color(0x8B9498);
    static final Color MUTE      = new Color(0x5E696D);

    /* ---------------- конфиг ---------------- */
    static final String CONFIG_DIR  = System.getenv("APPDATA") + "\\ClockOverlay";
    static final String CONFIG_FILE = CONFIG_DIR + "\\config.properties";

    static final String RUN_KEY  = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run";
    static final String RUN_NAME = "ClockOverlay";

    static final int[] FONT_SIZES = {12, 14, 18};
    static final String[] SIZE_NAMES = {"Лилипуха", "Маленький", "Средний"};

    static final Color[] COLORS = {
            new Color(0xE8E8E8),
            new Color(0xB0B0B0),
            new Color(0xE0D5C0),
            new Color(0xA8D8C8),
            new Color(0xB8C8E0)
    };
    static final String[] COLOR_NAMES = {"Белый", "Серый", "Бежевый", "Мятный", "Голубой"};

    static volatile boolean recordingMode = false;
    static volatile Consumer<String> recordingCallback = null;

    /* ---------------- состояние ---------------- */
    private WidgetWindow window;
    private TrayIcon trayIcon;
    private MenuItem trayToggleItem;

    private int fontSize = 14;
    private Color textColor = COLORS[0];
    private int posX = -1;
    private int posY = -1;
    private boolean visible = true;
    private String hotkey = "F8";
    private boolean bare = false;
    private boolean autostart = false;

    private String timeText = "--:--";
    private Point dragOffset = null;
    private boolean hover = false;

    /* ================= запуск ================= */
    public static void main(String[] args) {
        boolean startupMode = false;
        boolean openSettings = false;
        boolean flipMode = false;
        for (String a : args) {
            if ("--startup".equalsIgnoreCase(a)) startupMode = true;
            if ("--settings".equalsIgnoreCase(a)) openSettings = true;
            if ("--flipmode".equalsIgnoreCase(a)) flipMode = true;
        }
        if ("1".equals(System.getenv("CLOCKOVERLAY_STARTUP"))) startupMode = true;

        final boolean startHidden = startupMode;
        final boolean settings = openSettings;
        final boolean flip = flipMode;
        SwingUtilities.invokeLater(() -> new ClockOverlay().init(startHidden, settings, flip));
    }

    private void init(boolean startHidden, boolean openSettings, boolean flipMode) {
        loadConfig();
        autostart = isAutostartEnabled();
        if (startHidden) visible = false;

        window = new WidgetWindow();
        window.setVisible(visible);

        setupTray();
        setupGlobalHotkey();

        Timer timer = new Timer(1000, e -> updateTime());
        timer.setInitialDelay(0);
        timer.start();

        if (openSettings) SwingUtilities.invokeLater(this::showSettings);

        // скрытый тест: через 2.5 с переключает режим (проверка на артефакты)
        if (flipMode) {
            Timer t = new Timer(2500, e -> { bare = !bare; window.resetVisuals(); });
            t.setRepeats(false);
            t.start();
        }
    }

    /* ================= виджет ================= */
    private class WidgetWindow extends JWindow {
        // прозрачные поля вокруг карточки: под сглаживание скруглений и обводку.
        // Раньше стояло 0 и окно обрезалось через setShape — Windows растеризует
        // скругление в 1-битную область, и левый верхний угол выходил «лесенкой».
        static final int MARGIN = 3;
        static final int PAD_L = 10;
        static final int PAD_R = 11;
        static final int PAD_T = 6;
        static final int PAD_B = 6;
        static final int RADIUS = 7;
        static final int BARE_PAD = 2;  // поле под обводку в режиме без подложки

        Font fTime;
        float dotDy;   // смещение центра цифр от базовой линии (по реальным метрикам)
        float glyphH;  // реальная высота цифр

        int cardW, cardH;

        WidgetWindow() {
            setBackground(new Color(0, 0, 0, 0));
            setAlwaysOnTop(true);
            setFocusableWindowState(false);
            setLayout(null);

            relayout();

            Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
            if (posX < 0 || posY < 0) {
                posX = screen.width - getWidth() - 24;
                posY = 18;
            }
            setLocation(posX, posY);

            MouseAdapter ma = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    if (e.isPopupTrigger()) { showMenu(e); return; }
                    if (SwingUtilities.isLeftMouseButton(e)) {
                        Point p = e.getLocationOnScreen();
                        dragOffset = new Point(p.x - getX(), p.y - getY());
                    }
                }
                @Override public void mouseReleased(MouseEvent e) {
                    if (e.isPopupTrigger()) { showMenu(e); return; }
                    if (dragOffset != null) {
                        posX = getX();
                        posY = getY();
                        saveConfig();
                        dragOffset = null;
                    }
                }
                @Override public void mouseClicked(MouseEvent e) {
                    if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                        showSettings();
                    }
                }
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e)  { hover = false; repaint(); }
            };
            MouseMotionAdapter mm = new MouseMotionAdapter() {
                @Override public void mouseDragged(MouseEvent e) {
                    if (dragOffset != null) {
                        Point p = e.getLocationOnScreen();
                        setLocation(p.x - dragOffset.x, p.y - dragOffset.y);
                    }
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(mm);
            setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }

        /** пересчёт размера окна под текущий режим (карточка / без подложки) */
        void relayout() {
            fTime = new Font("Consolas", Font.BOLD, fontSize);
            FontMetrics fm = getFontMetrics(fTime);
            int timeW = fm.stringWidth("00:00");

            // центр цифр по контуру глифа «0» — точка встаёт ровно по времени
            Rectangle2D db = fTime.createGlyphVector(
                    new java.awt.font.FontRenderContext(null, true, true), "0").getVisualBounds();
            dotDy = (float) db.getCenterY();
            glyphH = (float) db.getHeight();
            if (bare) {
                cardW = timeW;
                cardH = fm.getHeight();
                setSize(cardW + BARE_PAD * 2, cardH + BARE_PAD * 2);
            } else {
                cardW = PAD_L + 5 + 7 + timeW + PAD_R;
                cardH = PAD_T + (int) Math.ceil(glyphH) + PAD_B;
                setSize(cardW + MARGIN * 2, cardH + MARGIN * 2);
            }
            // окно прямоугольное и полностью прозрачное вокруг карточки:
            // скругления рисуем сами с антиалиасингом, без setShape/региона
            setBackground(new Color(0, 0, 0, 0));
            repaint();
        }

        /** полная перерисовка без артефактов: пересоздаём окно на том же месте */
        void resetVisuals() {
            Point loc = getLocation();
            boolean vis = isVisible();
            posX = loc.x;
            posY = loc.y;
            dispose();
            window = new WidgetWindow();
            window.setVisible(vis);
        }

        private void showMenu(MouseEvent e) {
            ArrayList<ZPopup.Item> items = new ArrayList<>();
            items.add(new ZPopup.Item(visible ? "Скрыть" : "Показать", ClockOverlay.this::toggleVisible, false));
            items.add(new ZPopup.Item("Настройки", ClockOverlay.this::showSettings, false));
            items.add(new ZPopup.Item(null, null, false));
            items.add(new ZPopup.Item("Выход", () -> { saveConfig(); System.exit(0); }, true));
            ZPopup.show(ClockOverlay.this, items, e.getXOnScreen(), e.getYOnScreen());
        }

        @Override
        public void paint(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

            // окно не непрозрачное — Swing не чистит буфер, и полупрозрачная подложка копится
            // с каждой перерисовкой (наведение мыши, смена минуты) → подложка темнеет до чёрной
            g.setBackground(new Color(0, 0, 0, 0));
            g.clearRect(0, 0, getWidth(), getHeight());
            // setShape/показ окна иногда возвращает окну непрозрачный фон — держим его прозрачным
            if (getBackground() != null && getBackground().getAlpha() != 0) setBackground(new Color(0, 0, 0, 0));

            int m = MARGIN;
            float tx, ty;

            /* режим без подложки: только белое время с чёрной обводкой */
            if (bare) {
                g.setFont(fTime);
                FontMetrics fmB = g.getFontMetrics();
                tx = BARE_PAD;
                ty = BARE_PAD + fmB.getAscent();
                g.setColor(new Color(0, 0, 0, 130));
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        if (dx == 0 && dy == 0) continue;
                        g.drawString(timeText, tx + dx, ty + dy);
                    }
                }
                g.setColor(Color.WHITE);
                g.drawString(timeText, tx, ty);
                g.dispose();
                return;
            }

            // подложка — чёрный полупрозрачный фон + тонкая нейтральная обводка, без тени;
            // плотность одинаковая при наведении (иначе при перерисовке она «темнеет»)
            g.setColor(new Color(0, 0, 0, 185));
            g.fillRoundRect(m, m, cardW, cardH, RADIUS * 2, RADIUS * 2);
            g.setStroke(new BasicStroke(1f));
            g.setColor(hover ? new Color(255, 255, 255, 72) : new Color(255, 255, 255, 44));
            g.draw(new RoundRectangle2D.Float(m + 0.5f, m + 0.5f, cardW - 1f, cardH - 1f, RADIUS * 2, RADIUS * 2));

            int dotX = m + PAD_L + 2;

            // время — центрируем по контуру цифр, а не по метрикам шрифта
            g.setFont(fTime);
            tx = dotX + 7;
            ty = m + cardH / 2f - dotDy;

            // зелёная точка — маленькая и приглушённая, ровно по центру цифр
            float cy = ty + dotDy;
            g.setColor(new Color(0x35, 0xE0, 0xA1, 22));
            g.fill(new Ellipse2D.Float(dotX - 3f, cy - 3f, 6, 6));
            g.setColor(new Color(0x2A, 0xA8, 0x80));
            g.fill(new Ellipse2D.Float(dotX - 1.8f, cy - 1.8f, 3.6f, 3.6f));

            // обводка — всегда включена (без настройки)
            {
                g.setColor(new Color(0, 0, 0, 150));
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        if (dx == 0 && dy == 0) continue;
                        g.drawString(timeText, tx + dx, ty + dy);
                    }
                }
            }
            g.setColor(textColor);
            g.drawString(timeText, tx, ty);

            g.dispose();
        }
    }

    /* ================= трей ================= */
    private void setupTray() {
        if (!SystemTray.isSupported()) return;
        try {
            SystemTray tray = SystemTray.getSystemTray();
            int size = tray.getTrayIconSize().width;
            Image iconImage = createAppIcon(size);

            PopupMenu menu = new PopupMenu();
            trayToggleItem = new MenuItem(visible ? "Скрыть" : "Показать");
            trayToggleItem.addActionListener(a -> toggleVisible());
            menu.add(trayToggleItem);

            MenuItem settings = new MenuItem("Настройки");
            settings.addActionListener(a -> SwingUtilities.invokeLater(this::showSettings));
            menu.add(settings);

            menu.addSeparator();

            MenuItem exit = new MenuItem("Выход");
            exit.addActionListener(a -> { saveConfig(); System.exit(0); });
            menu.add(exit);

            trayIcon = new TrayIcon(iconImage, "ClockOverlay", menu);
            trayIcon.setImageAutoSize(true);
            trayIcon.addActionListener(a -> toggleVisible());
            tray.add(trayIcon);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void toggleVisible() {
        visible = !visible;
        window.setVisible(visible);
        if (trayToggleItem != null) trayToggleItem.setLabel(visible ? "Скрыть" : "Показать");
        saveConfig();
    }

    private void updateTime() {
        LocalTime now = LocalTime.now();
        String t = String.format("%02d:%02d", now.getHour(), now.getMinute());
        if (!t.equals(timeText)) {
            timeText = t;
            if (window != null) window.repaint();
        }
    }

    /* ================= хоткей ================= */
    private void setupGlobalHotkey() {
        try {
            Logger logger = Logger.getLogger(GlobalScreen.class.getPackage().getName());
            logger.setLevel(Level.OFF);
            logger.setUseParentHandlers(false);

            GlobalScreen.registerNativeHook();
            GlobalScreen.addNativeKeyListener(new NativeKeyListener() {
                @Override public void nativeKeyPressed(NativeKeyEvent e) {
                    String keyText = NativeKeyEvent.getKeyText(e.getKeyCode());

                    if (recordingMode) {
                        if (keyText.equalsIgnoreCase("Escape")) {
                            Consumer<String> cb = recordingCallback;
                            recordingMode = false;
                            recordingCallback = null;
                            if (cb != null) cb.accept(null);
                            return;
                        }
                        if (keyText.equalsIgnoreCase("Shift") || keyText.equalsIgnoreCase("Ctrl")
                                || keyText.equalsIgnoreCase("Alt") || keyText.equalsIgnoreCase("Meta")
                                || keyText.equalsIgnoreCase("Alt Graph")) {
                            return;
                        }
                        Consumer<String> cb = recordingCallback;
                        recordingMode = false;
                        recordingCallback = null;
                        if (cb != null) cb.accept(keyText);
                        return;
                    }

                    if (hotkey == null || hotkey.isEmpty()) return;
                    if (keyText.equalsIgnoreCase(hotkey)) {
                        SwingUtilities.invokeLater(ClockOverlay.this::toggleVisible);
                    }
                }
                @Override public void nativeKeyReleased(NativeKeyEvent e) {}
                @Override public void nativeKeyTyped(NativeKeyEvent e) {}
            });
        } catch (Throwable e) {
            System.err.println("hotkey hook failed: " + e);
        }
    }

    /* ================= настройки ================= */
    private void showSettings() {
        SettingsDialog dlg = new SettingsDialog();
        dlg.setVisible(true);
    }

    private class SettingsDialog extends JDialog {
        final int CARD_W = 372;
        final int M = 8;
        final int PAD = 11;
        final int HEAD_H = 38;
        final int ROW_SIZE = 54, ROW_COLOR = 54, ROW_BARE = 50, ROW_AUTO = 54, ROW_HOTKEY = 50, ROW_GAP = 8;

        int cardH;
        int ySize, yColor, yBare, yAuto, yHotkey;

        ZSegmented segSize;
        ZSwatches swatches;
        ZToggle tgCard, tgAuto;
        ZField fHotkey;
        ZButton bClose;
        ZIconButton bX;

        String capturedHotkey;

        SettingsDialog() {
            super((Frame) null, "ClockOverlay", true);
            setUndecorated(true);
            setBackground(new Color(0, 0, 0, 0));
            setIconImage(createAppIcon(64));
            setAlwaysOnTop(true);

            capturedHotkey = hotkey;

            int y = PAD + HEAD_H;
            ySize = y;      y += ROW_SIZE + ROW_GAP;
            yColor = y;     y += ROW_COLOR + ROW_GAP;
            yBare = y;      y += ROW_BARE + ROW_GAP;
            yAuto = y;      y += ROW_AUTO + ROW_GAP;
            yHotkey = y;    y += ROW_HOTKEY;
            y += 10;
            int yButtons = y;
            y += 30;
            cardH = y + PAD;

            setSize(CARD_W + M * 2, cardH + M * 2);
            setShape(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 34, 34));
            setLocationRelativeTo(null);

            JPanel root = new JPanel(null) {
                @Override protected void paintComponent(Graphics g0) {
                    Graphics2D g = (Graphics2D) g0.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

                    // тень
                    for (int i = M; i >= 1; i--) {
                        g.setColor(new Color(0, 0, 0, 6));
                        g.fillRoundRect(M - i, M - i + 1, CARD_W + 2 * i, cardH + 2 * i, 18 + i * 2, 18 + i * 2);
                    }
                    // фон
                    g.setColor(BG);
                    g.fillRoundRect(M, M, CARD_W, cardH, 18, 18);
                    g.setColor(BORDER);
                    g.setStroke(new BasicStroke(1f));
                    g.draw(new RoundRectangle2D.Float(M + 0.5f, M + 0.5f, CARD_W - 1f, cardH - 1f, 18, 18));

                    int x0 = M + PAD;
                    int wRow = CARD_W - PAD * 2;

                    /* шапка */
                    int hx = x0 + 2, hy = M + 18;
                    g.setColor(new Color(0x35, 0xE0, 0xA1, 45));
                    g.fill(new Ellipse2D.Float(hx - 4, hy - 4, 8, 8));
                    g.setColor(GREEN);
                    g.fill(new Ellipse2D.Float(hx - 2.5f, hy - 2.5f, 5, 5));

                    g.setFont(tracked(ui(10.5f, Font.BOLD), 0.14f));
                    g.setColor(TEXT);
                    g.drawString("CLOCK OVERLAY", hx + 11, hy + 4);

                    g.setFont(ui(8.5f, Font.PLAIN));
                    g.setColor(DIM);
                    g.drawString("мини-часы поверх всех окон", hx + 11, hy + 15);

                    /* карточки */
                    drawCard(g, x0, M + ySize, wRow, ROW_SIZE);
                    drawCard(g, x0, M + yColor, wRow, ROW_COLOR);
                    drawCard(g, x0, M + yBare, wRow, ROW_BARE);
                    drawCard(g, x0, M + yAuto, wRow, ROW_AUTO);
                    drawCard(g, x0, M + yHotkey, wRow, ROW_HOTKEY);

                    /* подписи */
                    rowTitle(g, x0, M + ySize, "РАЗМЕР", "размер цифр виджета", false);
                    rowTitle(g, x0, M + yColor, "ЦВЕТ", "цвет цифр", false);

                    glyphCard(g, x0 + 14, M + yBare + ROW_BARE / 2 - 7, 14);
                    rowTitle(g, x0, M + yBare, "ПОДЛОЖКА", "тёмная карточка под временем", true);

                    checkSquare(g, x0 + 14, M + yAuto + ROW_AUTO / 2 - 8, 16);
                    rowTitle(g, x0, M + yAuto, "АВТОЗАПУСК В ТРЕЕ", "стартует при входе в Windows", true);

                    glyph(g, x0 + 14, M + yHotkey + ROW_HOTKEY / 2 - 7, 14, 3);
                    rowTitle(g, x0, M + yHotkey, "ХОТКЕЙ", "скрыть / показать", true);

                    g.dispose();
                }
            };
            root.setOpaque(false);
            setContentPane(root);

            /* контролы */
            int wRow = CARD_W - PAD * 2;
            int x0 = M + PAD;

            segSize = new ZSegmented(SIZE_NAMES);
            int idx = 0;
            for (int i = 0; i < FONT_SIZES.length; i++) if (FONT_SIZES[i] == fontSize) { idx = i; break; }
            segSize.setSelected(idx);
            segSize.setBounds(x0 + wRow - 6 - 186, M + ySize + 14, 186, 26);
            segSize.setChangeListener(this::liveApply);
            root.add(segSize);

            swatches = new ZSwatches(COLORS);
            int cIdx = 0;
            for (int i = 0; i < COLORS.length; i++) if (COLORS[i].equals(textColor)) { cIdx = i; break; }
            swatches.setSelected(cIdx);
            swatches.setBounds(x0 + wRow - 6 - 136, M + yColor + 14, 136, 26);
            swatches.setChangeListener(this::liveApply);
            root.add(swatches);

            tgCard = new ZToggle(!bare);
            tgCard.setBounds(x0 + wRow - 6 - 40, M + yBare + (ROW_BARE - 20) / 2, 40, 20);
            tgCard.setListener(on -> liveApply());
            root.add(tgCard);

            tgAuto = new ZToggle(autostart);
            tgAuto.setEnabled(canAutostart());
            tgAuto.setBounds(x0 + wRow - 6 - 40, M + yAuto + (ROW_AUTO - 20) / 2, 40, 20);
            tgAuto.setListener(on -> {
                autostart = on;
                boolean ok = setAutostart(on);
                if (!ok) {
                    autostart = !on;
                    tgAuto.setOn(!on);
                }
                saveConfig();
                root.repaint();
            });
            root.add(tgAuto);

            fHotkey = new ZField(hotkey);
            fHotkey.setBounds(x0 + wRow - 6 - 140, M + yHotkey + (ROW_HOTKEY - 26) / 2, 140, 26);
            fHotkey.addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    if (recordingMode) return;
                    fHotkey.setRecording(true);
                    recordingMode = true;
                    recordingCallback = keyText -> SwingUtilities.invokeLater(() -> {
                        fHotkey.setRecording(false);
                        if (keyText != null) {
                            capturedHotkey = keyText;
                            fHotkey.setText(keyText);
                            liveApply();
                        } else {
                            fHotkey.setText(capturedHotkey);
                        }
                    });
                }
            });
            root.add(fHotkey);

            bClose = new ZButton("ЗАКРЫТЬ", false);
            bClose.setBounds(x0 + wRow - 6 - 118, M + yButtons, 118, 30);
            bClose.addActionListener(e -> { recordingMode = false; recordingCallback = null; dispose(); });
            root.add(bClose);

            bX = new ZIconButton();
            bX.setBounds(M + CARD_W - PAD - 20, M + 9, 20, 20);
            bX.addActionListener(e -> { recordingMode = false; recordingCallback = null; dispose(); });
            root.add(bX);

            /* перетаскивание за шапку */
            MouseAdapter drag = new MouseAdapter() {
                Point off;
                @Override public void mousePressed(MouseEvent e) {
                    if (e.getY() < M + HEAD_H) off = e.getPoint();
                }
                @Override public void mouseReleased(MouseEvent e) { off = null; }
                @Override public void mouseDragged(MouseEvent e) {
                    if (off != null) {
                        Point p = e.getLocationOnScreen();
                        setLocation(p.x - off.x, p.y - off.y);
                    }
                }
            };
            root.addMouseListener(drag);
            root.addMouseMotionListener(drag);

            /* Esc */
            root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"), "esc");
            root.getActionMap().put("esc", new AbstractAction() {
                @Override public void actionPerformed(ActionEvent e) {
                    recordingMode = false;
                    recordingCallback = null;
                    dispose();
                }
            });
        }

        /** всё применяется сразу при переключении — без кнопки «Сохранить» */
        private void liveApply() {
            fontSize = FONT_SIZES[segSize.getSelected()];
            textColor = COLORS[swatches.getSelected()];
            bare = !tgCard.isOn();
            hotkey = capturedHotkey;
            window.resetVisuals();
            saveConfig();
        }

        private void drawCard(Graphics2D g, int x, int y, int w, int h) {
            g.setColor(CARD);
            g.fillRoundRect(x, y, w, h, 12, 12);
            g.setColor(BORDER);
            g.setStroke(new BasicStroke(1f));
            g.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1f, h - 1f, 12, 12));
        }

        private void rowTitle(Graphics2D g, int x0, int y, String title, String sub, boolean withIcon) {
            int tx = x0 + (withIcon ? 38 : 14);
            g.setFont(tracked(ui(8.5f, Font.BOLD), 0.10f));
            g.setColor(TEXT);
            g.drawString(title, tx, y + 21);
            g.setFont(ui(8f, Font.PLAIN));
            g.setColor(MUTE);
            g.drawString(sub, tx, y + 33);
        }

        /** иконка «подложка»: карточка с зелёной точкой */
        private void glyphCard(Graphics2D g, int x, int y, int s) {
            Graphics2D gg = (Graphics2D) g.create();
            gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            gg.setColor(new Color(0x1C, 0x21, 0x25));
            gg.fill(new RoundRectangle2D.Float(x, y, s, s, 4, 4));
            gg.setColor(new Color(0x8B, 0x94, 0x98));
            gg.setStroke(new BasicStroke(1.2f));
            gg.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, s - 1f, s - 1f, 4, 4));
            gg.setColor(new Color(0x2A, 0xA8, 0x80));
            gg.fill(new Ellipse2D.Float(x + 3, y + s / 2f - 1.5f, 3, 3));
            gg.setColor(new Color(0x8B, 0x94, 0x98));
            gg.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            gg.drawLine(x + 8, y + s / 2 - 1, x + s - 3, y + s / 2 - 1);
            gg.dispose();
        }

        private void checkSquare(Graphics2D g, int x, int y, int s) {
            boolean on = tgAuto != null ? tgAuto.isOn() : autostart;
            g.setColor(on ? GREEN : FIELD);
            g.fillRoundRect(x, y, s, s, 6, 6);
            if (on) {
                g.setColor(new Color(0x0E, 0x14, 0x12));
                g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(x + 5, y + 9, x + 8, y + 12);
                g.drawLine(x + 8, y + 12, x + 13, y + 6);
            } else {
                g.setColor(BORDER_HI);
                g.setStroke(new BasicStroke(1f));
                g.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, s - 1f, s - 1f, 6, 6));
            }
        }

        /** 0 — обводка, 3 — клавиатура */
        private void glyph(Graphics2D g, int x, int y, int s, int type) {
            Graphics2D gg = (Graphics2D) g.create();
            gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            gg.setColor(new Color(0x8B, 0x94, 0x98));
            gg.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (type == 3) {
                gg.drawRoundRect(x, y + 3, s, s - 6, 4, 4);
                gg.drawLine(x + 4, y + 7, x + 5, y + 7);
                gg.drawLine(x + 8, y + 7, x + 9, y + 7);
                gg.drawLine(x + 12, y + 7, x + 13, y + 7);
                gg.drawLine(x + 6, y + 10, x + 11, y + 10);
            } else {
                gg.setFont(ui(13f, Font.BOLD));
                gg.drawString("A", x + 3, y + s - 2);
                gg.setColor(new Color(0x35, 0xE0, 0xA1, 150));
                gg.drawRoundRect(x - 1, y + 1, s + 2, s - 1, 3, 3);
            }
            gg.dispose();
        }
    }

    /* ================= автозапуск ================= */
    static String appExePath() {
        String p = System.getProperty("jpackage.app-path");
        if (p != null && !p.isEmpty() && new java.io.File(p).isFile()) return p;
        return null;
    }

    static boolean canAutostart() {
        return appExePath() != null;
    }

    static boolean isAutostartEnabled() {
        try {
            Process pr = new ProcessBuilder("reg", "query", RUN_KEY, "/v", RUN_NAME)
                    .redirectErrorStream(true).start();
            String out = new String(pr.getInputStream().readAllBytes());
            pr.waitFor();
            return out != null && out.toLowerCase().contains("clockoverlay.exe");
        } catch (Exception e) {
            return false;
        }
    }

    static boolean setAutostart(boolean on) {
        String exe = appExePath();
        if (exe == null) return false;
        try {
            Process pr;
            if (on) {
                pr = new ProcessBuilder("reg", "add", RUN_KEY, "/v", RUN_NAME, "/t", "REG_SZ",
                        "/d", "\"" + exe + "\" --startup", "/f")
                        .redirectErrorStream(true).start();
            } else {
                pr = new ProcessBuilder("reg", "delete", RUN_KEY, "/v", RUN_NAME, "/f")
                        .redirectErrorStream(true).start();
            }
            pr.getInputStream().readAllBytes();
            return pr.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /* ================= конфиг ================= */
    private void loadConfig() {
        Properties c = new Properties();
        try {
            Path path = Paths.get(CONFIG_FILE);
            if (Files.exists(path)) {
                try (InputStream in = Files.newInputStream(path)) { c.load(in); }
                fontSize = Integer.parseInt(c.getProperty("fontSize", "18"));
                String hex = c.getProperty("color", "E8E8E8").replace("0x", "");
                textColor = new Color(Integer.parseInt(hex, 16));
                posX = Integer.parseInt(c.getProperty("posX", "-1"));
                posY = Integer.parseInt(c.getProperty("posY", "-1"));
                visible = Boolean.parseBoolean(c.getProperty("visible", "true"));
                hotkey = c.getProperty("hotkey", "F8");
                bare = Boolean.parseBoolean(c.getProperty("bare", "false"));
                bare = Boolean.parseBoolean(c.getProperty("bare", "false"));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void saveConfig() {
        try {
            Files.createDirectories(Paths.get(CONFIG_DIR));
            Properties c = new Properties();
            c.setProperty("fontSize", String.valueOf(fontSize));
            c.setProperty("color", String.format("%06X", textColor.getRGB() & 0xFFFFFF));
            c.setProperty("posX", String.valueOf(posX));
            c.setProperty("posY", String.valueOf(posY));
            c.setProperty("visible", String.valueOf(visible));
            c.setProperty("hotkey", hotkey);
            c.setProperty("bare", String.valueOf(bare));
            c.setProperty("bare", String.valueOf(bare));
            try (OutputStream out = Files.newOutputStream(Paths.get(CONFIG_FILE))) {
                c.store(out, "ClockOverlay config");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /* ================= иконка ================= */
    static Image createAppIcon(int size) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(
                size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        int pad = Math.max(1, size / 16);
        int box = size - pad * 2;
        int r = Math.max(4, size / 5);

        g.setColor(new Color(0x15, 0x1A, 0x1D));
        g.fillRoundRect(pad, pad, box, box, r, r);
        g.setColor(new Color(0x2A, 0x33, 0x36));
        g.setStroke(new BasicStroke(Math.max(1f, size / 32f)));
        g.drawRoundRect(pad, pad, box, box, r, r);

        int cx = size / 2, cy = size / 2;
        int rad = (int) (box * 0.30);
        g.setColor(new Color(0xA7, 0x8B, 0xFA));
        g.setStroke(new BasicStroke(Math.max(1.6f, size / 14f)));
        g.draw(new Ellipse2D.Float(cx - rad, cy - rad, rad * 2, rad * 2));

        g.setColor(new Color(0xF1, 0xF5, 0xF4));
        g.setStroke(new BasicStroke(Math.max(1.6f, size / 13f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(cx, cy, cx, cy - (int) (rad * 0.62));
        g.drawLine(cx, cy, cx + (int) (rad * 0.50), cy);

        g.dispose();
        return img;
    }

    /* ================= утилиты ================= */
    static Font ui(float size, int style) {
        Font f = new Font("Segoe UI", style, Math.max(1, Math.round(size)));
        return f.deriveFont(size);
    }

    static Font tracked(Font f, float amount) {
        Map<TextAttribute, Object> m = new HashMap<>();
        m.put(TextAttribute.TRACKING, amount);
        return f.deriveFont(m);
    }

    /* ================= кастомные контролы ================= */
    static class ZToggle extends JComponent {
        interface Listener { void changed(boolean on); }

        private boolean on;
        private float anim;
        private Timer timer;
        private boolean hover;
        private Listener listener;

        ZToggle(boolean on) {
            this.on = on;
            this.anim = on ? 1f : 0f;
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setOpaque(false);
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
                @Override public void mouseClicked(MouseEvent e) {
                    if (!isEnabled()) return;
                    setOn(!ZToggle.this.on);
                    if (listener != null) listener.changed(ZToggle.this.on);
                }
            });
        }

        void setListener(Listener l) { this.listener = l; }

        boolean isOn() { return on; }

        void setOn(boolean v) {
            on = v;
            animate();
        }

        private void animate() {
            if (timer != null && timer.isRunning()) timer.stop();
            final float target = on ? 1f : 0f;
            timer = new Timer(12, e -> {
                float d = target - anim;
                if (Math.abs(d) < 0.06f) {
                    anim = target;
                    timer.stop();
                } else {
                    anim += d * 0.35f;
                }
                repaint();
            });
            timer.start();
        }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            int th = h;
            Color track = on ? GREEN : FIELD;
            if (!isEnabled()) track = FIELD;
            g.setColor(track);
            g.fillRoundRect(0, 0, w, th, th, th);
            if (!on) {
                g.setColor(hover && isEnabled() ? BORDER_HI : BORDER);
                g.setStroke(new BasicStroke(1f));
                g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, th - 1f, th, th));
            }
            int knob = th - 6;
            float kx = 3 + anim * (w - knob - 6);
            g.setColor(new Color(0, 0, 0, 40));
            g.fillOval((int) kx, 4, knob, knob);
            g.setColor(Color.WHITE);
            g.fillOval((int) kx, 3, knob, knob);
            g.dispose();
        }
    }

    static class ZSegmented extends JComponent {
        private final String[] opts;
        private int selected;
        private int hoverIdx = -1;
        private Runnable onChange;

        ZSegmented(String[] opts) {
            this.opts = opts;
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseMoved(MouseEvent e) {
                    int i = idxAt(e.getX());
                    if (i != hoverIdx) { hoverIdx = i; repaint(); }
                }
                @Override public void mouseExited(MouseEvent e) { hoverIdx = -1; repaint(); }
                @Override public void mouseClicked(MouseEvent e) {
                    int i = idxAt(e.getX());
                    if (i >= 0 && i != selected) {
                        selected = i;
                        repaint();
                        if (onChange != null) onChange.run();
                    }
                }
            });
            addMouseMotionListener(new MouseMotionAdapter() {
                @Override public void mouseMoved(MouseEvent e) {
                    int i = idxAt(e.getX());
                    if (i != hoverIdx) { hoverIdx = i; repaint(); }
                }
            });
        }

        private int idxAt(int x) {
            int seg = getWidth() / opts.length;
            int i = x / Math.max(1, seg);
            return Math.min(opts.length - 1, Math.max(0, i));
        }

        int getSelected() { return selected; }
        void setSelected(int i) { selected = i; repaint(); }
        void setChangeListener(Runnable r) { this.onChange = r; }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g.setColor(FIELD);
            g.fillRoundRect(0, 0, w, h, 9, 9);
            g.setColor(BORDER);
            g.setStroke(new BasicStroke(1f));
            g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f, 9, 9));

            int seg = w / opts.length;
            for (int i = 0; i < opts.length; i++) {
                int x = i * seg;
                if (i == selected) {
                    g.setColor(new Color(0x35, 0xE0, 0xA1, 38));
                    g.fillRoundRect(x + 3, 3, seg - 6, h - 6, 7, 7);
                    g.setColor(new Color(0x35, 0xE0, 0xA1, 120));
                    g.setStroke(new BasicStroke(1f));
                    g.draw(new RoundRectangle2D.Float(x + 3.5f, 3.5f, seg - 7f, h - 7f, 7, 7));
                } else if (i == hoverIdx) {
                    g.setColor(new Color(255, 255, 255, 10));
                    g.fillRoundRect(x + 3, 3, seg - 6, h - 6, 7, 7);
                }
                g.setFont(ui(9f, i == selected ? Font.BOLD : Font.PLAIN));
                FontMetrics fm = g.getFontMetrics();
                String t = opts[i];
                g.setColor(i == selected ? GREEN : DIM);
                g.drawString(t, x + (seg - fm.stringWidth(t)) / 2f,
                        (h - fm.getHeight()) / 2f + fm.getAscent());
            }
            g.dispose();
        }
    }

    static class ZSwatches extends JComponent {
        private final Color[] colors;
        private int selected;
        private int hoverIdx = -1;
        private Runnable onChange;

        ZSwatches(Color[] colors) {
            this.colors = colors;
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter ma = new MouseAdapter() {
                @Override public void mouseMoved(MouseEvent e) { upd(e.getX()); }
                @Override public void mouseExited(MouseEvent e) { hoverIdx = -1; repaint(); }
                @Override public void mouseClicked(MouseEvent e) {
                    int i = idxAt(e.getX());
                    if (i >= 0 && i != selected) {
                        selected = i;
                        repaint();
                        if (onChange != null) onChange.run();
                    }
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        private void upd(int x) {
            int i = idxAt(x);
            if (i != hoverIdx) { hoverIdx = i; repaint(); }
        }

        private int idxAt(int x) {
            int step = getWidth() / colors.length;
            int i = x / Math.max(1, step);
            return (i < 0 || i >= colors.length) ? -1 : i;
        }

        int getSelected() { return selected; }
        void setSelected(int i) { selected = i; repaint(); }
        void setChangeListener(Runnable r) { this.onChange = r; }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int step = getWidth() / colors.length;
            int cy = getHeight() / 2;
            int r = 8;
            for (int i = 0; i < colors.length; i++) {
                int cx = i * step + step / 2;
                if (i == selected) {
                    g.setColor(new Color(0x35, 0xE0, 0xA1, 90));
                    g.fill(new Ellipse2D.Float(cx - r - 4, cy - r - 4, (r + 4) * 2, (r + 4) * 2));
                    g.setColor(GREEN);
                    g.setStroke(new BasicStroke(1.4f));
                    g.draw(new Ellipse2D.Float(cx - r - 3, cy - r - 3, (r + 3) * 2, (r + 3) * 2));
                } else if (i == hoverIdx) {
                    g.setColor(new Color(255, 255, 255, 18));
                    g.fill(new Ellipse2D.Float(cx - r - 3, cy - r - 3, (r + 3) * 2, (r + 3) * 2));
                }
                g.setColor(colors[i]);
                g.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
            }
            g.dispose();
        }
    }

    static class ZField extends JComponent {
        private String text;
        private boolean recording;

        ZField(String text) {
            this.text = text;
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        void setText(String t) { text = t; repaint(); }
        void setRecording(boolean r) { recording = r; repaint(); }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g.setColor(FIELD);
            g.fillRoundRect(0, 0, w, h, 8, 8);
            g.setColor(recording ? new Color(0xFF, 0xAA, 0x33) : BORDER);
            g.setStroke(new BasicStroke(1f));
            g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f, 8, 8));

            g.setFont(ui(10f, Font.BOLD));
            FontMetrics fm = g.getFontMetrics();
            String t = recording ? "нажми клавишу…" : text;
            g.setColor(recording ? new Color(0xFF, 0xAA, 0x33) : TEXT);
            g.drawString(t, (w - fm.stringWidth(t)) / 2f, (h - fm.getHeight()) / 2f + fm.getAscent());
            g.dispose();
        }
    }

    static class ZButton extends JComponent {
        private final String label;
        private final boolean primary;
        private boolean hover, down;
        private final ArrayList<ActionListener> listeners = new ArrayList<>();

        ZButton(String label, boolean primary) {
            this.label = label;
            this.primary = primary;
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter ma = new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; down = false; repaint(); }
                @Override public void mousePressed(MouseEvent e) { down = true; repaint(); }
                @Override public void mouseReleased(MouseEvent e) {
                    boolean was = down;
                    down = false;
                    repaint();
                    if (was && contains(e.getPoint())) {
                        for (ActionListener l : listeners) l.actionPerformed(new ActionEvent(ZButton.this, 0, label));
                    }
                }
            };
            addMouseListener(ma);
        }

        void addActionListener(ActionListener l) { listeners.add(l); }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            if (primary) {
                Color c = down ? new Color(0x25, 0xB8, 0x82) : (hover ? new Color(0x45, 0xEB, 0xAE) : GREEN);
                g.setColor(c);
                g.fillRoundRect(0, 0, w, h, 9, 9);
            } else {
                g.setColor(hover ? CARD_HI : FIELD);
                g.fillRoundRect(0, 0, w, h, 9, 9);
                g.setColor(hover ? BORDER_HI : BORDER);
                g.setStroke(new BasicStroke(1f));
                g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f, 9, 9));
            }
            g.setFont(tracked(ui(9.5f, Font.BOLD), 0.08f));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(primary ? new Color(0x08, 0x1A, 0x14) : TEXT);
            g.drawString(label, (w - fm.stringWidth(label)) / 2f, (h - fm.getHeight()) / 2f + fm.getAscent());
            g.dispose();
        }
    }

    static class ZIconButton extends JComponent {
        private boolean hover;
        private final ArrayList<ActionListener> listeners = new ArrayList<>();

        ZIconButton() {
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
                @Override public void mouseClicked(MouseEvent e) {
                    for (ActionListener l : listeners) l.actionPerformed(new ActionEvent(ZIconButton.this, 0, "x"));
                }
            });
        }

        void addActionListener(ActionListener l) { listeners.add(l); }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (hover) {
                g.setColor(CARD_HI);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
            }
            g.setColor(hover ? TEXT : DIM);
            g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int c = getWidth() / 2, o = 4;
            g.drawLine(c - o, c - o, c + o, c + o);
            g.drawLine(c + o, c - o, c - o, c + o);
            g.dispose();
        }
    }

    /* ================= тёмное контекстное меню ================= */
    static class ZPopup extends JWindow {
        static class Item {
            final String label;
            final Runnable action;
            final boolean danger;
            Item(String label, Runnable action, boolean danger) {
                this.label = label; this.action = action; this.danger = danger;
            }
        }

        private static final int PAD = 6, ITEM_H = 30, SEP_H = 9;
        private final ArrayList<Item> items;
        private int hoverIdx = -1;

        private ZPopup(ArrayList<Item> items) {
            this.items = items;
            setBackground(new Color(0, 0, 0, 0));
            setAlwaysOnTop(true);
            int w = 176;
            int h = PAD * 2;
            for (Item it : items) h += it.label == null ? SEP_H : ITEM_H;
            setSize(w, h);
            setShape(new RoundRectangle2D.Float(0, 0, w, h, 14, 14));
            setFocusableWindowState(true);

            addMouseListener(new MouseAdapter() {
                @Override public void mouseExited(MouseEvent e) { hoverIdx = -1; repaint(); }
                @Override public void mouseClicked(MouseEvent e) {
                    int i = idxAt(e.getY());
                    if (i >= 0 && items.get(i).label != null) {
                        Runnable r = items.get(i).action;
                        dispose();
                        if (r != null) SwingUtilities.invokeLater(r);
                    }
                }
            });
            addMouseMotionListener(new MouseMotionAdapter() {
                @Override public void mouseMoved(MouseEvent e) {
                    int i = idxAt(e.getY());
                    if (i != hoverIdx) { hoverIdx = i; repaint(); }
                }
            });
            addWindowFocusListener(new WindowFocusListener() {
                @Override public void windowGainedFocus(WindowEvent e) {}
                @Override public void windowLostFocus(WindowEvent e) { dispose(); }
            });
        }

        private int idxAt(int y) {
            int cy = PAD;
            for (int i = 0; i < items.size(); i++) {
                Item it = items.get(i);
                int hh = it.label == null ? SEP_H : ITEM_H;
                if (y >= cy && y < cy + hh) return it.label == null ? -1 : i;
                cy += hh;
            }
            return -1;
        }

        static void show(ClockOverlay app, ArrayList<Item> items, int x, int y) {
            ZPopup p = new ZPopup(items);
            Dimension sc = Toolkit.getDefaultToolkit().getScreenSize();
            int px = Math.min(x, sc.width - p.getWidth() - 6);
            int py = Math.min(y, sc.height - p.getHeight() - 6);
            p.setLocation(px, py);
            p.setVisible(true);
            p.toFront();
        }

        @Override public void paint(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();

            for (int i = 4; i >= 1; i--) {
                g.setColor(new Color(0, 0, 0, 8));
                g.fillRoundRect(-i, -i + 2, w + i * 2, h + i * 2, 14 + i * 2, 14 + i * 2);
            }
            g.setColor(new Color(0x18, 0x1D, 0x20));
            g.fillRoundRect(0, 0, w, h, 14, 14);
            g.setColor(BORDER);
            g.setStroke(new BasicStroke(1f));
            g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f, 14, 14));

            int cy = PAD;
            for (int i = 0; i < items.size(); i++) {
                Item it = items.get(i);
                if (it.label == null) {
                    g.setColor(new Color(0x25, 0x2C, 0x2F));
                    g.fillRect(10, cy + SEP_H / 2, w - 20, 1);
                    cy += SEP_H;
                    continue;
                }
                if (i == hoverIdx) {
                    g.setColor(new Color(0x22, 0x28, 0x2C));
                    g.fillRoundRect(4, cy + 1, w - 8, ITEM_H - 2, 8, 8);
                }
                g.setFont(ui(10f, Font.PLAIN));
                FontMetrics fm = g.getFontMetrics();
                g.setColor(it.danger ? new Color(0xE8, 0x7C, 0x7C) : TEXT);
                g.drawString(it.label, 14, cy + (ITEM_H - fm.getHeight()) / 2f + fm.getAscent());
                cy += ITEM_H;
            }
            g.dispose();
        }
    }
}
