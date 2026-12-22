param(
    [Parameter(Mandatory = $true)][string]$Token,
    [string]$Owner = 'dxjzjj668',
    [string]$RepoName = 'kugou-concept-helper',
    # Default resolved at runtime so this file stays pure ASCII and cannot be
    # mangled by the console code page.
    [string]$ApkDir = '',
    [switch]$SkipExisting
)

# Creates one GitHub Release per version, uploading that version's APK and
# writing the changelog for that version into the release body.
#
# ASCII-only output so it runs under any console code page.

$ErrorActionPreference = 'Stop'

if (-not $ApkDir) {
    $ApkDir = Join-Path $env:USERPROFILE 'Downloads\KGConceptAutoSign'
}

$headers = @{
    'Authorization'        = "token $Token"
    'Accept'               = 'application/vnd.github+json'
    'User-Agent'           = 'kgcp-releaser'
    'X-GitHub-Api-Version' = '2022-11-28'
}

$releases = @(
    @{
        Tag   = 'v1.0.0'
        Name  = 'v1.0.0 - first release'
        Code  = 1
        Date  = '2026-12-20'
        File  = 'KGConceptAutoSign-1.0.0.apk'
        Notes = @'
Initial release of the LSPosed module.

- Claims the daily concept VIP automatically when Kugou Concept opens
- Calls the host's own native reward endpoint
- Deduplicates per account and per Beijing-time date
- Stores no account token and never touches server-side VIP data
- Supports only Kugou Concept 3.4.4 (10860)
'@
    },
    @{
        Tag   = 'v2.0.0'
        Name  = 'v2.0.0 - module plus standalone UI'
        Code  = 2
        Date  = '2026-12-22'
        File  = 'KGConceptAutoSign-2.0.0.apk'
        Notes = @'
One APK now ships both the Xposed module and its own interface.

- Standalone Compose UI sharing the same package and signature
- Toggle auto sign-in, queue one manual claim, view the last result
- Shows the detected host version
- Local audio scanning through the system file picker (no storage permission)
- Recognises common containers and repairs wrong extensions
'@
    },
    @{
        Tag   = 'v2.1.0'
        Name  = 'v2.1.0 - Hi-Res entry and FFmpeg transcoding'
        Code  = 3
        Date  = '2026-12-22'
        File  = 'KGConceptAutoSign-2.1.0.apk'
        Notes = @'
- Hi-Res quality entry: opens the grey-release gate for the tier Kugou 3.4.4
  already ships. Whether Hi-Res actually plays is still decided by the server
  against your account entitlement.
- Real transcoding through FFmpeg: MP3 320 kbps / M4A 256 kbps / FLAC / WAV
- Tags preserved: title, artist, album, cover
- FFmpeg's own error line is shown on failure instead of a generic message

Encrypted containers (KGM / MGK / QMC) are detected and skipped in this version.
'@
    },
    @{
        Tag   = 'v2.2.0'
        Name  = 'v2.2.0 - local decryption core'
        Code  = 4
        Date  = '2026-12-22'
        File  = 'KGConceptAutoSign-2.2.0.apk'
        Notes = @'
Ports the music-decode decryption core into the module.

- NetEase Cloud `ncm`
- Kugou `kgm` `kgma` `vpr`
- QQ Music `qmc0` `qmc2` `qmc3` `qmcflac` `qmcogg`

Metadata and cover art are written back, files are named "title - artist".

Notes:
- `kgg` is not supported: it needs the Kugou client's local key store
- First `kgm`/`vpr` decode expands a 78 MB mask into app-private storage, reused afterwards

Known limitation already present: Kugou 3.4.4 downloads use an unpublished v3
container that this decoder cannot open. See the README.
'@
    },
    @{
        Tag   = 'v2.3.0'
        Name  = 'v2.3.0 - audio quality lock'
        Code  = 5
        Date  = '2026-12-22'
        File  = 'KGConceptAutoSign-2.3.0.apk'
        Notes = @'
Fixes quality silently dropping after it was set.

How the host decides, reverse-engineered from 3.4.4:

```
com.kugou.android.common.utils.e.c(Context)
  = min(user setting, EnvManager.getMaxListenQuality())
```

The ceiling lives in local key 10001 per account and the server rewrites it to a
lower value, so a chosen Hi-Res tier keeps falling back.

- Lock quality: pins the ceiling to your chosen tier
- Auto raise: raises a lower tier to the target before playback
- Tier picker: Standard / High / Lossless / Hi-Res
- Build-time contract check: the three hooked methods must exist in the host APK

Tier values: 0 fluent, 1 standard, 2 high, 3 lossless, 5 Hi-Res (4 is skipped).

This only changes local decisions. If the account lacks the entitlement the
server still refuses that bitrate and the host falls back on its own.
'@
    },
    @{
        Tag   = 'v2.3.1'
        Name  = 'v2.3.1 - fix container detection'
        Code  = 6
        Date  = '2026-12-22'
        File  = 'KGConceptAutoSign-2.3.1.apk'
        Notes = @'
Fixes real Kugou files being rejected before decryption was even attempted.

- A 3.4.4 download matches the classic KGM magic on the first 13 bytes only;
  bytes 14-16 differ. The old check compared all 16 and skipped the file.
  Now only the 13 stable bytes are compared.
- New post-decode check: if the payload is not a recognisable container the
  module reports "this Kugou format version is not supported" instead of
  writing an unplayable file.
- Three new unit tests cover the 13-byte match and the negative case.

Still unresolved: the KGM v3 cipher itself. See the README section on known issues.
'@
    }
)

