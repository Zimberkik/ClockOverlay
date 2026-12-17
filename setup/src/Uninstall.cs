using System;
using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Threading;
using System.Windows.Forms;
using Microsoft.Win32;

namespace ClockOverlaySetup
{
    static class ULang
    {
        public static bool En;

        public static void Load()
        {
            string v = null;
            try
            {
                using (RegistryKey k = Registry.CurrentUser.OpenSubKey("Software\\ZimSoft\\ClockOverlay"))
                    if (k != null) v = k.GetValue("Lang") as string;
            }
            catch { }

            if (v == "en") En = true;
            else if (v == "ru") En = false;
            else En = CultureInfo.CurrentUICulture.TwoLetterISOLanguageName != "ru";
        }

        public static string T(string ru, string en)
        {
            return En ? en : ru;
        }
    }

    static class Program
    {
        const string Name = "ClockOverlay";

        [STAThread]
        static int Main(string[] args)
        {
            // фоновая очистка папки после выхода (запускается копией из %TEMP%)
            if (args.Length >= 2 && args[0] == "/cleanup")
            {
                Cleanup(args[1]);
                return 0;
            }

            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);

            ULang.Load();

            string dir = FindInstallDir();
            if (dir == null || !Directory.Exists(dir))
            {
                MessageBox.Show(
                    ULang.T("Не нашёл папку установки ClockOverlay.\nУдалить можно вручную — просто сотри папку.",
                            "Couldn't find the ClockOverlay install folder.\nYou can remove it manually — just delete the folder."),
                    Name, MessageBoxButtons.OK, MessageBoxIcon.Information);
                return 1;
            }

            DialogResult r = MessageBox.Show(
                ULang.T(
                    "Удалить ClockOverlay?\n\n" + dir + "\n\nНастройки в %APPDATA%\\ClockOverlay останутся на месте.",
                    "Uninstall ClockOverlay?\n\n" + dir + "\n\nSettings in %APPDATA%\\ClockOverlay will be kept."),
                ULang.T("Удаление ClockOverlay", "Uninstall ClockOverlay"),
                MessageBoxButtons.YesNo, MessageBoxIcon.Question);
            if (r != DialogResult.Yes) return 0;

            try { KillApp(); } catch { }
            try { RemoveAutostart(); } catch { }
            try { RemoveShortcuts(); } catch { }
            try { RemoveUninstallKey(); } catch { }

            // себя удалить нельзя — копируемся в temp и дочищаем оттуда
            string tmp = Path.Combine(Path.GetTempPath(), Name + "Uninst_" + Environment.TickCount + ".exe");
            try
            {
                File.Copy(Application.ExecutablePath, tmp, true);
                Process.Start(new ProcessStartInfo(tmp, "/cleanup \"" + dir + "\"")
                {
                    UseShellExecute = true,
                    WindowStyle = ProcessWindowStyle.Hidden
                });
            }
            catch { }

            return 0;
        }

        static string FindInstallDir()
        {
            try
            {
                using (RegistryKey k = Registry.CurrentUser.OpenSubKey(
                           "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\" + Name))
                {
                    if (k != null)
                    {
                        string loc = k.GetValue("InstallLocation") as string;
                        if (!string.IsNullOrEmpty(loc)) return loc;
                    }
                }
            }
            catch { }
            try { return Path.GetDirectoryName(Application.ExecutablePath); }
            catch { return null; }
        }

        static void Cleanup(string dir)
        {
            Thread.Sleep(700);
            try { KillApp(); } catch { }
            try
            {
                if (Directory.Exists(dir)) Directory.Delete(dir, true);
            }
            catch { }
            try
            {
                // папка ярлыка в меню Пуск, если осталась пустой
                string menu = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), Name);
                if (Directory.Exists(menu)) Directory.Delete(menu, true);
            }
            catch { }
        }

        static void KillApp()
        {
            foreach (Process p in Process.GetProcessesByName(Name))
            {
                try { p.Kill(); p.WaitForExit(3000); }
                catch { }
            }
        }

        static void RemoveAutostart()
        {
            try
            {
                using (RegistryKey k = Registry.CurrentUser.OpenSubKey(
                           "Software\\Microsoft\\Windows\\CurrentVersion\\Run", true))
                {
                    if (k != null) k.DeleteValue(Name, false);
                }
            }
            catch { }
        }

        static void RemoveShortcuts()
        {
            try
            {
                string desk = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory),
                                           Name + ".lnk");
                if (File.Exists(desk)) File.Delete(desk);
            }
            catch { }
            try
            {
                string menu = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs),
                                           Name, Name + ".lnk");
                if (File.Exists(menu)) File.Delete(menu);
            }
            catch { }
        }

        static void RemoveUninstallKey()
        {
            try
            {
                Registry.CurrentUser.DeleteSubKeyTree(
                    "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\" + Name, false);
            }
            catch { }
        }
    }
}
