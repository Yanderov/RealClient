$ErrorActionPreference = 'Stop'
$projectDirectory = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
try {
    $defenderStatus = Get-MpComputerStatus
} catch {
    Write-Warning 'Windows Defender provider unavailable. No antivirus verdict was obtained. See SECURITY_REVIEW.md.'
    exit 0
}
if (-not $defenderStatus.AntivirusEnabled) {
    Write-Warning 'Windows Defender is disabled. No antivirus verdict was obtained. See SECURITY_REVIEW.md.'
    exit 0
}
Start-MpScan -ScanType CustomScan -ScanPath $projectDirectory
$detections = @(Get-MpThreatDetection | Where-Object {
    $_.Resources | Where-Object { $_.IndexOf($projectDirectory, [StringComparison]::OrdinalIgnoreCase) -ge 0 }
})
if ($detections.Count -gt 0) {
    Write-Error 'Windows Defender reported detections involving the project. Launch stopped; inspect Windows Security.'
    exit 1
}
Write-Output 'Windows Defender custom scan completed without reported project detections.'
