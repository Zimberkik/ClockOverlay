using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.Globalization;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
using System.Windows.Forms;
using Microsoft.Win32;

namespace ClockOverlaySetup
{
    static class C
    {
        public static readonly Color Bg = Color.FromArgb(43, 45, 50);
        public static readonly Color Head = Color.FromArgb(51, 54, 60);
        public static readonly Color Panel = Color.FromArgb(58, 61, 68);
        public static readonly Color PanelHot = Color.FromArgb(76, 80, 90);
        public static readonly Color PanelDown = Color.FromArgb(70, 73, 80);
        public static readonly Color Field = Color.FromArgb(46, 49, 54);
        public static readonly Color Text = Color.FromArgb(237, 239, 242);
        public static readonly Color Muted = Color.FromArgb(179, 185, 195);
        public static readonly Color Line = Color.FromArgb(69, 73, 83);
        public static readonly Color Green = Color.FromArgb(155, 215, 154);
        public static readonly Color GreenHot = Color.FromArgb(178, 233, 177);
        public static readonly Color GreenDown = Color.FromArgb(127, 180, 126);
        public static readonly Color Dark = Color.FromArgb(32, 36, 41);
        public static readonly Color Red = Color.FromArgb(224, 91, 74);
    }

    static class P
    {
        public const string Name = "ClockOverlay";
        public const string Version = "2.1";
        public const string Author = "Zimberkik";
        public const string Payload = "payload.zip";
        public const string RegKey = "Software\\ZimSoft\\ClockOverlay";
        public const string RunName = "ClockOverlay";
    }

    // ---------- двуязычность ----------
    static class Lang
    {
        public static bool En;

        static readonly Dictionary<string, string> Ru = new Dictionary<string, string>();
        static readonly Dictionary<string, string> EnDict = new Dictionary<string, string>();

        static Lang()
        {
            Ru["window"] = "Установка ClockOverlay";
            Ru["subtitle"] = "Оверлей времени  ·  " + P.Version;
            Ru["where"] = "Куда ставить";
            Ru["browse"] = "Обзор…";
            Ru["folderDlg"] = "Папка для ClockOverlay";
            Ru["hint"] = "Настройки и позиция оверлея хранятся в %APPDATA%\\ClockOverlay — они не удаляются.";
            Ru["options"] = "Параметры";
            Ru["cbDesktop"] = "Ярлык на рабочем столе";
            Ru["cbStart"] = "Ярлык в меню Пуск";
            Ru["cbAuto"] = "Автозапуск при входе в систему";
            Ru["cbLaunch"] = "Запустить ClockOverlay после установки";
            Ru["ready"] = "Готов к установке";
            Ru["install"] = "Установить";
            Ru["cancel"] = "Отмена";
            Ru["done"] = "Готово";
            Ru["copying"] = "Копирую файлы…";
            Ru["preparing"] = "Подготовка…";
            Ru["extracting"] = "Распаковка: {0} / {1}";
            Ru["filesOk"] = "Файлы на месте";
            Ru["shortcuts"] = "Ярлыки и автозапуск…";
            Ru["uninstKey"] = "Запись в «Программы и компоненты»…";
            Ru["statusDone"] = "Готово";
            Ru["installed"] = "Установлено в {0}";
            Ru["errPayload"] = "В установщике нет данных приложения (payload).";
            Ru["errWrite"] = "Не удалось записать {0}: {1}";
            Ru["errFail"] = "Установка не удалась:\n\n{0}";
            Ru["errTitle"] = "ClockOverlay";
            Ru["errDirBad"] = "Укажи нормальную папку установки.";
            Ru["errDirPath"] = "Некорректный путь.";
            Ru["errDirRoot"] = "Нельзя ставить прямо в корень диска — создай папку.";
            Ru["errDirWin"] = "Windows не любит, когда в него что-то ставят. Выбери другую папку.";
            Ru["shortcutDesc"] = "ClockOverlay — оверлей времени";
            Ru["footer"] = "GUI app  ·  MIT License  ·  @" + P.Author;

            EnDict["window"] = "ClockOverlay Setup";
            EnDict["subtitle"] = "Time overlay  ·  " + P.Version;
            EnDict["where"] = "Install location";
            EnDict["browse"] = "Browse…";
            EnDict["folderDlg"] = "Folder for ClockOverlay";
            EnDict["hint"] = "Settings and overlay position live in %APPDATA%\\ClockOverlay — they are kept.";
            EnDict["options"] = "Options";
            EnDict["cbDesktop"] = "Desktop shortcut";
            EnDict["cbStart"] = "Start menu shortcut";
            EnDict["cbAuto"] = "Start automatically at logon";
            EnDict["cbLaunch"] = "Launch ClockOverlay after installation";
            EnDict["ready"] = "Ready to install";
            EnDict["install"] = "Install";
            EnDict["cancel"] = "Cancel";
            EnDict["done"] = "Done";
            EnDict["copying"] = "Copying files…";
            EnDict["preparing"] = "Preparing…";
            EnDict["extracting"] = "Extracting: {0} / {1}";
            EnDict["filesOk"] = "Files are in place";
            EnDict["shortcuts"] = "Shortcuts and autostart…";
            EnDict["uninstKey"] = "Registering in Programs and Features…";
            EnDict["statusDone"] = "Done";
            EnDict["installed"] = "Installed to {0}";
            EnDict["errPayload"] = "The installer has no application data (payload).";
            EnDict["errWrite"] = "Could not write {0}: {1}";
            EnDict["errFail"] = "Installation failed:\n\n{0}";
            EnDict["errTitle"] = "ClockOverlay";
            EnDict["errDirBad"] = "Choose a valid install folder.";
            EnDict["errDirPath"] = "Invalid path.";
            EnDict["errDirRoot"] = "Can't install into the drive root — create a folder.";
            EnDict["errDirWin"] = "Windows doesn't like things installed inside it. Pick another folder.";
            EnDict["shortcutDesc"] = "ClockOverlay — time overlay";
            EnDict["footer"] = "GUI app  ·  MIT License  ·  @" + P.Author;
        }

