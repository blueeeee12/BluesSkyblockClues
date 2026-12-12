# Sends out an update: builds, saves to GitHub and tags a version. GitHub then makes the release
# that testers' copies download.
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
$repo = "https://github.com/blueeeee12/bluesminingclues.git"

function Check($what) { if ($LASTEXITCODE -ne 0) { throw "$what failed (see above). Nothing was published." } }

if (-not (Test-Path .git)) {
    git init; Check "git init"
    git symbolic-ref HEAD refs/heads/main; Check "git setup"
    git remote add origin $repo; Check "git setup"
}
if (-not (git config user.name)) {
    git config user.name "blueypatooty"
    git config user.email "blueeeee12@users.noreply.github.com"
}

if (-not (Test-Path .github\workflows\release.yml)) {
    throw "Move release.yml into the .github\workflows folder first. GitHub needs it to make the release."
}

$file = Join-Path $PSScriptRoot "gradle.properties"
$before = [IO.File]::ReadAllText($file)
$version = [regex]::Match($before, '(?m)^version=([0-9.]+)').Groups[1].Value
$released = git ls-remote --tags origin; Check "Reaching GitHub (is the repository created?)"
$taken = @($released | ForEach-Object { if ($_ -match 'refs/tags/v([0-9.]+)$') { $Matches[1] } })
while ($taken -contains $version) {
    $parts = $version.Split(".")
    $parts[-1] = [string]([int]$parts[-1] + 1)
    $version = $parts -join "."
}

Write-Host "Publishing version $version"
$notes = Read-Host "What changed? (one line)"
if (-not $notes) { $notes = "Version $version" }

[IO.File]::WriteAllText($file, ($before -replace '(?m)^version=[0-9.]+', "version=$version"))
.\gradlew.bat build --console=plain
if ($LASTEXITCODE -ne 0) {
    [IO.File]::WriteAllText($file, $before)
    throw "The build failed, so nothing was published."
}

git add -A; Check "git add"
git commit --allow-empty -m $notes; Check "git commit"
git tag -f "v$version"; Check "git tag"
git push origin main; Check "Uploading to GitHub"
# The tag goes up on its own, so GitHub notices it and starts the release
git push origin "v$version"; Check "Uploading the version tag"

Write-Host ""
Write-Host "Sent. GitHub is building the release now; it takes a few minutes:"
Write-Host "https://github.com/blueeeee12/bluesminingclues/actions"