function Invoke-Api {
    param([string]$Uri, [string]$Method = 'Get', $Body)
    $a = @{ Uri = $Uri; Headers = $headers; Method = $Method; TimeoutSec = 120 }
    if ($Body) {
        $a.Body = ($Body | ConvertTo-Json -Compress -Depth 10)
        $a.ContentType = 'application/json'
    }
    Invoke-RestMethod @a
}

Write-Output "Target repo: $Owner/$RepoName"

# Existing tags, so a rerun does not fail on duplicates.
$existingTags = @()
try {
    $all = Invoke-Api -Uri "https://api.github.com/repos/$Owner/$RepoName/releases?per_page=100"
    $existingTags = @($all | ForEach-Object { $_.tag_name })
} catch {
    Write-Output "Could not list releases: $($_.Exception.Message)"
}
Write-Output "Existing releases: $($existingTags.Count)"

foreach ($rel in $releases) {
    $tag = $rel.Tag
    Write-Output ''
    Write-Output "== $tag =="

    if ($existingTags -contains $tag) {
        if ($SkipExisting) {
            Write-Output '   already published, skipping'
            continue
        }
        Write-Output '   already published, updating notes'
    }

    $body = @{
        tag_name         = $tag
        name             = $rel.Name
        body             = $rel.Notes.Trim()
        draft            = $false
        prerelease       = $false
        generate_release_notes = $false
    }

    $release = $null
    try {
        $release = Invoke-Api -Uri "https://api.github.com/repos/$Owner/$RepoName/releases/tags/$tag"
    } catch {
        $release = $null
    }

    if ($release) {
        try {
            $release = Invoke-Api -Uri "https://api.github.com/repos/$Owner/$RepoName/releases/$($release.id)" `
                -Method Patch -Body $body
            Write-Output "   notes updated"
        } catch {
            Write-Output "   update failed: $($_.Exception.Message)"
            continue
        }
    } else {
        try {
            $release = Invoke-Api -Uri "https://api.github.com/repos/$Owner/$RepoName/releases" `
                -Method Post -Body $body
            Write-Output "   release created"
        } catch {
            $detail = ''
            if ($_.ErrorDetails.Message) { $detail = $_.ErrorDetails.Message }
            Write-Output "   create failed: $($_.Exception.Message) $detail"
            continue
        }
    }

    # Upload the APK for this version.
    $apkPath = Join-Path $ApkDir $rel.File
    if (-not (Test-Path -LiteralPath $apkPath)) {
        Write-Output "   APK missing: $apkPath"
        continue
    }

    $already = @()
    if ($release.assets) { $already = @($release.assets | ForEach-Object { $_.name }) }
    if ($already -contains $rel.File) {
        Write-Output "   asset already attached"
        continue
    }

    $size = [math]::Round((Get-Item -LiteralPath $apkPath).Length / 1MB, 2)
    Write-Output "   uploading $($rel.File) ($size MB)"
    $releaseId = $release.id
    $uploadUrl = "https://uploads.github.com/repos/$Owner/$RepoName/releases/$releaseId/assets?name=$($rel.File)"

    # Invoke-RestMethod -InFile fails against uploads.github.com on Windows
    # PowerShell 5.1 ("Invalid URI: The hostname could not be parsed"), so the
    # upload goes through curl.exe, which ships with Windows 10 and later.
    try {
        $raw = & curl.exe -s -X POST `
            -H "Authorization: token $Token" `
            -H 'Accept: application/vnd.github+json' `
            -H 'Content-Type: application/vnd.android.package-archive' `
            --data-binary "@$apkPath" $uploadUrl 2>&1
        $text = $raw -join ''
        if ($text -match '"state"\s*:\s*"uploaded"') {
            if ($text -match '"browser_download_url"\s*:\s*"([^"]+)"') {
                Write-Output "   uploaded: $($Matches[1])"
            } else {
                Write-Output '   uploaded'
            }
        } else {
            $short = $text
            if ($short.Length -gt 300) { $short = $short.Substring(0, 300) }
            Write-Output "   upload failed: $short"
        }
    } catch {
        Write-Output "   upload failed: $($_.Exception.Message)"
    }
}

Write-Output ''
Write-Output "Releases: https://github.com/$Owner/$RepoName/releases"