        public static string T(string key)
        {
            Dictionary<string, string> d = En ? EnDict : Ru;
            string v;
            return d.TryGetValue(key, out v) ? v : key;
        }

        public static string F(string key, params object[] args)
        {
            return string.Format(T(key), args);
        }

        public static void Load()
        {
            string v = null;
            try
            {
                using (RegistryKey k = Registry.CurrentUser.OpenSubKey(P.RegKey))
                    if (k != null) v = k.GetValue("Lang") as string;
            }
            catch { }

            if (v == "en") En = true;
            else if (v == "ru") En = false;
            else En = CultureInfo.CurrentUICulture.TwoLetterISOLanguageName != "ru";
        }

        public static void Save()
        {
            try
            {
                using (RegistryKey k = Registry.CurrentUser.CreateSubKey(P.RegKey))
                    k.SetValue("Lang", En ? "en" : "ru", RegistryValueKind.String);
            }
            catch { }
        }
    }

    // ---------- плоская кнопка ----------
    class FlatBtn : Button
    {
        public Color BaseColor = C.Panel, HotColor = C.PanelHot, DownColor = C.PanelDown, TextColor = C.Text;
        bool hot, down;

        public FlatBtn()
        {
            FlatStyle = FlatStyle.Flat;
            FlatAppearance.BorderSize = 0;
            SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer
                     | ControlStyles.UserPaint | ControlStyles.ResizeRedraw, true);
            Cursor = Cursors.Hand;
        }

        protected override void OnMouseEnter(EventArgs e) { hot = true; Invalidate(); base.OnMouseEnter(e); }
        protected override void OnMouseLeave(EventArgs e) { hot = false; down = false; Invalidate(); base.OnMouseLeave(e); }
        protected override void OnMouseDown(MouseEventArgs e) { down = true; Invalidate(); base.OnMouseDown(e); }
        protected override void OnMouseUp(MouseEventArgs e) { down = false; Invalidate(); base.OnMouseUp(e); }

