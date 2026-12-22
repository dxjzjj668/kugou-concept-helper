param(
    [Parameter(Mandatory = $true)]
    [string]$Token,

    [string]$Owner = 'dxjzjj668',
    [string]$RepoName = 'kugou-concept-helper',
    [string]$Description = 'Kugou Concept Music Helper - LSPosed module: auto sign-in, quality lock, local audio decryption',
    [string]$Tag = '',
    [switch]$Private
)

# Publishes this repository to GitHub.
#
# Requirements for the token:
#   classic PAT   -> "repo" scope
#   fine-grained  -> Administration: Read and write, Contents: Read and write
#
# The token is used inline for the push URL and never written to git config.
# All console output is ASCII so the script runs correctly regardless of the
# system code page.

$ErrorActionPreference = 'Stop'
$RepoRoot = Split-Path -Parent $PSScriptRoot

$headers = @{
    'Authorization'        = "token $Token"
    'Accept'               = 'application/vnd.github+json'
    'User-Agent'           = 'kugou-concept-helper-publisher'
    'X-GitHub-Api-Version' = '2022-11-28'
}

function Invoke-GitHubApi {
    param(
        [Parameter(Mandatory = $true)][string]$Uri,
        [string]$Method = 'Get',
        $Body
    )
    $args = @{ Uri = $Uri; Headers = $headers; Method = $Method; TimeoutSec = 60 }
    if ($Body) {
        $args.Body = ($Body | ConvertTo-Json -Compress)
        $args.ContentType = 'application/json'
    }
    Invoke-RestMethod @args
}

Write-Output '[1/5] Verifying token'
try {
    $me = Invoke-GitHubApi -Uri 'https://api.github.com/user'
} catch {
    $msg = $_.Exception.Message
    if ($_.ErrorDetails.Message) { $msg = $_.ErrorDetails.Message }
    throw "Token rejected or network unreachable: $msg"
}
Write-Output "      signed in as $($me.login)"
if ($Owner -ne $me.login) {
    Write-Output "      note: token belongs to $($me.login), using that account"
    $Owner = $me.login
}

Write-Output '[2/5] Checking repository'
$exists = $true
try {
    Invoke-GitHubApi -Uri "https://api.github.com/repos/$Owner/$RepoName" | Out-Null
    Write-Output '      repository already exists'
} catch {
    $code = $_.Exception.Response.StatusCode.value__
    if ($code -eq 404) {
        $exists = $false
        Write-Output '      repository missing, will create'
    } else {
        throw "Cannot inspect repository (HTTP $code): $($_.Exception.Message)"
    }
}

Write-Output '[3/5] Creating repository'
if (-not $exists) {
    $body = @{
        name        = $RepoName
        description = $Description
        private     = [bool]$Private
        has_issues  = $true
        has_wiki    = $false
        auto_init   = $false
    }
    try {
        $repo = Invoke-GitHubApi -Uri 'https://api.github.com/user/repos' -Method Post -Body $body
        Write-Output "      created $($repo.html_url)"
    } catch {
        $msg = $_.Exception.Message
        if ($_.ErrorDetails.Message) { $msg = $_.ErrorDetails.Message }
        throw "Create failed: $msg"
    }
}

Push-Location $RepoRoot
try {
    Write-Output '[4/5] Pushing branch'
    $remoteUrl = "https://github.com/$Owner/$RepoName.git"
    $existing = git remote 2>$null
    if ($existing -contains 'origin') {
        git remote set-url origin $remoteUrl 2>&1 | Out-Null
    } else {
        git remote add origin $remoteUrl 2>&1 | Out-Null
    }
    Write-Output "      origin -> $remoteUrl"

    $branch = (git rev-parse --abbrev-ref HEAD).Trim()
    $pushUrl = "https://x-access-token:$Token@github.com/$Owner/$RepoName.git"

    # git writes progress to stderr, which Windows PowerShell treats as a
    # terminating error under $ErrorActionPreference = 'Stop'. Redirect it
    # through cmd so only the real exit code decides success.
    $pushOutput = cmd /c "git push `"$pushUrl`" $branch 2>&1"
    $pushCode = $LASTEXITCODE
    $pushOutput | ForEach-Object { Write-Output "      $_" }
    if ($pushCode -ne 0) {
        throw "Push of branch '$branch' failed with exit code $pushCode"
    }
    Write-Output "      pushed $branch"

    Write-Output '[5/5] Pushing tag'
    if (-not $Tag) {
        $gradleFile = Join-Path $PSScriptRoot 'app\build.gradle.kts'
        if (Test-Path $gradleFile) {
            $text = Get-Content $gradleFile -Raw -Encoding UTF8
            if ($text -match 'versionName\s*=\s*"([0-9]+\.[0-9]+\.[0-9]+)"') {
                $Tag = "v$($Matches[1])"
            }
        }
    }
    if (-not $Tag) {
        Write-Output '      no tag requested, skipping'
    } else {
        $hasTag = (git tag -l $Tag) -eq $Tag
        if (-not $hasTag) {
            git tag -a $Tag -m "Release $Tag" 2>&1 | Out-Null
        }
        $tagOutput = cmd /c "git push `"$pushUrl`" $Tag 2>&1"
        $tagCode = $LASTEXITCODE
        $tagOutput | ForEach-Object { Write-Output "      $_" }
        if ($tagCode -eq 0) {
            Write-Output "      pushed tag $Tag"
        } else {
            Write-Warning "Tag push failed; run 'git push origin $Tag' manually"
        }
    }
} finally {
    Pop-Location
}

Write-Output ''
Write-Output "Done: https://github.com/$Owner/$RepoName"
Write-Output 'Remember to revoke the token afterwards: https://github.com/settings/tokens'
