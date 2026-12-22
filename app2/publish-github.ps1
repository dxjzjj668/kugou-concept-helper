param(
    [Parameter(Mandatory = $true)]
    [string]$Token,
    [string]$RepoName = 'kugou-concept-helper',
    [string]$Description = '酷狗概念版助手 - LSPosed 模块：自动签到、音质锁定、本地音频解密与格式转换',
    [string]$Owner = 'dxjzjj668',
    [switch]$Private
)

# Publishes this repository to GitHub.
#
# A fine-grained PAT needs, for the target account:
#   Administration: Read and write   (to create the repository)
#   Contents:       Read and write   (to push)
# A classic PAT needs the "repo" scope.
#
# The token is used only for this run and is never written to disk.

$ErrorActionPreference = 'Stop'
$RepoRoot = Split-Path -Parent $PSScriptRoot

$headers = @{
    'Authorization'        = "token $Token"
    'Accept'               = 'application/vnd.github+json'
    'User-Agent'           = 'kugou-concept-helper-publisher'
    'X-GitHub-Api-Version' = '2022-11-28'
}

Write-Output "== 1/5 校验令牌 =="
try {
    $me = Invoke-RestMethod -Uri 'https://api.github.com/user' -Headers $headers -TimeoutSec 30
} catch {
    throw "令牌无效或网络不可达: $($_.Exception.Message)"
}
Write-Output "   登录身份: $($me.login)"
if ($me.login -ne $Owner) {
    Write-Warning "令牌属于 $($me.login)，但目标 Owner 是 $Owner；将按 Owner 继续。"
    $Owner = $me.login
}

Write-Output "== 2/5 检查仓库是否已存在 =="
$exists = $false
try {
    $null = Invoke-RestMethod -Uri "https://api.github.com/repos/$Owner/$RepoName" -Headers $headers -TimeoutSec 30
    $exists = $true
    Write-Output "   仓库已存在，直接推送"
} catch {
    $code = $_.Exception.Response.StatusCode.value__
    if ($code -eq 404) {
        Write-Output "   仓库不存在，准备创建"
    } else {
        throw "检查仓库失败 (HTTP $code): $($_.Exception.Message)"
    }
}

Write-Output "== 3/5 创建仓库 =="
if (-not $exists) {
    $body = @{
        name        = $RepoName
        description = $Description
        private     = [bool]$Private
        has_issues  = $true
        has_wiki    = $false
        auto_init   = $false
    } | ConvertTo-Json -Compress

    try {
        $repo = Invoke-RestMethod -Uri 'https://api.github.com/user/repos' -Headers $headers `
            -Method Post -Body $body -ContentType 'application/json' -TimeoutSec 60
        Write-Output "   已创建: $($repo.html_url)"
    } catch {
        $detail = ''
        if ($_.ErrorDetails.Message) { $detail = $_.ErrorDetails.Message }
        throw "创建仓库失败: $($_.Exception.Message) $detail"
    }
}

Write-Output "== 4/5 配置远端并推送 =="
Push-Location $RepoRoot
try {
    $remoteUrl = "https://github.com/$Owner/$RepoName.git"
    $existing = git remote 2>$null
    if ($existing -contains 'origin') {
        git remote set-url origin $remoteUrl
    } else {
        git remote add origin $remoteUrl
    }
    Write-Output "   origin -> $remoteUrl"

    # Push over HTTPS with the token supplied inline; it never lands in config.
    $pushUrl = "https://x-access-token:$Token@github.com/$Owner/$RepoName.git"
    $branch = (git rev-parse --abbrev-ref HEAD).Trim()
    & git push $pushUrl $branch 2>&1 | ForEach-Object { Write-Output "   $_" }
    if ($LASTEXITCODE -ne 0) {
        throw "推送失败 (exit $LASTEXITCODE)"
    }
    Write-Output "   已推送分支 $branch"
} finally {
    Pop-Location
}

Write-Output "== 5/5 打标签 =="
Push-Location $RepoRoot
try {
    $tag = 'v2.3.1'
    $hasTag = (git tag -l $tag) -eq $tag
    if (-not $hasTag) {
        git tag -a $tag -m "酷狗概念版助手 $tag" 2>&1 | Out-Null
    }
    $pushUrl = "https://x-access-token:$Token@github.com/$Owner/$RepoName.git"
    & git push $pushUrl $tag 2>&1 | ForEach-Object { Write-Output "   $_" }
    if ($LASTEXITCODE -eq 0) {
        Write-Output "   已推送标签 $tag"
    } else {
        Write-Warning "标签推送失败，可稍后手动推送"
    }
} finally {
    Pop-Location
}

Write-Output ""
Write-Output "完成: https://github.com/$Owner/$RepoName"