        protected override void OnPaint(PaintEventArgs e)
        {
            Color c = !Enabled ? Color.FromArgb(60, 64, 70) : (down ? DownColor : (hot ? HotColor : BaseColor));
            using (SolidBrush b = new SolidBrush(c)) e.Graphics.FillRectangle(b, ClientRectangle);
            TextRenderer.DrawText(e.Graphics, Text, Font, ClientRectangle,
                Enabled ? TextColor : C.Muted,
                TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.EndEllipsis);
        }
    }

    // ---------- прогресс-бар ----------
    class Bar : Control
    {
        double v = 0;
        public double Value
        {
            get { return v; }
            set { v = value < 0 ? 0 : (value > 1 ? 1 : value); Invalidate(); }
        }

        public Bar()
        {
            SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer
                     | ControlStyles.UserPaint | ControlStyles.ResizeRedraw, true);
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            e.Graphics.Clear(Color.FromArgb(38, 40, 45));
            int w = (int)Math.Round(Width * v);
            if (w > 0)
                using (SolidBrush b = new SolidBrush(C.Green)) e.Graphics.FillRectangle(b, 0, 0, w, Height);
            using (Pen p = new Pen(C.Line)) e.Graphics.DrawRectangle(p, 0, 0, Width - 1, Height - 1);
        }
    }

    // ---------- пути ----------
    static class Where
    {
        public static string DefaultDir()
        {
            string apps = @"C:\Apps";
            if (Directory.Exists(apps)) return Path.Combine(apps, P.Name);
            return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                                "Programs", P.Name);
        }
    }

    // ---------- сама установка ----------
    static class Installer
    {
        public static void KillApp()
        {
            try
            {
                foreach (Process p in Process.GetProcessesByName(P.Name))
                {
                    try { p.Kill(); p.WaitForExit(4000); }
                    catch { }
                }
            }
            catch { }
        }

        public static long DirSize(string dir)
        {
            long sum = 0;
            try
            {
                foreach (string f in Directory.GetFiles(dir, "*", SearchOption.AllDirectories))
                {
                    try { sum += new FileInfo(f).Length; }
                    catch { }
                }
            }
            catch { }
            return sum;
        }

        static void Extract(string dir, Action<double> progress, Action<string> status)
        {
            Stream s = Assembly.GetExecutingAssembly().GetManifestResourceStream(P.Payload);
            if (s == null) throw new Exception(Lang.T("errPayload"));

            using (s)
            using (ZipArchive zip = new ZipArchive(s, ZipArchiveMode.Read))
            {
                int total = zip.Entries.Count;
                int i = 0;
                foreach (ZipArchiveEntry e in zip.Entries)
                {
                    i++;
                    string rel = e.FullName.Replace('/', Path.DirectorySeparatorChar);
                    if (rel.EndsWith("\\")) continue;
                    string dest = Path.Combine(dir, rel);
                    string d = Path.GetDirectoryName(dest);
                    if (!string.IsNullOrEmpty(d) && !Directory.Exists(d)) Directory.CreateDirectory(d);
                    // старые файлы jpackage могут быть ReadOnly — снимаем атрибут перед перезаписью
                    if (File.Exists(dest))
                    {
                        try
                        {
                            FileAttributes a = File.GetAttributes(dest);
                            if ((a & FileAttributes.ReadOnly) != 0) File.SetAttributes(dest, a & ~FileAttributes.ReadOnly);
                        }
                        catch { }
                    }
                    try { e.ExtractToFile(dest, true); }
                    catch (Exception ex) { throw new Exception(Lang.F("errWrite", dest, ex.Message)); }

                    if (progress != null && (i % 3 == 0 || i == total))
                        progress(0.03 + 0.72 * i / total);
                    if (status != null && (i % 40 == 0 || i == total))
                        status(Lang.F("extracting", i, total));
                }
            }
        }

        static void MakeShortcut(string lnk, string target, string work, string icon)
        {
            try
            {
                Type t = Type.GetTypeFromProgID("WScript.Shell");
                if (t == null) return;
                object shell = Activator.CreateInstance(t);
                object sc = t.InvokeMember("CreateShortcut", BindingFlags.InvokeMethod, null, shell, new object[] { lnk });
                Type st = sc.GetType();
                st.InvokeMember("TargetPath", BindingFlags.SetProperty, null, sc, new object[] { target });
                st.InvokeMember("WorkingDirectory", BindingFlags.SetProperty, null, sc, new object[] { work });
                st.InvokeMember("IconLocation", BindingFlags.SetProperty, null, sc, new object[] { icon });
                st.InvokeMember("Description", BindingFlags.SetProperty, null, sc, new object[] { Lang.T("shortcutDesc") });
                st.InvokeMember("Save", BindingFlags.InvokeMethod, null, sc, null);
            }
            catch { }
        }

        public static void WriteAutostart(string dir, bool on)
        {
            try
            {
                using (RegistryKey k = Registry.CurrentUser.CreateSubKey(
                           "Software\\Microsoft\\Windows\\CurrentVersion\\Run"))
                {
                    if (on)
                        k.SetValue(P.RunName, "\"" + Path.Combine(dir, P.Name + ".exe") + "\" --startup",
                                   RegistryValueKind.String);
                    else
                    {
                        try { k.DeleteValue(P.RunName, false); }
                        catch { }
                    }
                }
            }
            catch { }
        }

        static void WriteUninstall(string dir, long size)
        {
            using (RegistryKey k = Registry.CurrentUser.CreateSubKey(
                       "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\" + P.Name))
            {
                k.SetValue("DisplayName", P.Name + " " + P.Version, RegistryValueKind.String);
                k.SetValue("DisplayVersion", P.Version, RegistryValueKind.String);
                k.SetValue("Publisher", "ZimSoft / " + P.Author, RegistryValueKind.String);
                k.SetValue("DisplayIcon", Path.Combine(dir, P.Name + ".exe") + ",0", RegistryValueKind.String);
                k.SetValue("InstallLocation", dir, RegistryValueKind.String);
                k.SetValue("UninstallString", "\"" + Path.Combine(dir, P.Name + "Uninstall.exe") + "\"",
                           RegistryValueKind.String);
                k.SetValue("NoModify", 1, RegistryValueKind.DWord);
                k.SetValue("NoRepair", 1, RegistryValueKind.DWord);
                k.SetValue("EstimatedSize", (int)Math.Max(1, size / 1024), RegistryValueKind.DWord);
            }
        }

        public static string Run(string dir, bool desktop, bool startMenu, bool autostart,
                                 Action<double> progress, Action<string> status)
        {
            dir = Path.GetFullPath(dir);
            if (progress != null) progress(0.01);
            if (status != null) status(Lang.T("preparing"));

            KillApp();
            if (!Directory.Exists(dir)) Directory.CreateDirectory(dir);

            Extract(dir, progress, status);

            if (progress != null) progress(0.80);
            if (status != null) status(Lang.T("filesOk"));

            if (progress != null) progress(0.90);
            if (status != null) status(Lang.T("shortcuts"));

            string exe = Path.Combine(dir, P.Name + ".exe");
            if (desktop)
                MakeShortcut(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory),
                           P.Name + ".lnk"), exe, dir, exe);
            if (startMenu)
            {
                string menu = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), P.Name);
                Directory.CreateDirectory(menu);
                MakeShortcut(Path.Combine(menu, P.Name + ".lnk"), exe, dir, exe);
            }
            WriteAutostart(dir, autostart);

            if (status != null) status(Lang.T("uninstKey"));
            WriteUninstall(dir, (long)(DirSize(dir) * 1.08));
            if (progress != null) progress(1.0);
            if (status != null) status(Lang.T("statusDone"));
            return null;
        }
    }

    // ---------- главная форма ----------
    class SetupForm : Form
    {
        TextBox dirBox;
        CheckBox cbDesktop, cbStart, cbAuto, cbLaunch;
        FlatBtn btnInstall, btnBrowse, btnCancel;
        Label lSub, lWhere, lHint, lOpts, lStatus, lRu, lEn, lPlate;
        Bar bar;
        bool finished, busy;
        const int WM_NCLBUTTONDOWN = 0xA1, HTCAPTION = 0x2;

        [DllImport("user32.dll")] static extern bool ReleaseCapture();
        [DllImport("user32.dll")] static extern IntPtr SendMessage(IntPtr hWnd, int msg, int wParam, int lParam);

        public SetupForm()
        {
            Text = Lang.T("window");
            FormBorderStyle = FormBorderStyle.None;
            StartPosition = FormStartPosition.CenterScreen;
            ClientSize = new Size(800, 516);
            BackColor = C.Bg;
            Font = new Font("Segoe UI", 9.5f);
            DoubleBuffered = true;
            try { Icon = new Icon(Assembly.GetExecutingAssembly()
                    .GetManifestResourceStream("appicon.ico"), 32, 32); }
            catch { try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { } }

            BuildHeader();
            BuildBody();
            BuildFooter();
            ApplyLang();
        }

        // --- шапка ---
        Panel header;
        void BuildHeader()
        {
            header = new Panel();
            header.SetBounds(0, 0, ClientSize.Width, 92);
            header.BackColor = C.Head;
            Controls.Add(header);

            header.MouseDown += Drag;

            PictureBox pic = new PictureBox();
            pic.SetBounds(30, 18, 56, 56);
            pic.SizeMode = PictureBoxSizeMode.Zoom;
            try { pic.Image = new Icon(Assembly.GetExecutingAssembly()
                    .GetManifestResourceStream("appicon.ico"), 64, 64).ToBitmap(); }
            catch { }
            pic.MouseDown += Drag;
            header.Controls.Add(pic);

            Label t = new Label();
            t.Text = P.Name;
            t.Font = new Font("Segoe UI", 26f, FontStyle.Bold);
            t.ForeColor = C.Text;
            t.SetBounds(100, 14, 420, 46);
            t.MouseDown += Drag;
            header.Controls.Add(t);

            lSub = new Label();
            lSub.ForeColor = C.Muted;
            lSub.SetBounds(103, 58, 420, 22);
            lSub.MouseDown += Drag;
            header.Controls.Add(lSub);

            lRu = LangLabel("RU", 674);
            lEn = LangLabel("EN", 714);
            lRu.Click += delegate { SetLang(false); };
            lEn.Click += delegate { SetLang(true); };
            header.Controls.Add(lRu);
            header.Controls.Add(lEn);

            Label x = new Label();
            x.Text = "X";
            x.Font = new Font("Segoe UI", 10.5f, FontStyle.Bold);
            x.ForeColor = C.Muted;
            x.TextAlign = ContentAlignment.MiddleCenter;
            x.SetBounds(ClientSize.Width - 46, 10, 36, 30);
            x.Cursor = Cursors.Hand;
            x.Click += delegate { Close(); };
            x.MouseEnter += delegate { x.ForeColor = C.Text; x.BackColor = C.Red; };
            x.MouseLeave += delegate { x.ForeColor = C.Muted; x.BackColor = C.Head; };
            header.Controls.Add(x);
        }

        Label LangLabel(string text, int x)
        {
            Label l = new Label();
            l.Text = text;
            l.Font = new Font("Segoe UI", 9f, FontStyle.Bold);
            l.TextAlign = ContentAlignment.MiddleCenter;
            l.SetBounds(x, 12, 36, 26);
            l.Cursor = Cursors.Hand;
            return l;
        }

        void SetLang(bool en)
        {
            if (busy || finished || Lang.En == en) return;
            Lang.En = en;
            Lang.Save();
            ApplyLang();
        }

        void ApplyLang()
        {
            Text = Lang.T("window");
            lSub.Text = Lang.T("subtitle");
            lWhere.Text = Lang.T("where");
            lHint.Text = Lang.T("hint");
            lOpts.Text = Lang.T("options");
            cbDesktop.Text = Lang.T("cbDesktop");
            cbStart.Text = Lang.T("cbStart");
            cbAuto.Text = Lang.T("cbAuto");
            cbLaunch.Text = Lang.T("cbLaunch");
            btnBrowse.Text = Lang.T("browse");
            btnInstall.Text = finished ? Lang.T("done") : Lang.T("install");
            btnCancel.Text = Lang.T("cancel");
            lPlate.Text = Lang.T("footer");

            if (!busy && !finished)
            {
                lStatus.ForeColor = C.Muted;
                lStatus.Text = Lang.T("ready");
            }

            lRu.ForeColor = Lang.En ? C.Muted : C.Green;
            lEn.ForeColor = Lang.En ? C.Green : C.Muted;
        }

        void Drag(object s, MouseEventArgs e)
        {
            if (e.Button != MouseButtons.Left) return;
            ReleaseCapture();
            SendMessage(Handle, WM_NCLBUTTONDOWN, HTCAPTION, 0);
        }

        // --- тело ---
        void BuildBody()
        {
            int L = 36;

            lWhere = AddLabel("", L, 116, 10.5f, FontStyle.Bold, C.Text);

            dirBox = new TextBox();
            dirBox.SetBounds(L, 146, 590, 32);
            dirBox.BorderStyle = BorderStyle.FixedSingle;
            dirBox.BackColor = C.Field;
            dirBox.ForeColor = C.Text;
            dirBox.Font = new Font("Segoe UI", 10f);
            dirBox.Text = Where.DefaultDir();
            Controls.Add(dirBox);

            btnBrowse = new FlatBtn();
            btnBrowse.SetBounds(L + 600, 144, 128, 34);
            btnBrowse.Font = new Font("Segoe UI", 9.5f);
            btnBrowse.Click += delegate
            {
                using (FolderBrowserDialog d = new FolderBrowserDialog())
                {
                    d.Description = Lang.T("folderDlg");
                    d.SelectedPath = SafeDir();
                    if (d.ShowDialog(this) == DialogResult.OK) dirBox.Text = Path.Combine(d.SelectedPath, P.Name);
                }
            };
            Controls.Add(btnBrowse);

            lHint = AddLabel("", L, 184, 8.7f, FontStyle.Regular, C.Muted);

            Separator(L, 214);

            lOpts = AddLabel("", L, 226, 10.5f, FontStyle.Bold, C.Text);

            cbDesktop = AddCheck("", L, 256, true);
            cbStart = AddCheck("", L, 284, true);
            cbAuto = AddCheck("", L, 312, true);
            cbLaunch = AddCheck("", L, 340, true);

            bar = new Bar();
            bar.SetBounds(L, 380, 728, 8);
            Controls.Add(bar);

            lStatus = AddLabel("", L, 396, 9f, FontStyle.Regular, C.Muted);
            lStatus.AutoEllipsis = true;
            lStatus.SetBounds(L, 396, 728, 22);

            btnInstall = new FlatBtn();
            btnInstall.Font = new Font("Segoe UI", 11f, FontStyle.Bold);
            btnInstall.BaseColor = C.Green;
            btnInstall.HotColor = C.GreenHot;
            btnInstall.DownColor = C.GreenDown;
            btnInstall.TextColor = C.Dark;
            btnInstall.SetBounds(L, 430, 260, 46);
            btnInstall.Click += delegate { OnInstall(); };
            Controls.Add(btnInstall);

            btnCancel = new FlatBtn();
            btnCancel.SetBounds(L + 588, 430, 140, 46);
            btnCancel.Click += delegate { if (!busy) Close(); };
            Controls.Add(btnCancel);

            dirBox.Select(0, 0);
            ActiveControl = null;
        }

        void BuildFooter()
        {
            lPlate = new Label();
            lPlate.ForeColor = Color.FromArgb(139, 145, 155);
            lPlate.Font = new Font("Segoe UI", 8.3f);
            lPlate.SetBounds(36, ClientSize.Height - 22, 400, 20);
            Controls.Add(lPlate);

            Label made = new Label();
            made.Text = "© 2026 ZimSoft";
            made.ForeColor = Color.FromArgb(139, 145, 155);
            made.Font = new Font("Segoe UI", 8.3f);
            made.TextAlign = ContentAlignment.MiddleRight;
            made.SetBounds(ClientSize.Width - 220, ClientSize.Height - 22, 184, 20);
            Controls.Add(made);
        }

        Label AddLabel(string text, int x, int y, float size, FontStyle style, Color color)
        {
            Label l = new Label();
            l.Text = text;
            l.ForeColor = color;
            l.Font = new Font("Segoe UI", size, style);
            l.AutoSize = false;
            l.SetBounds(x, y, 728, 24);
            Controls.Add(l);
            return l;
        }

        void Separator(int x, int y)
        {
            Panel p = new Panel();
            p.SetBounds(x, y, 728, 1);
            p.BackColor = C.Line;
            Controls.Add(p);
        }

        CheckBox AddCheck(string text, int x, int y, bool on)
        {
            CheckBox c = new CheckBox();
            c.Text = text;
            c.ForeColor = C.Text;
            c.Font = new Font("Segoe UI", 9.5f);
            c.SetBounds(x, y, 500, 24);
            c.Checked = on;
            Controls.Add(c);
            return c;
        }

        string SafeDir()
        {
            try { return dirBox.Text.Trim(); }
            catch { return Where.DefaultDir(); }
        }

        // --- установка ---
        void OnInstall()
        {
            if (busy) return;
            if (finished)
            {
                Close();
                return;
            }

            string dir = dirBox.Text.Trim();
            string err;
            if (!ValidateDir(dir, out err))
            {
                MessageBox.Show(this, err, Lang.T("errTitle"), MessageBoxButtons.OK, MessageBoxIcon.Warning);
                return;
            }

            SetBusy(true);
            bar.Value = 0;
            lStatus.Text = Lang.T("copying");

            Thread th = new Thread(delegate()
            {
                try
                {
                    Installer.Run(dir, cbDesktop.Checked, cbStart.Checked, cbAuto.Checked,
                        delegate(double v) { Ui(delegate { bar.Value = v; }); },
                        delegate(string s) { Ui(delegate { lStatus.Text = s; }); });

                    Ui(delegate
                    {
                        finished = true;
                        busy = false;
                        btnInstall.Text = Lang.T("done");
                        btnCancel.Visible = false;
                        bar.Value = 1;
                        dirBox.Enabled = false;
                        btnBrowse.Enabled = false;
                        cbDesktop.Enabled = cbStart.Enabled = cbAuto.Enabled = cbLaunch.Enabled = false;
                        lRu.ForeColor = lEn.ForeColor = C.Muted;
                        lRu.Cursor = lEn.Cursor = Cursors.Default;
                        lStatus.ForeColor = C.Muted;
                        lStatus.Text = Lang.F("installed", dir);
                        if (cbLaunch.Checked)
                        {
                            Launch(Path.Combine(dir, P.Name + ".exe"));
                            Close();
                        }
                    });
                }
                catch (Exception ex)
                {
                    Ui(delegate
                    {
                        busy = false;
                        btnInstall.Enabled = true;
                        lStatus.ForeColor = C.Red;
                        lStatus.Text = Lang.F("errFail", ex.Message).Replace("\n\n", " ");
                        MessageBox.Show(this, Lang.F("errFail", ex.Message), Lang.T("errTitle"),
                            MessageBoxButtons.OK, MessageBoxIcon.Error);
                    });
                }
            });
            th.IsBackground = true;
            th.Start();
        }

        void SetBusy(bool b)
        {
            busy = b;
            btnInstall.Enabled = !b;
            btnBrowse.Enabled = !b;
            dirBox.Enabled = !b;
            cbDesktop.Enabled = cbStart.Enabled = cbAuto.Enabled = cbLaunch.Enabled = !b;
            lStatus.ForeColor = C.Muted;
        }

        static bool ValidateDir(string dir, out string err)
        {
            err = null;
            if (dir.Length < 3 || dir.IndexOfAny(Path.GetInvalidPathChars()) >= 0)
            {
                err = Lang.T("errDirBad");
                return false;
            }
            string full;
            try { full = Path.GetFullPath(dir); }
            catch { err = Lang.T("errDirPath"); return false; }

            string root = Path.GetPathRoot(full);
            if (full.TrimEnd('\\').Length <= root.TrimEnd('\\').Length)
            {
                err = Lang.T("errDirRoot");
                return false;
            }
            string win = Environment.GetFolderPath(Environment.SpecialFolder.Windows);
            if (full.StartsWith(win, StringComparison.OrdinalIgnoreCase))
            {
                err = Lang.T("errDirWin");
                return false;
            }
            return true;
        }

        static void Launch(string exe)
        {
            try
            {
                if (!File.Exists(exe)) return;
                Process.Start(new ProcessStartInfo(exe) { WorkingDirectory = Path.GetDirectoryName(exe) });
            }
            catch { }
        }

        void Ui(Action a)
        {
            if (IsDisposed) return;
            try { BeginInvoke(a); }
            catch { }
        }

        protected override bool ProcessCmdKey(ref Message msg, Keys keyData)
        {
            if (keyData == Keys.Escape && !busy) { Close(); return true; }
            return base.ProcessCmdKey(ref msg, keyData);
        }
    }

    static class Program
    {
        [STAThread]
        static int Main(string[] args)
        {
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);

            Lang.Load();

            if (args.Length >= 1 && args[0] == "/silent")
            {
                string dir = args.Length >= 2 ? args[1] : Where.DefaultDir();
                bool auto = false, desk = false, start = false;
                for (int i = 2; i < args.Length; i++)
                {
                    string a = args[i].ToLowerInvariant();
                    if (a == "auto") auto = true;
                    else if (a == "desk") desk = true;
                    else if (a == "start") start = true;
                }
                try
                {
                    Installer.Run(dir, desk, start, auto, null, null);
                    return 0;
                }
                catch (Exception ex)
                {
                    try
                    {
                        File.WriteAllText(Path.Combine(Path.GetTempPath(), "clockoverlay-setup.log"),
                            DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss") + "  " + dir + "\r\n" + ex.ToString(),
                            new UTF8Encoding(false));
                    }
                    catch { }
                    return 1;
                }
            }

            Application.Run(new SetupForm());
            return 0;
        }
    }
}
