param(
    [string]$Root = (Split-Path -Parent $PSScriptRoot)
)

# PowerShell's Set-Content -Encoding UTF8 writes a BOM on older versions, and
# javac rejects "\ufeff" before "package". This normalises every source file to
# UTF-8 without BOM so a scripted edit can never break the build.

$ErrorActionPreference = 'Stop'
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)

$targets = @(
    Get-ChildItem -Path $Root -Recurse -File -Include *.java, *.kt, *.kts, *.ps1, *.py, *.md -ErrorAction SilentlyContinue |
        Where-Object { $_.FullName -notmatch '\\build\\|\\.gradle\\|\\tools\\' }
)

$fixed = 0
foreach ($file in $targets) {
    $bytes = [System.IO.File]::ReadAllBytes($file.FullName)
    if ($bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF) {
        $text = [System.Text.Encoding]::UTF8.GetString($bytes, 3, $bytes.Length - 3)
        [System.IO.File]::WriteAllText($file.FullName, $text, $utf8NoBom)
        Write-Output "BOM removed: $($file.FullName.Substring($Root.Length).TrimStart('\'))"
        $fixed++
    }
}

# PowerShell 7 writes UTF-8 without BOM by default, but CRLF vs LF is irrelevant
# for javac/kotlinc, so only the BOM needs normalising.
Write-Output "checked $($targets.Count) files, fixed $fixed"
