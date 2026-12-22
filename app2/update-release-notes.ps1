param(
    [Parameter(Mandatory = $true)][string]$Token,
    [string]$Owner = 'dxjzjj668',
    [string]$RepoName = 'kugou-concept-helper'
)

# Rewrites every release body from release-notes.json.
#
# This file is pure ASCII on purpose: the Chinese text lives in the JSON, which
# PowerShell 7 reads as UTF-8 and ConvertTo-Json re-encodes as \uXXXX escapes,
# so neither the console code page nor the source encoding can corrupt it.

$ErrorActionPreference = 'Stop'

$headers = @{
    'Authorization'        = "token $Token"
    'Accept'               = 'application/vnd.github+json'
    'User-Agent'           = 'kgcp-releaser'
    'X-GitHub-Api-Version' = '2022-11-28'
}

function Invoke-GitHubRequest {
    param(
        [Parameter(Mandatory = $true)][string]$Uri,
        [string]$Method = 'Get',
        [object]$Payload = $null
    )
    $request = @{ Uri = $Uri; Headers = $headers; Method = $Method; TimeoutSec = 120 }
    if ($null -ne $Payload) {
        $request.Body = ($Payload | ConvertTo-Json -Compress -Depth 10)
        $request.ContentType = 'application/json; charset=utf-8'
    }
    Invoke-RestMethod @request
}

$notesFile = Join-Path $PSScriptRoot 'release-notes.json'
if (-not (Test-Path -LiteralPath $notesFile)) {
    throw "Missing $notesFile"
}
$notes = Get-Content -LiteralPath $notesFile -Raw -Encoding UTF8 | ConvertFrom-Json
Write-Output "Loaded $($notes.Count) release note entries"

foreach ($entry in $notes) {
    $tag = $entry.tag
    Write-Output "== $tag =="

    $release = $null
    try {
        $release = Invoke-GitHubRequest -Uri "https://api.github.com/repos/$Owner/$RepoName/releases/tags/$tag"
    }
    catch {
        Write-Output "   release not found, skipped"
        continue
    }

    $payload = @{ name = $entry.name; body = $entry.body }
    try {
        Invoke-GitHubRequest -Uri "https://api.github.com/repos/$Owner/$RepoName/releases/$($release.id)" `
            -Method Patch -Payload $payload | Out-Null
        Write-Output "   updated"
    }
    catch {
        $detail = ''
        if ($_.ErrorDetails.Message) { $detail = $_.ErrorDetails.Message }
        Write-Output "   failed: $($_.Exception.Message) $detail"
    }
}

Write-Output ''
Write-Output "https://github.com/$Owner/$RepoName/releases"
