$ErrorActionPreference = 'Stop'
Add-Type -TypeDefinition @"
using System;
using System.Runtime.InteropServices;
using System.Text;
public class ZCred2 {
  [StructLayout(LayoutKind.Sequential, CharSet=CharSet.Unicode)]
  public struct CREDENTIAL {
    public int Flags; public int Type; public string TargetName; public string Comment;
    public long LastWritten; public int CredentialBlobSize; public IntPtr CredentialBlob;
    public int Persist; public int AttributeCount; public IntPtr Attributes;
    public string TargetAlias; public string UserName;
  }
  [DllImport("advapi32.dll", SetLastError=true, CharSet=CharSet.Unicode)]
  public static extern bool CredRead(string target, int type, int reservedFlag, out IntPtr credentialPtr);
  [DllImport("advapi32.dll")]
  public static extern void CredFree(IntPtr cred);
  public static string Token(string target) {
    IntPtr cp;
    if (!CredRead(target, 1, 0, out cp)) return null;
    var c = (CREDENTIAL)Marshal.PtrToStructure(cp, typeof(CREDENTIAL));
    byte[] b = new byte[c.CredentialBlobSize];
    Marshal.Copy(c.CredentialBlob, b, 0, b.Length);
    CredFree(cp);
    return Encoding.Unicode.GetString(b).Trim();
  }
}
"@

$tok = [ZCred2]::Token('git:https://x-access-token@github.com')
if (-not $tok) { $tok = [ZCred2]::Token('git:https://github.com') }
if (-not $tok) { throw 'token not found' }
"token: $($tok.Substring(0,4))... ($($tok.Length) chars)"

$hdr = @{ Authorization = "token $tok"; 'User-Agent' = 'Chatbox'; Accept = 'application/vnd.github+json' }

# repo
$repo = $null
try { $repo = Invoke-RestMethod -Uri 'https://api.github.com/repos/Zimberkik/ClockOverlay' -Headers $hdr } catch { }
if (-not $repo) {
  $body = @{ name='ClockOverlay'; description='Мини-часы поверх всех окон — тёмная карточка, зелёный акцент, автозапуск'; private=$false } | ConvertTo-Json
  $repo = Invoke-RestMethod -Uri 'https://api.github.com/user/repos' -Method Post -Headers $hdr -Body $body -ContentType 'application/json'
}
"repo: $($repo.full_name)"

# push
cd 'C:\ERA 3.6\ClockOverlay'
$ErrorActionPreference = 'Continue'
git remote remove origin 2>&1 | Out-Null
$ErrorActionPreference = 'Stop'
git remote add origin "https://x-access-token:$tok@github.com/Zimberkik/ClockOverlay.git"
$env:GIT_TERMINAL_PROMPT = '0'
$ErrorActionPreference = 'Continue'
git -c credential.helper= push -u origin main 2>&1 | ForEach-Object { $_ -replace [regex]::Escape($tok), '***' }
"push exit: $LASTEXITCODE"
$ErrorActionPreference = 'Stop'

# release
$tag = 'v2.1.4'
$rel = $null
try { $rel = Invoke-RestMethod -Uri "https://api.github.com/repos/Zimberkik/ClockOverlay/releases/tags/$tag" -Headers $hdr } catch { }
if (-not $rel) {
  $body = @{
    tag_name = $tag
    target_commitish = 'main'
    name = 'ClockOverlay 2.1.4'
    body = "Тумблер «Обводка текста» убран — чёрная кайма вокруг цифр теперь всегда включена.`n`n- Кнопка «Сохранить» убрана — настройки применяются сразу при переключении.`n`n- Новая фиолетовая иконка (exe + трей).`n`n- Исправлены визуальные артефакты при смене режима (белая подложка и «призраки» старого размера) — окно пересоздаётся на том же месте.`n`n- мини-часы поверх всех окон`n- тонкий виджет: зелёная точка + время`n- режим «без подложки»: только белое время с чёрной обводкой`n- настройки: размер цифр (12/14/18), цвет, без подложки, хоткей, автозапуск`n- drag-and-drop, позиция запоминается, трей, глобальный хоткей`n`nРаспакуй и запусти ClockOverlay.exe (JRE внутри)."
    draft = $false
    prerelease = $false
  } | ConvertTo-Json
  $rel = Invoke-RestMethod -Uri 'https://api.github.com/repos/Zimberkik/ClockOverlay/releases' -Method Post -Headers $hdr -Body ([Text.Encoding]::UTF8.GetBytes($body)) -ContentType 'application/json; charset=utf-8'
  "release created: $($rel.tag_name)"
} else { "release exists: $($rel.tag_name)" }

$zip = 'C:\ERA 3.6\ClockOverlay\dist\ClockOverlay-2.1.4-win-x64.zip'
$name = [uri]::EscapeDataString('ClockOverlay-2.1.4-win-x64.zip')
$up = "https://uploads.github.com/repos/Zimberkik/ClockOverlay/releases/$($rel.id)/assets?name=$name"
$res = Invoke-RestMethod -Uri $up -Method Post -Headers $hdr -ContentType 'application/zip' -InFile $zip
"asset: $($res.name) $([math]::Round($res.size/1MB,1)) MB"
"done: $($rel.html_url)"
